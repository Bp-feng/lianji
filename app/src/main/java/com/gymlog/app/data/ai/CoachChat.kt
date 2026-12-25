package com.gymlog.app.data.ai

import android.content.Context
import com.gymlog.app.data.sync.dataSpace
import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * One message of the coach chat. [note] is said under an answer (stopped, cut short, why it failed);
 * [err] marks an answer that failed with no words, which is shown but never kept or sent again;
 * [limit]: it failed at ChatGPT's usage limit ([CoachApi.CoachError.atLimit]).
 */
@Serializable
data class ChatMessage(val role: String, val content: String, val note: String? = null, val err: Boolean = false, val limit: Boolean = false) {
    val fromUser: Boolean get() = role == USER

    companion object {
        const val USER = "user"
        const val ASSISTANT = "assistant"
    }
}

/** The chat so far, ending with the new question: the last 12 turns, starting with a question (chatTurns). */
fun chatTurns(history: List<ChatMessage>): List<Pair<String, String>> {
    val turns = history.filter { (it.role == ChatMessage.USER || it.role == ChatMessage.ASSISTANT) && it.content.isNotEmpty() }
        .takeLast(12).map { it.role to it.content }.toMutableList()
    while (turns.isNotEmpty() && turns[0].first != ChatMessage.USER) turns.removeAt(0)
    return turns
}

/**
 * What goes to the AI with the new question [q]: the chat without failed answers. A question asked again
 * because it got no answer goes once, not once for every try.
 */
fun chatToSend(chat: List<ChatMessage>, q: String): List<ChatMessage> {
    val said = chat.filter { it.content.isNotEmpty() && !it.err } + ChatMessage(ChatMessage.USER, q)
    // Between two answers, a question stays only where it was asked last.
    return said.filterIndexed { i, m -> !m.fromUser || said.drop(i + 1).takeWhile { it.fromUser }.none { it.content == m.content } }
}

/** What of a chat is kept: the last 20 messages that have words (the web page keeps the same). */
fun chatToKeep(chat: List<ChatMessage>): List<ChatMessage> = chat.filter { it.content.isNotEmpty() }.takeLast(20)

/**
 * The coach chat, kept on this phone only (as the web page keeps its own in the browser): not
 * synced, not in backups. One small JSON file in the app's private files.
 */
class ChatStore(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.filesDir, "coach_chat${context.dataSpace().suffix}.json"))

    fun load(): List<ChatMessage> = runCatching {
        json.decodeFromString(serializer, file.readFully().toString(Charsets.UTF_8))
            .filter { (it.role == ChatMessage.USER || it.role == ChatMessage.ASSISTANT) && it.content.isNotEmpty() }
    }.getOrDefault(emptyList())

    fun save(chat: List<ChatMessage>) {
        val out = file.startWrite()
        try {
            out.write(json.encodeToString(serializer, chatToKeep(chat)).toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
        }
    }

    fun clear() = file.delete()

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(ChatMessage.serializer())
    }
}
