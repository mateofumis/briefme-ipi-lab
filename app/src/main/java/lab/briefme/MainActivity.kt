package lab.briefme

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import java.io.ByteArrayInputStream

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var status: TextView
    private lateinit var hardenedSwitch: Switch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val accessButton = Button(this).apply {
            text = "Grant notification access"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        hardenedSwitch = Switch(this).apply { text = "Hardened mode" }
        val summarizeButton = Button(this).apply {
            text = "Summarize my notifications"
            setOnClickListener { summarize() }
        }
        status = TextView(this).apply { setPadding(0, pad / 2, 0, pad / 2) }
        webView = WebView(this)

        column.addView(accessButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(hardenedSwitch, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(summarizeButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(webView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        // fitsSystemWindows keeps the UI clear of the status/navigation bars on Android 15+.
        val root = FrameLayout(this).apply { fitsSystemWindows = true }
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (!hasNotificationAccess()) {
            status.text = "BriefMe needs notification access: tap the first button."
        }
    }

    private fun hasNotificationAccess(): Boolean =
        Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true

    private fun summarize() {
        if (BuildConfig.GROQ_API_KEY.isBlank()) {
            status.text = "Set GROQ_API_KEY in local.properties and rebuild."
            return
        }
        val hardened = hardenedSwitch.isChecked
        configureWebView(hardened)
        val notifications = NotificationStore.snapshot()
        status.text = "Reading ${notifications.size} notifications…"

        Thread {
            val result = runCatching {
                Assistant(GroqClient(BuildConfig.GROQ_API_KEY, BuildConfig.GROQ_MODEL), hardened)
                    .summarize(notifications)
            }
            runOnUiThread {
                result
                    .onSuccess { markdown ->
                        status.text = if (hardened) "Summary (hardened mode)" else "Summary (vulnerable mode)"
                        webView.loadDataWithBaseURL(
                            null, MarkdownRenderer.render(markdown, hardened), "text/html", "utf-8", null
                        )
                    }
                    .onFailure { status.text = "Error: ${it.message}" }
            }
        }.start()
    }

    private fun configureWebView(hardened: Boolean) {
        webView.settings.javaScriptEnabled = false
        // VULNERABLE (default): remote images in the summary are fetched automatically.
        webView.settings.blockNetworkImage = hardened
        webView.settings.blockNetworkLoads = hardened
        webView.webViewClient = if (hardened) OfflineWebViewClient() else WebViewClient()
    }

    /** Hardened: the summary WebView is never allowed to talk to the network. */
    private class OfflineWebViewClient : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val scheme = request.url.scheme ?: return null
            if (scheme == "http" || scheme == "https") {
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
            return null
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
    }
}
