package com.omspark.clearnews.ui.reader

import android.view.accessibility.AccessibilityEvent
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.omspark.clearnews.util.openLink
import java.io.ByteArrayInputStream

/**
 * The article as one web page that scrolls and zooms by itself. Scripts are off, and nothing passes between the page
 * and the app except the photo and the scroll place (docs/android-spec.md section 8).
 *
 * @param place how far down the page the reader is, as a share of its length. Restored after a reload.
 * @param onSeen the lowest point of the page that has been on screen, as a share of its length.
 * @param onShown the page has drawn, at its place.
 * @param onGone the page's process ended, by a crash or because Android needed the memory; this view can't be used
 * again.
 */
@Composable
fun ReaderWebView(
    html: String,
    background: Color,
    photo: () -> ByteArray?,
    place: () -> Float,
    onPlace: (Float) -> Unit,
    onSeen: (Float) -> Unit,
    onShown: (Boolean) -> Unit,
    onGone: (crashed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPhoto by rememberUpdatedState(photo)
    val currentPlace by rememberUpdatedState(place)
    val currentOnPlace by rememberUpdatedState(onPlace)
    val currentOnSeen by rememberUpdatedState(onSeen)
    val currentOnShown by rememberUpdatedState(onShown)
    val currentOnGone by rememberUpdatedState(onGone)

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                isVerticalScrollBarEnabled = true
                val client = PageClient(
                    photo = { currentPhoto() },
                    place = { currentPlace() },
                    onSeen = { currentOnSeen(it) },
                    onShown = { currentOnShown(true) },
                    onGone = { currentOnGone(it) },
                )
                webViewClient = client
                setOnScrollChangeListener { _, _, y, _, _ ->
                    val length = pageLength()
                    // Only once the page shows: loading moves it too.
                    if (client.showing && length > 0) currentOnPlace(y / length)
                    client.look(this)
                }
            }
        },
        update = { view ->
            view.setBackgroundColor(background.toArgb())
            if (view.tag != html) {
                view.tag = html
                (view.webViewClient as PageClient).newPage()
                currentOnShown(false)
                view.loadDataWithBaseURL(ReaderHtml.BASE, html, "text/html", "utf-8", null)
            }
        },
        onRelease = { it.destroy() },
    )
}

@Suppress("DEPRECATION") // The only way to read the zoom without a script.
private fun WebView.pageLength(): Float = contentHeight * scale

private class PageClient(
    private val photo: () -> ByteArray?,
    private val place: () -> Float,
    private val onSeen: (Float) -> Unit,
    private val onShown: () -> Unit,
    private val onGone: (crashed: Boolean) -> Unit,
) : WebViewClient() {
    /** Whether the page has drawn at its place. */
    var showing = false
        private set
    private var pages = 0L

    /** The lowest point that has been on screen, in the page's own measure, which zooming doesn't change. */
    private var deepest = 0f

    @Suppress("DEPRECATION") // As in pageLength.
    fun look(view: WebView) {
        if (!showing || view.contentHeight <= 0) return
        deepest = maxOf(deepest, (view.scrollY + view.height) / view.scale)
        onSeen((deepest / view.contentHeight).coerceAtMost(1f))
    }

    /** Every picture is there now, so the page has its full length. */
    override fun onPageFinished(view: WebView, url: String?) = look(view)

    fun newPage() {
        showing = false
        pages++
    }

    override fun onPageCommitVisible(view: WebView, url: String?) {
        // The page is laid out: go to the reader's place, and show it once that has drawn.
        view.postVisualStateCallback(pages, object : WebView.VisualStateCallback() {
            override fun onComplete(requestId: Long) {
                // An answer for a page that has been replaced since.
                if (requestId != pages) return
                val goal = (place() * view.pageLength()).toInt()
                if (goal > 0) view.scrollTo(0, goal)
                view.postOnAnimation {
                    showing = true
                    onShown()
                    look(view)
                    // Tells TalkBack that the text is there.
                    view.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
                }
            }
        })
    }

    /** On a background thread. The photo comes from the app; everything else loads as usual. */
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (request.url.toString() != ReaderHtml.TOP_PHOTO) return null
        val bytes = photo()
            ?: return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        // JPEG or PNG: a browser tells the two apart by itself.
        return WebResourceResponse("image/jpeg", null, ByteArrayInputStream(bytes))
    }

    /** A tapped link opens outside the app. A page that moves by itself goes nowhere. */
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val scheme = request.url.scheme?.lowercase()
        if (request.hasGesture() && (scheme == "http" || scheme == "https")) openLink(view.context, request.url)
        return true
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        onGone(detail.didCrash())
        return true
    }
}
