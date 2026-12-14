package com.wasimaster.wmkeyboard.app

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.app.share.SheetFrame
import com.wasimaster.wmkeyboard.app.share.TargetIcon
import com.wasimaster.wmkeyboard.core.settings.DeviceForm
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.share.ShareTarget
import com.wasimaster.wmkeyboard.core.share.ShareTargets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A sheet of every app that can supply a picture (#1619): file managers,
 * galleries, and Android's own picker. The one pressed opens, and what is
 * picked in it goes back to the screen that asked.
 *
 * Not Android's chooser. The photo picker and the system file picker register
 * for pictures above every other app, and a chooser drops everything below
 * the first one, so it would offer none of the apps this is for.
 */
class PicturePickActivity : ComponentActivity() {

    private val max: Int get() = intent?.getIntExtra(EXTRA_MAX, 1)?.coerceAtLeast(1) ?: 1

    private val launcher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        // Backed out of the app: the sheet is still here, for another one.
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val data = result.data
        val clips = data?.clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } }.orEmpty()
        val picked = PicturePicks.accepted(data?.data, clips, packageName, max)
        if (picked.isEmpty()) {
            Toast.makeText(this, R.string.picture_pick_unusable, Toast.LENGTH_LONG).show()
        } else {
            setResult(Activity.RESULT_OK, resultOf(picked))
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val repository = SettingsRepository(applicationContext)
        setContent {
            val stored = repository.settings.collectAsStateWithLifecycle(null as KeyboardSettings?)
            val deviceForm = DeviceForm.of(LocalConfiguration.current.smallestScreenWidthDp)
            val settings = rememberLiveSettings(stored, deviceForm) ?: return@setContent
            AppTheme(settings) { PictureAppSheet(onPick = ::open, onDismiss = ::finish) }
        }
    }

    private fun open(app: ShareTarget) {
        val ask = ShareTargets.launchIntent(pictureRequest(), app)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, max > 1)
            // A new task could not send the pick back.
            .setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (runCatching { launcher.launch(ask) }.isFailure) {
            Toast.makeText(this, R.string.picture_pick_failed, Toast.LENGTH_SHORT).show()
            return
        }
        lastApp(this).edit { putString(KEY_LAST, app.key) }
    }

    /** The pick as this activity's own answer, passing on the right to read it, which ends with this activity. */
    private fun resultOf(picked: List<Uri>): Intent {
        val clip = ClipData.newRawUri(null, picked.first())
        picked.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        return Intent().apply {
            data = picked.first()
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    internal companion object {
        private const val EXTRA_MAX = "com.wasimaster.wmkeyboard.picture.MAX"
        private const val KEY_LAST = "last"

        fun intent(context: Context, max: Int): Intent =
            Intent(context, PicturePickActivity::class.java).putExtra(EXTRA_MAX, max)

        private fun pictureRequest(): Intent =
            Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")

        private fun lastApp(context: Context) = context.getSharedPreferences("picture_pick", Context.MODE_PRIVATE)

        /** Every app that answers a request for a picture, the one used last first and the rest by name. */
        fun apps(context: Context): List<ShareTarget> {
            val found = ShareTargets.query(context, pictureRequest()).filter { it.packageName != context.packageName }
            val last = lastApp(context).getString(KEY_LAST, null)
            return found.sortedWith(compareBy<ShareTarget> { it.key != last }.thenBy { it.label.lowercase() })
        }
    }
}

@Composable
private fun PictureAppSheet(onPick: (ShareTarget) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<ShareTarget>?>(null) {
        value = withContext(Dispatchers.IO) { PicturePickActivity.apps(context) }
    }
    SheetFrame(onDismiss = onDismiss) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(84.dp),
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.picture_pick_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 16.dp, start = 4.dp, bottom = 8.dp),
                )
            }
            val found = apps
            when {
                found == null -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                found.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        stringResource(R.string.picture_pick_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
                else -> items(found, key = { it.key }) { app -> PictureAppCell(app) { onPick(app) } }
            }
        }
    }
}

@Composable
private fun PictureAppCell(app: ShareTarget, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TargetIcon(app)
        Text(
            app.label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )
    }
}
