package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Which app picks the settings app's pictures (#1619): Android's photo
 * picker, or the one chosen in [PicturePickActivity].
 *
 * The photo picker shows thumbnails and no file names, and Android hands it
 * every request for a picture an app makes, so a file manager never gets one
 * unless the request names it.
 */
internal object PicturePicks {
    /**
     * [com.wasimaster.wmkeyboard.core.settings.AppUiSettings.pickPicturesWithApps],
     * kept up to date by [AppTheme], which every screen of the app is under:
     * a launch cannot wait for the settings to be read.
     */
    @Volatile
    var withApps: Boolean = false

    /** The sheet of apps for up to [max] pictures, or null to use the photo picker. */
    fun appsIntent(context: Context, max: Int): Intent? =
        if (withApps) PicturePickActivity.intent(context, max) else null

    /**
     * The pictures an app sent back as [data] and [clips] that may be read:
     * no more than [max], each once. Only another app's `content:` address
     * counts. An app could name one of the keyboard's own files, which the
     * keyboard would then open with its own access and copy where the app
     * could see it, so anything else is dropped.
     */
    fun accepted(data: Uri?, clips: List<Uri>, ownPackage: String, max: Int): List<Uri> =
        (clips.ifEmpty { listOfNotNull(data) })
            .filter { allowed(it.scheme, it.authority, ownPackage) }
            .distinct()
            .take(max)

    /** See [accepted]. An authority can carry a user before an `@`, which says nothing about the provider. */
    fun allowed(scheme: String?, authority: String?, ownPackage: String): Boolean {
        val provider = authority?.substringAfterLast('@').orEmpty()
        return scheme == "content" && provider.isNotEmpty() &&
            provider != ownPackage && !provider.startsWith("$ownPackage.")
    }
}

/** [ActivityResultContracts.PickVisualMedia] for a picture, from the app the user chose ([PicturePicks]). */
internal class PickPicture : ActivityResultContracts.PickVisualMedia() {
    override fun createIntent(context: Context, input: PickVisualMediaRequest): Intent {
        val photoPicker = super.createIntent(context, input)
        return PicturePicks.appsIntent(context, 1) ?: photoPicker
    }
}

/** [ActivityResultContracts.PickMultipleVisualMedia] for pictures, from the app the user chose ([PicturePicks]). */
internal class PickPictures : ActivityResultContracts.PickMultipleVisualMedia {
    private val max: Int

    /** As many as Android's photo picker allows, or any number from an app. */
    constructor() : super() {
        max = Int.MAX_VALUE
    }

    constructor(max: Int) : super(max) {
        this.max = max
    }

    override fun createIntent(context: Context, input: PickVisualMediaRequest): Intent {
        val photoPicker = super.createIntent(context, input)
        return PicturePicks.appsIntent(context, max) ?: photoPicker
    }
}
