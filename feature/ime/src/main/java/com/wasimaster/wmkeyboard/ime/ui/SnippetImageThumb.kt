package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Description
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R

/**
 * A picture snippet's picture, small: on its tile in the snippets panel and
 * on its chip on the strip.
 *
 * [image] is the snippet's file name, resolved under the app's own snippet
 * pictures and nowhere else ([SnippetStore.imageFile]). Drawn through the
 * keyboard's one media loader, so a strip that offers the same picture twice
 * decodes it once.
 *
 * A snippet that holds another kind of file shows a file icon, with the
 * file's own name beside it where [showFileName] says there is room.
 */
@Composable
internal fun SnippetImageThumb(image: String, label: String, modifier: Modifier = Modifier, showFileName: Boolean = false) {
    val filesDir = LocalContext.current.filesDir
    val file = remember(image, filesDir) { SnippetStore.imageFile(filesDir, image) } ?: return
    if (SnippetStore.isFileName(image)) {
        SnippetFileThumb(SnippetStore.fileNameOf(image), showFileName, modifier)
        return
    }
    AsyncImage(
        model = file,
        contentDescription = stringResource(R.string.ime_snippet_image_desc, label),
        imageLoader = rememberMediaImageLoader(),
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
private fun SnippetFileThumb(name: String, showName: Boolean, modifier: Modifier) {
    // On its card the ink the card gives its text, on the strip the strip's own.
    val tint = if (showName) MaterialTheme.colorScheme.onSurfaceVariant else LocalKbTheme.current.suggestionText
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (showName) Arrangement.Start else Arrangement.Center,
    ) {
        Icon(
            Icons.Outlined.Description,
            contentDescription = if (showName) null else name,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        if (showName) {
            Spacer(Modifier.width(6.dp))
            Text(name, color = tint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
    }
}
