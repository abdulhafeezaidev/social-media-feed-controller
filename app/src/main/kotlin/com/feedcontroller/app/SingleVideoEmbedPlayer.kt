package com.feedcontroller.app

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Isolated single-video YouTube privacy-enhanced embed player (review-hardened):
 * - Keyed on safeId so changing videos cleanly destroys the old WebView
 * - Uses applicationContext to prevent Activity leaks
 * - Restricts top-level navigation strictly to /embed/ (prevents escaping into full YouTube)
 * - Cleanly detaches from parent before destroy()
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SingleVideoEmbedPlayer(
    videoId: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!isActive) {
        Box(
            modifier = modifier.background(ObsidianColors.Canvas),
            contentAlignment = Alignment.Center,
        ) {
            Text("Swipe to play", color = ObsidianColors.TextMuted)
        }
        return
    }

    val safeId = remember(videoId) { videoId.replace(Regex("[^A-Za-z0-9_-]"), "") }
    val lifecycleOwner = LocalLifecycleOwner.current

    key(safeId) {
        var webViewRef by remember { mutableStateOf<WebView?>(null) }

        DisposableEffect(lifecycleOwner, webViewRef) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> webViewRef?.onPause()
                    Lifecycle.Event.ON_RESUME -> webViewRef?.onResume()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val embedHtml = remember(safeId) {
            """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
              <style>
                html, body { margin:0; padding:0; width:100%; height:100%; background:#07090E; overflow:hidden; }
                iframe { width:100%; height:100%; border:0; }
              </style>
            </head>
            <body>
              <iframe
                src="https://www.youtube-nocookie.com/embed/$safeId?autoplay=1&playsinline=1&rel=0&modestbranding=1&iv_load_policy=3"
                allow="autoplay; encrypted-media; picture-in-picture"
                allowfullscreen>
              </iframe>
            </body>
            </html>
            """.trimIndent()
        }

        AndroidView(
            modifier = modifier.fillMaxSize().background(ObsidianColors.Canvas),
            factory = { ctx ->
                WebView(ctx.applicationContext).apply {
                    setBackgroundColor(0xFF07090E.toInt())
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            if (request?.isForMainFrame != true) return false
                            val uri = request.url ?: return true
                            val scheme = uri.scheme?.lowercase()
                            val host = uri.host?.lowercase().orEmpty()
                            val path = uri.path.orEmpty()
                            val isEmbedUrl = scheme == "https" &&
                                host in EMBED_ALLOWED_HOSTS &&
                                path.startsWith("/embed/")
                            return !isEmbedUrl
                        }
                    }
                    loadDataWithBaseURL("https://www.youtube-nocookie.com", embedHtml, "text/html", "UTF-8", null)
                    webViewRef = this
                }
            },
            onRelease = { view ->
                webViewRef = null
                view.stopLoading()
                view.webChromeClient = null
                view.onPause()
                (view.parent as? ViewGroup)?.removeView(view)
                view.removeAllViews()
                view.destroy()
            },
        )
    }
}

private val EMBED_ALLOWED_HOSTS = setOf(
    "www.youtube-nocookie.com",
    "youtube-nocookie.com",
)
