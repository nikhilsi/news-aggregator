package com.omspark.clearnews.ui.reader

import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.omspark.clearnews.ClearNewsApplication
import com.omspark.clearnews.model.ReaderContent
import com.omspark.clearnews.state.AppSettings
import com.omspark.clearnews.ui.common.LocalClock
import com.omspark.clearnews.util.openLink
import com.omspark.clearnews.util.shareArticle
import com.omspark.clearnews.viewmodel.ReaderPhoto
import com.omspark.clearnews.viewmodel.ReaderState
import com.omspark.clearnews.viewmodel.ReaderViewModel

/** One story, cleaned up by the server, or a plain word about why it can't be shown (docs/android-spec.md section 8). */
@Composable
fun ReaderScreen(settings: AppSettings, onBack: () -> Unit, reader: ReaderViewModel = viewModel()) {
    val state by reader.state.collectAsStateWithLifecycle()
    val photo by reader.photo.collectAsStateWithLifecycle()
    val clock = LocalClock.current
    val answer = (state as? ReaderState.Answer)?.content
    // The time is read once, when the answer comes: a page that changed every minute would load again every minute.
    val header = remember(answer) { ReaderHeader.of(reader.target, answer, clock()) }
    // A story that crashes the page twice is not tried a third time. Android ending the page for memory doesn't count.
    var crashes by rememberSaveable { mutableIntStateOf(0) }
    var pages by remember { mutableIntStateOf(0) }
    // Every phone has one, unless its owner switched it off.
    val canShowPages = remember { WebView.getCurrentWebViewPackage() != null }
    val app = LocalContext.current.applicationContext as ClearNewsApplication
    val talkBack = remember { app.talkBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ReaderBar(reader, onBack)
        val below = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        val html = answer?.takeIf { it.isOk }?.contentHtml?.takeIf { it.isNotBlank() }
        if (html != null && talkBack) {
            val fontScale by settings.readerFontScale.collectAsStateWithLifecycle()
            Shell(header, photo, below, onSeen = { reader.seen = it }) { SpokenStory(html, fontScale) }
        } else if (html != null && crashes < 2 && pages < MOST_PAGES && canShowPages) {
            Page(
                reader, header, html, photo, settings,
                attempt = pages,
                onLost = { crashed ->
                    pages++
                    if (crashed) crashes++
                },
                modifier = below,
            )
        } else {
            // Without an answer there is no second address to try, so a photo still missing leaves no box.
            Shell(header, photo.takeUnless { state is ReaderState.NoAnswer && it == ReaderPhoto.Loading } ?: ReaderPhoto.None, below) {
                when (val shown = state) {
                    ReaderState.Loading -> TextPlaceholder()
                    is ReaderState.NoAnswer -> Message(shown.message, "Retry", onClick = reader::load)
                    is ReaderState.Answer -> CannotShow(shown.content, header.outlet, reader.target.url)
                }
            }
        }
    }
}

