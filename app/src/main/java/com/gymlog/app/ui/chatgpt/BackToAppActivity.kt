package com.gymlog.app.ui.chatgpt

import android.app.Activity
import android.os.Bundle
import com.gymlog.app.data.ai.ChatGptLogin

/**
 * Where 「回到练迹」 leads, on the page the browser shows after a sign-in to ChatGPT. Any page or app can open it, so it
 * takes nothing from whoever does: it only brings the app to the front.
 */
class BackToAppActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(ChatGptLogin.openApp(this))
        finish()
    }
}
