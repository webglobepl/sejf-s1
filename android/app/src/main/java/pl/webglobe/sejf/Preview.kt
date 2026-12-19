package pl.webglobe.sejf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HelpCenter
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileDescriptor
import java.io.FileInputStream

private sealed interface Loaded {
    data object Waiting : Loaded
    data object Failed : Loaded
    class Picture(val bitmap: Bitmap) : Loaded
    class Plain(val text: String, val truncated: Boolean) : Loaded
    class Document(val renderer: PdfRenderer, val descriptor: ParcelFileDescriptor) : Loaded
}

private const val TEXT_LIMIT = 512 * 1024

private fun rewind(descriptor: FileDescriptor) {
    Os.lseek(descriptor, 0, OsConstants.SEEK_SET)
}

private fun decodeImage(descriptor: FileDescriptor, limit: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    rewind(descriptor)
    BitmapFactory.decodeFileDescriptor(descriptor, null, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > limit || bounds.outHeight / sample > limit) sample *= 2
    rewind(descriptor)
    return BitmapFactory.decodeFileDescriptor(descriptor, null, BitmapFactory.Options().apply { inSampleSize = sample })
}

private fun load(item: PreviewItem, limit: Int): Loaded {
    val source = item.descriptor ?: return Loaded.Failed
    return try {
        when (item.kind) {
            PreviewKind.IMAGE -> decodeImage(source.fileDescriptor, limit)?.let { Loaded.Picture(it) } ?: Loaded.Failed
            PreviewKind.TEXT -> {
                rewind(source.fileDescriptor)
                val bytes = FileInputStream(source.fileDescriptor).readUpTo(TEXT_LIMIT + 1)
                val truncated = bytes.size > TEXT_LIMIT
                Loaded.Plain(String(bytes, 0, minOf(bytes.size, TEXT_LIMIT), Charsets.UTF_8), truncated)
            }
            PreviewKind.PDF -> {
                rewind(source.fileDescriptor)
                val descriptor = source.dup()
                try {
                    Loaded.Document(PdfRenderer(descriptor), descriptor)
                } catch (error: Exception) {
                    descriptor.close()
                    Loaded.Failed
                }
            }
            PreviewKind.NONE, PreviewKind.TOO_LARGE -> Loaded.Failed
        }
    } catch (error: Exception) {
        Loaded.Failed
    } catch (error: OutOfMemoryError) {
        Loaded.Failed
    }
}

@Composable
fun PreviewScreen(item: PreviewItem, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var loaded by remember(item) { mutableStateOf<Loaded>(Loaded.Waiting) }
    val limit = with(LocalDensity.current) { 2048.dp.roundToPx() }.coerceAtMost(4096)
    LaunchedEffect(item) {
        loaded = if (item.descriptor == null) Loaded.Failed else withContext(Dispatchers.IO) { load(item, limit) }
    }
    DisposableEffect(item) {
        onDispose {
            (loaded as? Loaded.Document)?.let {
                synchronized(it.renderer) {
                    runCatching { it.renderer.close() }
                    runCatching { it.descriptor.close() }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Ios.colors.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.name,
                style = Ios.headline,
                color = Ios.colors.label,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.weight(1f),
            )
            IosTextButton(stringResource(R.string.close), onClick = onClose)
        }
        HorizontalDivider(thickness = 0.5.dp, color = Ios.colors.separator)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (val state = loaded) {
                Loaded.Waiting -> CircularProgressIndicator(color = Ios.colors.secondary)
                Loaded.Failed -> Unavailable(item.kind == PreviewKind.TOO_LARGE)
                is Loaded.Picture -> Image(
                    bitmap = state.bitmap.asImageBitmap(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                is Loaded.Plain -> SelectionContainer {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        Text(state.text, fontFamily = FontFamily.Monospace, style = Ios.footnote, color = Ios.colors.label)
                        if (state.truncated) Text("…", color = Ios.colors.label)
                    }
                }
                is Loaded.Document -> PdfPages(state.renderer)
            }
        }
    }
}

@Composable
private fun Unavailable(tooLarge: Boolean) {
    Column(
        Modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.HelpCenter, contentDescription = null, tint = Ios.colors.secondary, modifier = Modifier.size(48.dp))
        Text(stringResource(R.string.preview_unavailable), style = Ios.title2, color = Ios.colors.label)
        Text(
            stringResource(if (tooLarge) R.string.preview_too_large else R.string.preview_unsupported),
            style = Ios.callout,
            textAlign = TextAlign.Center,
            color = Ios.colors.secondary,
        )
    }
}

@Composable
private fun PdfPages(renderer: PdfRenderer) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = with(LocalDensity.current) { maxWidth.roundToPx() }.coerceIn(1, 2048)
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(Ios.colors.grouped),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(renderer.pageCount) { index ->
                var page by remember(index, width) { mutableStateOf<Bitmap?>(null) }
                var ratio by remember(index) { mutableFloatStateOf(1 / 1.4142f) }
                LaunchedEffect(index, width) {
                    page = withContext(Dispatchers.IO) {
                        synchronized(renderer) {
                            runCatching {
                                renderer.openPage(index).use { source ->
                                    ratio = source.width.toFloat() / source.height
                                    val height = (width / ratio).toInt().coerceIn(1, 4096)
                                    createBitmap(width, height).also {
                                        it.eraseColor(AndroidColor.WHITE)
                                        source.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    }
                                }
                            }.getOrNull()
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(Color.White)) {
                    page?.let {
                        Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}
