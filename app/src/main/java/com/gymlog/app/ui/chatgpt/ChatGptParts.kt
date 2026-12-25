package com.gymlog.app.ui.chatgpt

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.gymlog.app.R
import com.gymlog.app.data.tr
import com.gymlog.app.ui.theme.LocalLianjiColors

// How it has to look and what has to be said: https://developers.openai.com/siwc/ui-ux-guidelines

/** The button that starts the sign-in, in OpenAI's two formats. Its words are the approved label, the same in every language. */
@Composable
internal fun ContinueWithChatGpt(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dark = LocalLianjiColors.current.dark
    val ink = if (dark) Color.Black else Color.White
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (dark) Color.White else Color.Black)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 45.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        ChatGptLogo(ink, 21)
        Text("Continue with ChatGPT", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun ChatGptLogo(color: Color, size: Int) =
    Icon(painterResource(R.drawable.ic_chatgpt), contentDescription = null, tint = color, modifier = Modifier.size(size.dp))

/** By the box for a question: what is asked now runs on the user's ChatGPT plan. */
@Composable
internal fun OnChatGptPlan(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = LocalLianjiColors.current.dark
    val ink = if (dark) Color(0xFFE5F3FF) else Color(0xFF0D0D0D)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (dark) Color(0xFF12293B) else Color(0xFFE5F3FF))
            .clickable(role = Role.Button) { openChatGptUsage(context) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        ChatGptLogo(ink, 20)
        Text(tr("用的是 ChatGPT 会员额度", "Using ChatGPT plan", "Usa il piano ChatGPT"), color = ink, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
        Text(manageUsage(), color = ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    }
}

internal fun manageUsage() = tr("管理用量", "Manage usage", "Gestisci l'utilizzo")

/** Under the message that ChatGPT's limit is reached: the place to look at it and change it. */
@Composable
internal fun ManageUsage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Button(onClick = { openChatGptUsage(context) }, modifier = modifier) { Text(manageUsage()) }
}

/** In the browser, where they signed in, and not in an app that takes ChatGPT's addresses but may not have this page. */
internal fun openChatGptUsage(context: Context) {
    openInBrowser(context, "https://chatgpt.com/settings/usage")
}

/**
 * Opens [url] in the user's own browser, as a tab over this app where the browser can: they may be signed in there
 * already, and what they type there this app can't see. False when there is no browser.
 */
internal fun openInBrowser(context: Context, url: String): Boolean {
    val pm = context.packageManager
    // Any page, so that these are the browsers and not an app that has claimed this site's addresses.
    val web = Intent(Intent.ACTION_VIEW, "https://".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    val browsers = pm.queryIntentActivities(web, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.distinct()
    val usual = pm.resolveActivity(web, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    // With none chosen as the usual one, that is the system's own question which to take.
    for (browser in listOfNotNull(usual?.takeIf { it in browsers }) + browsers) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(browser)
                    // Asks for a Custom Tab, as androidx.browser does; a browser without them opens the page as usual.
                    .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) }),
            )
            return true
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    return false
}
