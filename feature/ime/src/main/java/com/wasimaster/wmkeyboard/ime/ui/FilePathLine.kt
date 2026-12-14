package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentCopy
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.R

/**
 * A file's full path under its label, with a button to copy it when [onCopy]
 * is given (#1658). Used by the gallery's details and the Files tool's
 * Properties.
 *
 * The path has the whole width under its label and wraps onto as many lines
 * as it needs: the end, which a cut would take, is the file's name. It reads
 * left to right whatever the app's language, or its slashes would change
 * places. A long press selects part of it. The selection bar has no Ask AI,
 * which would send it off the phone, and no Insert, which would type it into
 * a password box.
 */
@Composable
internal fun FilePathLine(
    path: String,
    labelColor: Color,
    color: Color,
    modifier: Modifier = Modifier,
    /** A tap on the path itself, which a tap on what is around it may do too. */
    onTap: (() -> Unit)? = null,
    onCopy: (() -> Unit)?,
) {
    val shown = remember(path) {
        AnnotatedString.Builder().apply {
            pushStyle(ParagraphStyle(textDirection = TextDirection.Ltr))
            append(path)
            pop()
        }.toAnnotatedString()
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.ime_files_info_path), color = labelColor, fontSize = 12.sp)
            SelectableText(shown, color = color, fontSize = 12.sp, onTap = onTap, insert = false)
        }
        if (onCopy != null) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onCopy),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.ime_files_copy_path),
                    tint = color,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
