package com.lifetrack.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import com.lifetrack.app.domain.DeepLinkRouter
import com.lifetrack.app.domain.LifeTrackDeepLink
import com.lifetrack.app.ui.LifeTrackApp
import dagger.hilt.android.AndroidEntryPoint

/** A FragmentActivity so the opt-in app lock can present BiometricPrompt. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val settingsRequest = mutableStateOf(0)
    private val habitRequest = mutableStateOf<Long?>(null)
    private val sessionRequest = mutableStateOf<String?>(null)
    private val deepLinkRequest = mutableStateOf<Pair<Int, LifeTrackDeepLink>?>(null)
    private var deepLinkSeq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            LifeTrackApp(
                settingsRequest = settingsRequest.value,
                habitRequest = habitRequest.value,
                sessionRequest = sessionRequest.value,
                deepLinkRequest = deepLinkRequest.value
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra("open_settings", false)) settingsRequest.value++
        habitRequest.value = intent.getLongExtra("open_habit", -1).takeIf { it > 0 }
        val parsed = parseSessionRequest(intent)
        sessionRequest.value = parsed
        val uriLink = DeepLinkRouter.parseUri(intent.data?.toString())
        if (uriLink != null) {
            deepLinkSeq++
            deepLinkRequest.value = deepLinkSeq to uriLink
        }
    }

    internal fun parseSessionRequest(intent: Intent?): String? {
        if (intent == null) return null
        val fromExtra = intent.getStringExtra("open_session")
        if (!fromExtra.isNullOrBlank()) return fromExtra
        val link = DeepLinkRouter.parseUri(intent.data?.toString())
        return (link as? LifeTrackDeepLink.OpenSession)?.uuid
    }
}
