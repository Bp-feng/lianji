package com.gymlog.app.data.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.ContentTooLargeException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.PaymentRequiredException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import com.gymlog.app.data.ai.CoachApi.CoachError
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

/**
 * Claude with the user's own key, through Anthropic's official SDK, asked as the coach function asks it
 * (viaClaude in supabase/functions/coach/index.ts): the tier as the effort, the same output limits, and the
 * server-side fallback when a safety check declines. [baseUrl] is for tests only.
 */
class ClaudeCall internal constructor(private val baseUrl: String?) : AiCall {
    constructor() : this(null)

    private fun client(key: String): AnthropicClient =
        AnthropicOkHttpClient.builder().apiKey(key).apply {
            if (baseUrl != null) baseUrl(baseUrl)
            // Left alone, the SDK names the phone's system and processor here, and the user is told that isn't sent.
            for (h in listOf("OS", "OS-Version", "Arch")) putHeader("X-Stainless-$h", "unknown")
        }.build()

    override fun ask(req: AiRequest, key: String, model: String, onText: (String) -> Unit, stopped: () -> Boolean, abort: CoachApi.Abort?): String {
        if (stopped()) throw CoachError("cancelled")
        val client = client(key)
        try {
            val out = StringBuilder()
            var stop: BetaStopReason? = null
            try {
                client.beta().messages().createStreaming(params(req, model)).use { stream ->
                    // The SDK lets another thread close a stream that is being read: the read then fails at once.
                    abort?.attach { stream.close() }
                    val events = stream.stream().iterator()
                    while (!stopped() && events.hasNext()) {
                        val event = events.next()
                        event.contentBlockDelta().flatMap { it.delta().text() }.ifPresent {
                            out.append(it.text())
                            onText(out.toString())
                        }
                        event.messageDelta().flatMap { it.delta().stopReason() }.ifPresent { stop = it }
                    }
                }
            } catch (e: Exception) {
                throw errorOf(e, stopped)
            }
            if (stopped()) throw CoachError("cancelled")
            val code = when (stop) {
                BetaStopReason.REFUSAL -> "refused"
                BetaStopReason.MAX_TOKENS, BetaStopReason.MODEL_CONTEXT_WINDOW_EXCEEDED -> "truncated"
                null -> "unfinished" // the stream just ended
                else -> null
            }
            if (code != null) throw CoachError(code, provider = LABEL)
            if (out.isBlank()) throw CoachError("empty_completion", provider = LABEL)
            return out.toString()
        } finally {
            client.close()
        }
    }

    /** Looks the model up, which needs a good key and a real model name and asks the AI nothing. */
    override fun check(key: String, model: String) {
        val client = client(key)
        try {
            client.models().retrieve(model)
        } catch (e: Exception) {
            throw errorOf(e) { false }
        } finally {
            client.close()
        }
    }

    companion object {
        private val LABEL = AiProvider.CLAUDE.label

        /** The coach function's CLAUDE_EFFORT: the same model, thinking less or more. */
        internal fun effortOf(tier: String): BetaOutputConfig.Effort = when (tier) {
            "quick" -> BetaOutputConfig.Effort.LOW
            "complex" -> BetaOutputConfig.Effort.HIGH
            else -> BetaOutputConfig.Effort.MEDIUM
        }

        internal fun params(req: AiRequest, model: String): MessageCreateParams {
            val b = MessageCreateParams.builder()
                .model(model)
                .maxTokens(if (req.json) 16000L else 32000L)
                .outputConfig(BetaOutputConfig.builder().effort(effortOf(req.tier)).build())
                // If a safety classifier declines, the API retries on a suitable model within the same call
                // ("default" on a model without fallbacks just runs that model).
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
            req.turns.forEachIndexed { i, t ->
                when {
                    t.role == "assistant" -> b.addAssistantMessage(t.content)
                    i == req.turns.lastIndex && req.images.isNotEmpty() -> b.addUserMessageOfContentBlockParams(
                        req.images.map { img ->
                            BetaContentBlockParam.ofImage(
                                BetaBase64ImageSource.builder().data(img).mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG).build(),
                            )
                        } + BetaContentBlockParam.ofText(t.content),
                    )
                    else -> b.addUserMessage(t.content)
                }
            }
            return b.build()
        }

        /** No connection was made, so nothing was sent. (A timeout can also come later.) */
        private fun neverConnected(e: Throwable?) =
            e is UnknownHostException || e is ConnectException || e is NoRouteToHostException || e is SSLHandshakeException

        /** An SDK error as a code the app has words for (the coach function maps them the same way). */
        internal fun errorOf(e: Throwable, stopped: () -> Boolean): CoachError {
            if (e is CoachError) return e
            if (stopped()) return CoachError("cancelled")
            val said = (e as? AnthropicServiceException)?.apiMessage()?.orElse(null) ?: e.message
            val code = when (e) {
                is UnauthorizedException -> "key_rejected"
                is IllegalArgumentException -> "key_rejected" // a character in the key can't be sent, such as a line break pasted with it
                is PaymentRequiredException -> "no_balance"
                is BadRequestException -> if (said.orEmpty().contains("credit balance", ignoreCase = true)) "no_balance" else "bad_request"
                is NotFoundException -> "bad_request" // no such model
                is PermissionDeniedException -> "forbidden"
                is RateLimitException -> "rate_limited"
                is ContentTooLargeException -> "prompt_too_large"
                is AnthropicIoException -> if (neverConnected(e.cause)) "unreachable" else "network"
                else -> "upstream_error"
            }
            return CoachError(code, "$LABEL: $said", LABEL)
        }
    }
}