/** A story too heavy for a small phone's memory isn't built again and again. */
private const val MOST_PAGES = 6

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderBar(reader: ReaderViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close reader")
            }
        },
        actions = {
            IconButton(onClick = { shareArticle(context, reader.target) }) {
                Icon(Icons.Default.Share, contentDescription = "Share article")
            }
            TextButton(onClick = { openLink(context, reader.target.url) }) {
                Text("Original")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

/** The page, with the loading view over it until it has drawn. */
@Composable
private fun Page(
    reader: ReaderViewModel,
    header: ReaderHeader,
    content: String,
    photo: ReaderPhoto,
    settings: AppSettings,
    attempt: Int,
    onLost: (crashed: Boolean) -> Unit,
    modifier: Modifier,
) {
    val fontScale by settings.readerFontScale.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var place by rememberSaveable { mutableFloatStateOf(0f) }
    // The text doesn't wait for the photo: one still loading has its box. If it fails, the page is made without it,
    // unless the reader has already scrolled: the box is out of sight then, and a new page would lose their line.
    var withPhoto by remember { mutableStateOf(photo != ReaderPhoto.None) }
    LaunchedEffect(photo) { if (photo == ReaderPhoto.None && place == 0f) withPhoto = false }
    val density = LocalDensity.current
    val sizes = with(density) {
        fun size(sp: Int) = sp.sp.toDp().value / density.fontScale
        // Compose keeps the space between lines in proportion to the letters, whatever the system's text size.
        HeaderSizes(size(24), size(24) * 32 / 24, size(12), size(12) * 16 / 12)
    }
    val html = remember(header, content, withPhoto, colors, fontScale, sizes) {
        ReaderHtml.page(
            header = header,
            content = content,
            photo = withPhoto,
            colors = PageColors(
                background = colors.background.css(),
                text = colors.onBackground.css(),
                quiet = colors.onSurfaceVariant.css(),
                link = colors.primary.css(),
                line = colors.outlineVariant.css(),
                box = colors.surfaceVariant.css(),
            ),
            fontScale = fontScale,
            sizes = sizes,
        )
    }
    var shown by remember { mutableStateOf(false) }
    var everShown by remember { mutableStateOf(false) }

    Box(modifier) {
        key(attempt) {
            ReaderWebView(
                html = html,
                background = colors.background,
                photo = reader::photoBytes,
                place = { place },
                onPlace = { place = it },
                onSeen = { reader.seen = it },
                onShown = {
                    shown = it
                    everShown = everShown || it
                },
                onGone = { crashed ->
                    shown = false
                    onLost(crashed)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!shown) {
            // A page that loads again, after a change of theme for one, is covered plainly for a moment.
            if (everShown) {
                Box(Modifier.fillMaxSize().background(colors.background))
            } else {
                Shell(header, photo, Modifier.fillMaxSize().background(colors.background)) { TextPlaceholder() }
            }
        }
    }
}

private fun Color.css(): String = "#%06x".format(toArgb() and 0xFFFFFF)

/** The photo, the headline and the source line, laid out as the page lays them out, with [body] below. */
@Composable
private fun Shell(
    header: ReaderHeader,
    photo: ReaderPhoto,
    modifier: Modifier,
    /** The lowest point that has been on screen, as a share of the whole. */
    onSeen: ((Float) -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    if (onSeen != null) {
        LaunchedEffect(scroll) {
            var deepest = 0
            snapshotFlow { scroll.value + scroll.viewportSize to scroll.maxValue }.collect { (bottom, below) ->
                deepest = maxOf(deepest, bottom)
                // Before it is laid out the room below is endless.
                if (below != Int.MAX_VALUE) onSeen((deepest.toFloat() / (below + scroll.viewportSize)).coerceAtMost(1f))
            }
        }
    }
    Column(
        modifier = modifier.verticalScroll(scroll),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier
                .widthIn(max = ReaderHtml.WIDTH.dp)
                .fillMaxWidth(),
        ) {
            val box = Modifier
                .fillMaxWidth()
                .height(ReaderHtml.PHOTO_HEIGHT.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
            when (photo) {
                ReaderPhoto.None -> {}
                ReaderPhoto.Loading -> Box(box)
                is ReaderPhoto.Ready ->
                    Image(photo.bitmap.asImageBitmap(), null, box, contentScale = ContentScale.Crop)
            }
            Column(Modifier.padding(16.dp)) {
                if (header.title != null) {
                    Text(
                        text = header.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                } else {
                    PlaceholderLine(1f, 20)
                    Spacer(Modifier.height(12.dp))
                    PlaceholderLine(0.6f, 20)
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = header.line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(Modifier.padding(vertical = 16.dp))
                body()
            }
        }
    }
}

@Composable
private fun TextPlaceholder() {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics { contentDescription = "Loading" },
    ) {
        repeat(6) { PlaceholderLine(if (it == 2 || it == 5) 0.6f else 1f, 14) }
    }
}

@Composable
private fun PlaceholderLine(share: Float, height: Int) = Box(
    Modifier
        .fillMaxWidth(share)
        .height(height.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
)

@Composable
private fun CannotShow(content: ReaderContent, outlet: String, url: String) {
    val context = LocalContext.current
    Message(
        text = ReaderFailure.message(content.reason, outlet),
        button = ReaderFailure.button(content.reason, outlet),
        leaves = true,
        onClick = { openLink(context, url) },
    )
}

@Composable
private fun Message(text: String, button: String, onClick: () -> Unit, leaves: Boolean = false) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onClick) {
            Text(button, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
            if (leaves) {
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}
