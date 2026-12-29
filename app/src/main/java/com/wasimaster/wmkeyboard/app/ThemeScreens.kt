package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.fonts.FontFile
import com.wasimaster.wmkeyboard.core.fonts.FontImportResult
import com.wasimaster.wmkeyboard.core.theme.pictureFileTag
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.content.R as ContentR
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import com.wasimaster.wmkeyboard.ime.ui.rememberIconFile
import com.wasimaster.wmkeyboard.ime.ui.IconDefaults
import com.wasimaster.wmkeyboard.ime.ui.ResolvedIcon
import com.wasimaster.wmkeyboard.ime.ui.resolvePackIcon
import com.wasimaster.wmkeyboard.ime.ui.SlotIcon
import com.wasimaster.wmkeyboard.core.icons.LibraryIcon
import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.icons.IconSlotGroup
import com.wasimaster.wmkeyboard.core.icons.IconSlot
import com.wasimaster.wmkeyboard.core.icons.IconPackStore
import com.wasimaster.wmkeyboard.core.icons.IconLibrary
import com.wasimaster.wmkeyboard.BuildConfig
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.settings.providerCredentials
import android.graphics.BitmapFactory
import android.os.Build
import android.os.SystemClock
import android.Manifest
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import com.wasimaster.wmkeyboard.core.util.AppToast as Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.alpha
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SelectAll
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.wasimaster.wmkeyboard.ime.KeyboardControls
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.core.net.toUri
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Collections
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PhotoLibrary
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Animation
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.PushPin
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Public
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Check
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Delete
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Redo
import com.wasimaster.wmkeyboard.core.icons.symbols.automirrored.outlined.Undo
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Edit
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileDownload
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.FileUpload
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import com.wasimaster.wmkeyboard.ime.layoutKind
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.LayoutMode
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.layout.resolveLayout
import com.wasimaster.wmkeyboard.core.layout.PanelKind
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasimaster.wmkeyboard.core.layout.panelKindForLayerKey
import com.wasimaster.wmkeyboard.core.settings.themePins
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.ime.ui.KeyboardThemeProvider
import com.wasimaster.wmkeyboard.ime.ui.LocalKbTheme
import com.wasimaster.wmkeyboard.ime.ui.popupShape
import com.wasimaster.wmkeyboard.ime.ui.popupSurfaceBorder
import com.wasimaster.wmkeyboard.ime.ui.LocalPopupHighlight
import com.wasimaster.wmkeyboard.ime.ui.popupHighlightBehind
import androidx.compose.material3.Button
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import com.wasimaster.wmkeyboard.core.ui.ScrollRail
import com.wasimaster.wmkeyboard.core.ui.rememberScrollRailState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wasimaster.wmkeyboard.core.feedback.KeySoundPlayer
import com.wasimaster.wmkeyboard.core.feedback.SoundPackStore
import com.wasimaster.wmkeyboard.core.feedback.SoundStore
import com.wasimaster.wmkeyboard.core.fonts.FontStore
import com.wasimaster.wmkeyboard.core.settings.KeySoundStyle
import com.wasimaster.wmkeyboard.core.settings.SystemMotion
import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.core.ui.ScalablePreview
import com.wasimaster.wmkeyboard.core.ui.WmSlider
import com.wasimaster.wmkeyboard.core.ui.rememberLiveSlider
import com.wasimaster.wmkeyboard.core.util.PlayServices
import com.wasimaster.wmkeyboard.core.util.requireOutputStream
import com.wasimaster.wmkeyboard.ime.ui.KeyboardFonts
import com.wasimaster.wmkeyboard.ime.ui.KeyboardBoardShape
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.addons.AddonType
import com.wasimaster.wmkeyboard.core.settings.AutoThemeTrigger
import com.wasimaster.wmkeyboard.core.settings.AppColorScope
import com.wasimaster.wmkeyboard.core.theme.AppColorSource
import com.wasimaster.wmkeyboard.core.theme.DEFAULT_KEY_GLOW_DP
import com.wasimaster.wmkeyboard.core.theme.KEY_GLOW_RANGE
import com.wasimaster.wmkeyboard.core.theme.KEY_PRESSED_GLOW_STRENGTH_RANGE
import com.wasimaster.wmkeyboard.core.theme.KEY_OVERRIDE_RADIUS_RANGE
import com.wasimaster.wmkeyboard.core.theme.LooseTheme
import com.wasimaster.wmkeyboard.core.theme.ORB_SPOT_POSITION_RANGE
import com.wasimaster.wmkeyboard.core.theme.ORB_SPOT_RADIUS_RANGE
import com.wasimaster.wmkeyboard.core.theme.OrbSpot
import com.wasimaster.wmkeyboard.core.theme.PaletteStyle
import com.wasimaster.wmkeyboard.core.theme.defaultOrbSpots
import com.wasimaster.wmkeyboard.core.theme.paletteStyleSwatch
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.ThemeSetup
import com.wasimaster.wmkeyboard.core.settings.effectiveThemeId
import com.wasimaster.wmkeyboard.core.settings.themeSelectionTarget
import com.wasimaster.wmkeyboard.core.settings.CROP_FRAME_SUFFIX
import com.wasimaster.wmkeyboard.core.settings.CROP_ORIGINAL_SUFFIX
import com.wasimaster.wmkeyboard.core.settings.RotationInterval
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.slotFixedId
import com.wasimaster.wmkeyboard.core.settings.slotPool
import com.wasimaster.wmkeyboard.core.settings.slotRandom
import com.wasimaster.wmkeyboard.core.settings.usesRandomSlot
import com.wasimaster.wmkeyboard.core.settings.SidePadScaleRange
import com.wasimaster.wmkeyboard.core.settings.ThemeGalleryStyle
import com.wasimaster.wmkeyboard.core.settings.ThemeMode
import com.wasimaster.wmkeyboard.core.settings.PoolEntry
import com.wasimaster.wmkeyboard.core.settings.rotates
import com.wasimaster.wmkeyboard.core.settings.withPickedImage
import com.wasimaster.wmkeyboard.core.settings.themeGalleryGrouped
import com.wasimaster.wmkeyboard.core.tools.PhotoBackgroundManager
import com.wasimaster.wmkeyboard.core.theme.BuiltInThemes
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_DENSITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_INTENSITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_REACTIVE_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_SCALE_RANGE
import com.wasimaster.wmkeyboard.core.theme.BOARD_EFFECT_SPEED_RANGE
import com.wasimaster.wmkeyboard.core.theme.BoardEffectKind
import com.wasimaster.wmkeyboard.core.theme.BoardEffectSpec
import com.wasimaster.wmkeyboard.core.theme.KeyLightingPattern
import com.wasimaster.wmkeyboard.core.theme.KeyLightingSpec
import com.wasimaster.wmkeyboard.core.theme.TOUCH_BLOOM_DIP_RANGE
import com.wasimaster.wmkeyboard.core.theme.TOUCH_BLOOM_LIGHT_RANGE
import com.wasimaster.wmkeyboard.core.theme.TOUCH_BLOOM_RADIUS_RANGE
import com.wasimaster.wmkeyboard.core.theme.TOUCH_BLOOM_WOBBLE_RANGE
import com.wasimaster.wmkeyboard.core.theme.TouchBloomSpec
import com.wasimaster.wmkeyboard.core.theme.KeyLightingTarget
import com.wasimaster.wmkeyboard.core.theme.KeyLightingColorMode
import com.wasimaster.wmkeyboard.core.theme.LightingPalette
import com.wasimaster.wmkeyboard.core.theme.MAX_LIGHTING_COLORS
import com.wasimaster.wmkeyboard.core.theme.KeyPressMotion
import com.wasimaster.wmkeyboard.core.theme.keyLightingColorModeOrNull
import com.wasimaster.wmkeyboard.core.theme.keyPressMotionOrNull
import com.wasimaster.wmkeyboard.core.theme.GlideTrailSpec
import com.wasimaster.wmkeyboard.core.theme.MAX_TRAIL_COLORS
import com.wasimaster.wmkeyboard.core.theme.TRAIL_FLOW_RANGE
import com.wasimaster.wmkeyboard.core.theme.TRAIL_GLOW_RANGE
import com.wasimaster.wmkeyboard.core.theme.TRAIL_RING_SIZE_RANGE
import com.wasimaster.wmkeyboard.core.theme.TRAIL_SPARKLE_AMOUNT_RANGE
import com.wasimaster.wmkeyboard.core.theme.TouchRingMode
import com.wasimaster.wmkeyboard.core.theme.TrailPalette
import com.wasimaster.wmkeyboard.core.theme.TrailSparkleKind
import com.wasimaster.wmkeyboard.core.theme.touchRingModeOrNull
import com.wasimaster.wmkeyboard.core.theme.trailSparkleKindOrNull
import com.wasimaster.wmkeyboard.ime.ui.BoardEffectPickerTile
import com.wasimaster.wmkeyboard.ime.ui.KeyLightPickerTile
import com.wasimaster.wmkeyboard.ime.ui.KeyMotionPickerTile
import com.wasimaster.wmkeyboard.ime.ui.TrailPickerTile
import com.wasimaster.wmkeyboard.ime.ui.SwatchColors
import com.wasimaster.wmkeyboard.core.theme.KeyMaterialKind
import com.wasimaster.wmkeyboard.core.theme.KeyMaterialSpec
import com.wasimaster.wmkeyboard.core.theme.KeySkinSpec
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_DECAY_RANGE
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_HUE_SPAN_RANGE
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_INTENSITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_SIZE_RANGE
import com.wasimaster.wmkeyboard.core.theme.LIGHTING_SPEED_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_BEVEL_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_EDGE_WIDTH_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_GLOSS_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_INSET_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_IRIDESCENCE_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_SOFT_SHADOW_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_LIGHT_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_SKIRT_RANGE
import com.wasimaster.wmkeyboard.core.theme.MATERIAL_TEXTURE_OPACITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.MAX_BOARD_EFFECT_COLORS
import com.wasimaster.wmkeyboard.core.theme.MaterialEdge
import com.wasimaster.wmkeyboard.core.theme.MaterialLabel
import com.wasimaster.wmkeyboard.core.theme.MaterialTexture
import com.wasimaster.wmkeyboard.core.theme.boardEffectKindOrNull
import com.wasimaster.wmkeyboard.core.theme.bounded
import com.wasimaster.wmkeyboard.core.theme.keyLightingPatternOrNull
import com.wasimaster.wmkeyboard.core.theme.keyLightingTargetOrNull
import com.wasimaster.wmkeyboard.core.theme.keyMaterialKindOrNull
import com.wasimaster.wmkeyboard.core.theme.resolveMaterial
import com.wasimaster.wmkeyboard.core.theme.DEFAULT_THEME_ID
import com.wasimaster.wmkeyboard.core.theme.builtInThemeNameRes
import com.wasimaster.wmkeyboard.core.theme.GradientSpec
import com.wasimaster.wmkeyboard.core.theme.GradientType
import com.wasimaster.wmkeyboard.core.settings.DefaultThemesPanelBuiltIns
import com.wasimaster.wmkeyboard.core.theme.DecalSpec
import com.wasimaster.wmkeyboard.core.theme.KeyEffectKind
import com.wasimaster.wmkeyboard.core.theme.KEY_OVERRIDE_LABEL_SCALE_RANGE
import com.wasimaster.wmkeyboard.core.theme.KeyOverride
import com.wasimaster.wmkeyboard.core.theme.withChangesOf
import com.wasimaster.wmkeyboard.core.theme.popupOnKeyOrNull
import com.wasimaster.wmkeyboard.core.theme.PopupHighlight
import com.wasimaster.wmkeyboard.core.theme.popupHighlightShape
import com.wasimaster.wmkeyboard.core.theme.DEFAULT_PRESSED_HIGHLIGHT_WIDTH_DP
import com.wasimaster.wmkeyboard.core.theme.PRESSED_HIGHLIGHT_WIDTH_RANGE
import com.wasimaster.wmkeyboard.core.theme.pressedKeyLook
import com.wasimaster.wmkeyboard.core.theme.withPressedKey
import com.wasimaster.wmkeyboard.core.theme.withPopupHighlight
import com.wasimaster.wmkeyboard.core.theme.EFFECT_DURATION_RANGE
import com.wasimaster.wmkeyboard.core.theme.EFFECT_GRAVITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.EFFECT_SIZE_RANGE
import com.wasimaster.wmkeyboard.core.theme.EFFECT_SPEED_RANGE
import com.wasimaster.wmkeyboard.core.theme.EFFECT_SPREAD_RANGE
import com.wasimaster.wmkeyboard.core.theme.KeyEffectColorMode
import com.wasimaster.wmkeyboard.core.theme.keyEffectColorMode
import com.wasimaster.wmkeyboard.core.theme.keyEffectKindOrNull
import com.wasimaster.wmkeyboard.core.theme.KeyShapeKind
import com.wasimaster.wmkeyboard.core.theme.MAX_DECALS
import com.wasimaster.wmkeyboard.core.theme.SECONDARY_SUGGESTION_SCALE_RANGE
import com.wasimaster.wmkeyboard.core.theme.MAX_EFFECT_IMAGES
import com.wasimaster.wmkeyboard.core.theme.MAX_THEME_VARIANTS
import com.wasimaster.wmkeyboard.core.theme.withSidePad
import com.wasimaster.wmkeyboard.core.theme.KeyTextureScale
import com.wasimaster.wmkeyboard.core.theme.keyTextureScaleOrDefault
import com.wasimaster.wmkeyboard.core.theme.SeedSwatches
import com.wasimaster.wmkeyboard.core.theme.isAnimatedImageFile
import com.wasimaster.wmkeyboard.core.theme.FROST_BACKDROP_BLUR_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_BRIGHTNESS_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_FALLBACK_OPACITY_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_GRAIN_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_RIM_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_SATURATION_RANGE
import com.wasimaster.wmkeyboard.core.theme.FrostPreset
import com.wasimaster.wmkeyboard.core.theme.FROST_DISPERSION_RANGE
import com.wasimaster.wmkeyboard.core.theme.FROST_REFRACTION_RANGE
import com.wasimaster.wmkeyboard.core.theme.FrostSpec
import com.wasimaster.wmkeyboard.core.theme.FrostStyle
import com.wasimaster.wmkeyboard.core.theme.FrostSurface
import com.wasimaster.wmkeyboard.core.theme.WINDOW_BLUR_RADIUS_RANGE
import com.wasimaster.wmkeyboard.core.theme.FrostBackdropSource
import com.wasimaster.wmkeyboard.core.theme.WallpaperBackdrop
import com.wasimaster.wmkeyboard.core.theme.WallpaperBand
import com.wasimaster.wmkeyboard.core.theme.WallpaperTones
import com.wasimaster.wmkeyboard.core.theme.withPalettePicks
import com.wasimaster.wmkeyboard.core.theme.dressedForGlass
import com.wasimaster.wmkeyboard.core.theme.pictureOnKeys
import com.wasimaster.wmkeyboard.core.theme.withPictureOnKeys
import com.wasimaster.wmkeyboard.core.theme.withImageBlur
import com.wasimaster.wmkeyboard.core.theme.IMAGE_BRIGHTNESS_MIN
import com.wasimaster.wmkeyboard.core.theme.ThemeAnimation
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import com.wasimaster.wmkeyboard.core.theme.FutoTheme
import com.wasimaster.wmkeyboard.core.theme.FutoThemeResult
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.findThemeSpec
import com.wasimaster.wmkeyboard.core.theme.alphaFraction
import com.wasimaster.wmkeyboard.core.theme.withAlphaFraction
import com.wasimaster.wmkeyboard.core.theme.brush
import com.wasimaster.wmkeyboard.core.theme.keyShapeFor
import com.wasimaster.wmkeyboard.core.theme.keyShapeKindOrNull
import com.wasimaster.wmkeyboard.core.theme.toolShapeKindOrNull
import com.wasimaster.wmkeyboard.core.theme.safeContainerKind
import com.wasimaster.wmkeyboard.core.theme.findThemeFamily
import com.wasimaster.wmkeyboard.core.theme.flattenedThemes
import com.wasimaster.wmkeyboard.core.theme.groupAsFamily
import com.wasimaster.wmkeyboard.core.theme.ThemeRegroup
import com.wasimaster.wmkeyboard.core.theme.gatheringLooks
import com.wasimaster.wmkeyboard.core.theme.separatingLooks
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.UnfoldLess
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.UnfoldMore
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Visibility
import com.wasimaster.wmkeyboard.core.theme.onColorFor
import com.wasimaster.wmkeyboard.ime.ui.DEFAULT_POPUP_ELEVATION_DP
import com.wasimaster.wmkeyboard.ime.ui.MAX_ELEVATION_DP
import com.wasimaster.wmkeyboard.core.theme.replacingMember
import com.wasimaster.wmkeyboard.core.theme.reseeded
import com.wasimaster.wmkeyboard.core.theme.selfAndVariants
import com.wasimaster.wmkeyboard.core.theme.themeFamilyName
import com.wasimaster.wmkeyboard.core.theme.themeFromSeed
import com.wasimaster.wmkeyboard.core.theme.themeName
import com.wasimaster.wmkeyboard.core.theme.withFreshIds
import com.wasimaster.wmkeyboard.core.util.MAX_THEME_BYTES
import com.wasimaster.wmkeyboard.core.util.firstJsonDocument
import com.wasimaster.wmkeyboard.core.util.readTextCapped
import com.wasimaster.wmkeyboard.core.util.requireInputStream
import com.wasimaster.wmkeyboard.core.util.runCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.SwapHoriz
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.ContentPaste
import com.wasimaster.wmkeyboard.core.theme.FlexResult
import com.wasimaster.wmkeyboard.core.theme.FlexTheme
import com.wasimaster.wmkeyboard.core.theme.deviceWallpaperPalette
import com.wasimaster.wmkeyboard.core.theme.dynamicSnyggPalette
import com.wasimaster.wmkeyboard.core.theme.GboardResult
import com.wasimaster.wmkeyboard.core.theme.GboardTheme
import com.wasimaster.wmkeyboard.core.theme.HeliResult
import com.wasimaster.wmkeyboard.core.theme.HeliTheme
import com.wasimaster.wmkeyboard.core.theme.KyngShareCode
import com.wasimaster.wmkeyboard.core.theme.ClinkTheme
import com.wasimaster.wmkeyboard.core.theme.ClinkThemeResult
import com.wasimaster.wmkeyboard.core.theme.KineticaTheme
import com.wasimaster.wmkeyboard.core.theme.KineticaThemeResult
import com.wasimaster.wmkeyboard.core.theme.MultilingTheme
import com.wasimaster.wmkeyboard.core.theme.MultilingThemeResult
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Crop169
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CropFree
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.CropSquare
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Layers
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Screenshot
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Shuffle
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Keyboard
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardHide
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Palette
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Tune
import com.wasimaster.wmkeyboard.core.ui.DisabledReason

// ---- shared helpers ----

private fun colorOf(argb: Long): Color = Color(argb.toInt())
private fun Color.argb(): Long = toArgb().toLong() and 0xFFFFFFFFL

@StringRes
private fun frostPresetLabelRes(preset: FrostPreset): Int = when (preset) {
    FrostPreset.FROSTED -> R.string.theme_glass_preset_frosted
    FrostPreset.CLEAR -> R.string.theme_glass_preset_clear
    FrostPreset.MICA -> R.string.theme_glass_preset_mica
    FrostPreset.SMOKED -> R.string.theme_glass_preset_smoked
    FrostPreset.LIQUID -> R.string.theme_glass_preset_liquid
}

@StringRes
private fun frostStyleLabelRes(style: FrostStyle): Int = when (style) {
    FrostStyle.FROSTED -> R.string.theme_glass_style_frosted
    FrostStyle.LIQUID -> R.string.theme_glass_style_liquid
}

@StringRes
private fun frostStyleDescRes(style: FrostStyle): Int = when (style) {
    FrostStyle.FROSTED -> R.string.theme_glass_style_frosted_desc
    FrostStyle.LIQUID -> R.string.theme_glass_style_liquid_desc
}

@StringRes
private fun frostBackdropLabelRes(source: FrostBackdropSource): Int = when (source) {
    FrostBackdropSource.AUTO -> R.string.theme_glass_backdrop_auto
    FrostBackdropSource.IMAGE -> R.string.theme_glass_backdrop_image
    FrostBackdropSource.WALLPAPER -> R.string.theme_glass_backdrop_wallpaper
    FrostBackdropSource.NONE -> R.string.theme_glass_backdrop_none
}

@StringRes
private fun frostBackdropDescRes(source: FrostBackdropSource): Int = when (source) {
    FrostBackdropSource.AUTO -> R.string.theme_glass_backdrop_auto_desc
    FrostBackdropSource.IMAGE -> R.string.theme_glass_backdrop_image_desc
    FrostBackdropSource.WALLPAPER -> R.string.theme_glass_backdrop_wallpaper_desc
    FrostBackdropSource.NONE -> R.string.theme_glass_backdrop_none_desc
}

@StringRes
private fun wallpaperBandLabelRes(band: WallpaperBand): Int = when (band) {
    WallpaperBand.BOTTOM -> R.string.theme_glass_wallpaper_band_bottom
    WallpaperBand.CENTER -> R.string.theme_glass_wallpaper_band_center
    WallpaperBand.TOP -> R.string.theme_glass_wallpaper_band_top
}

@StringRes
private fun frostSurfaceLabelRes(surface: FrostSurface): Int = when (surface) {
    FrostSurface.KEYS -> R.string.theme_glass_surface_keys
    FrostSurface.MODIFIER_KEYS -> R.string.theme_glass_surface_modifier_keys
    FrostSurface.ENTER_KEY -> R.string.theme_glass_surface_enter_key
    FrostSurface.SPACE_BAR -> R.string.theme_glass_surface_space_bar
    FrostSurface.BARS -> R.string.theme_glass_surface_bars
    FrostSurface.TOOLS -> R.string.theme_glass_surface_tools
    FrostSurface.CHIPS -> R.string.theme_glass_surface_chips
    FrostSurface.CARDS -> R.string.theme_glass_surface_cards
    FrostSurface.POPUPS -> R.string.theme_glass_surface_popups
    FrostSurface.MENUS -> R.string.theme_glass_surface_menus
}

internal fun themeImagesDir(context: android.content.Context): File =
    File(context.filesDir, "theme_images").apply { mkdirs() }

/** Effective (fallback-resolved) colors the editor shows for nullable fields. */
private fun ThemeSpec.effectivePressed(): Long =
    pressedKeyBackground ?: lerp(colorOf(keyBackground), colorOf(accent), 0.40f).argb()

/** As the keyboard works it out: over a picture, from the board at full strength. */
private fun ThemeSpec.effectivePopup(): Long {
    popupBackground?.let { return it }
    val pictured = backgroundImage != null || backgroundImageLandscape != null
    val board = colorOf(boardBackground).let { if (pictured && frost?.enabled != true) it.copy(alpha = 1f) else it }
    return colorOf(keyText).copy(alpha = if (dark) 0.20f else 0.06f).compositeOver(board).argb()
}

private fun ThemeSpec.effectiveToolCircle(): Long =
    toolCircleBackground ?: colorOf(keyText).copy(alpha = 0.14f)
        .compositeOver(colorOf(boardBackground)).argb()

/** The label for one of the app-wide light/dark modes. */
@StringRes
private fun themeModeLabelRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_mode_system_label
    ThemeMode.LIGHT -> R.string.theme_mode_light_label
    ThemeMode.DARK -> R.string.theme_mode_dark_label
    ThemeMode.AMOLED -> R.string.theme_mode_amoled_label
}

/**
 * What each mode does, one line, for the picker sheet. AMOLED needs it most:
 * it names a screen technology rather than a shade, so the name alone does
 * not say that it is dark, nor why anyone would want it.
 */
@StringRes
private fun themeModeDescRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_mode_system_desc
    ThemeMode.LIGHT -> R.string.theme_mode_light_desc
    ThemeMode.DARK -> R.string.theme_mode_dark_desc
    ThemeMode.AMOLED -> R.string.theme_mode_amoled_desc
}

/** What makes the auto pair change over, one line, for the picker sheet. */
@StringRes
private fun autoTriggerDescRes(trigger: AutoThemeTrigger): Int = when (trigger) {
    AutoThemeTrigger.SYSTEM -> R.string.theme_auto_trigger_system_desc
    AutoThemeTrigger.SCHEDULE -> R.string.theme_auto_trigger_schedule_desc
    AutoThemeTrigger.SUN -> R.string.theme_auto_trigger_sun_desc
}

/** How a key wears its texture, one line, for the picker sheet. */
@StringRes
private fun textureScaleDescRes(scale: KeyTextureScale): Int = when (scale) {
    KeyTextureScale.CROP -> R.string.theme_texture_scale_crop_desc
    KeyTextureScale.STRETCH -> R.string.theme_texture_scale_stretch_desc
    KeyTextureScale.TILE -> R.string.theme_texture_scale_tile_desc
}

/** What each animation moves, one line, for the picker sheet. */
@StringRes
private fun themeAnimationDescRes(anim: ThemeAnimation): Int = when (anim) {
    ThemeAnimation.NONE -> R.string.theme_animation_none_desc
    ThemeAnimation.FLOW -> R.string.theme_animation_flow_desc
    ThemeAnimation.HUE_CYCLE -> R.string.theme_animation_hue_cycle_desc
}

/** How a gradient runs its colors, one line, for the picker sheet. */
@StringRes
private fun gradientTypeDescRes(type: GradientType): Int = when (type) {
    GradientType.LINEAR -> R.string.theme_gradient_linear_desc
    GradientType.RADIAL -> R.string.theme_gradient_radial_desc
    GradientType.SWEEP -> R.string.theme_gradient_sweep_desc
}

/**
 * Sentinel for the crop dialog's "free" ratio: keep the picture's own shape.
 *
 * A value no real aspect can be, so it never collides with a preset. The
 * three presets are all wider-than-tall keyboard shapes, and a split or a
 * floating keyboard is none of them, so every one of them cropped away
 * something the user meant to keep.
 */
private const val FREE_CROP_ASPECT = -1f

/**
 * Sentinel for the crop dialog's "keyboard" ratio: the shape the docked board
 * last had on screen in that orientation ([KeyboardBoardShape]), which is the
 * box the image is centre-cropped to. A sentinel rather than the number, so a
 * remembered frame follows the board when its height setting changes.
 */
private const val KEYBOARD_CROP_ASPECT = -2f

/** What the keyboard ratio falls back to before the board has been measured. */
private const val FALLBACK_KEYBOARD_ASPECT = 2.4f

/**
 * The display name for a theme id in the same namespace as keyboardThemeId.
 * Composable so the built-in default resolves in the caller's locale; the id
 * itself is what gets stored, never this text.
 */
@Composable
internal fun themeDisplayName(settings: LiveSettings, id: String): String {
    val defaultName = stringResource(R.string.theme_default_name)
    val builtInName = builtInThemeNameRes(id)?.let { stringResource(it) }
    val customName = settings.watch { s -> s.customThemes.flattenedThemes().find { it.id == id }?.name }
    return when (id) {
        DEFAULT_THEME_ID -> defaultName
        else -> customName
            ?: builtInName
            ?: defaultName
    }
}

/**
 * What one half of the auto pair is set to, for the row that opens its picker:
 * the theme's name, or how many themes it selects from.
 */
@Composable
private fun autoSlotSummary(settings: LiveSettings, darkSlot: Boolean): String {
    val fixedId = settings.watch { it.autoTheme.slotFixedId(darkSlot) }
    if (!settings.watch { it.autoTheme.slotRandom(darkSlot) }) {
        return themeDisplayName(settings, fixedId)
    }
    val count = settings.watch { it.autoTheme.slotPool(darkSlot).size }
    if (count == 0) return themeDisplayName(settings, fixedId)
    return pluralStringResource(R.plurals.theme_auto_slot_random_summary, count, count)
}

/** One row of the theme pickers: a heading or a selectable theme. */
internal sealed interface ThemePickerRow {
    /** Where built-in themes end and the user's own begin. */
    data class Section(val label: String) : ThemePickerRow

    /** A family, with the ids of every look under it. */
    data class Family(val label: String, val memberIds: List<String>) : ThemePickerRow

    /** A selectable theme. [indented] marks it as a look inside the family above. */
    data class Choice(val id: String, val name: String, val indented: Boolean) : ThemePickerRow
}

/**
 * The selectable themes: the default row, then built-ins, then the user's own.
 *
 * Inside each section the themes that stand alone come first and the families
 * follow, each under its own heading with its looks indented. Order matters
 * here rather than being cosmetic: a family used to be followed by whatever
 * came next in the list, so the four standalone built-ins after Deep sea read
 * as looks of Deep sea, and the user's themes ran on from the built-ins with
 * nothing to mark the join. Sorting the standalone ones to the front means a
 * bare row can never trail a family heading.
 */
@Composable
internal fun themePickerRows(settings: LiveSettings, defaultInBuiltIns: Boolean = false): List<ThemePickerRow> {
    val context = LocalContext.current
    return themePickerRows(
        builtIns = BuiltInThemes,
        customs = settings.watch { it.customThemes },
        defaultName = stringResource(R.string.theme_default_name),
        builtInLabel = stringResource(R.string.theme_picker_section_builtin_label),
        customLabel = stringResource(R.string.theme_picker_section_custom_label),
        familyName = { themeFamilyName(context, it) },
        name = { themeName(context, it) },
        defaultInBuiltIns = defaultInBuiltIns,
    )
}

/**
 * [themePickerRows] without the resources, so the ordering rule it exists to
 * hold can be tested. Names arrive as lambdas because a built-in resolves its
 * through the resources and a custom one carries its own.
 */
internal fun themePickerRows(
    builtIns: List<ThemeSpec>,
    customs: List<ThemeSpec>,
    defaultName: String,
    builtInLabel: String,
    customLabel: String,
    familyName: (ThemeSpec) -> String,
    name: (ThemeSpec) -> String,
    /**
     * The default theme as the first built-in rather than above every section.
     * For a picker with an Inherit row on top (issue #806): "Default (system)"
     * right under it read as a second way to follow the theme that is set, and
     * pinned a panel to the Material You theme instead.
     */
    defaultInBuiltIns: Boolean = false,
): List<ThemePickerRow> {
    val rows = mutableListOf<ThemePickerRow>()
    val defaultRow = ThemePickerRow.Choice(DEFAULT_THEME_ID, defaultName, indented = false)
    if (!defaultInBuiltIns || builtIns.isEmpty()) rows += defaultRow
    val sections = listOf(
        builtInLabel to builtIns,
        customLabel to customs.sortedBy { it.name.lowercase() },
    )
    for ((label, entries) in sections) {
        if (entries.isEmpty()) continue
        rows += ThemePickerRow.Section(label)
        if (defaultInBuiltIns && entries === builtIns) rows += defaultRow
        val (families, singles) = entries.partition { it.variants.isNotEmpty() }
        singles.forEach { rows += ThemePickerRow.Choice(it.id, name(it), indented = false) }
        for (family in families) {
            val members = family.selfAndVariants()
            rows += ThemePickerRow.Family(familyName(family), members.map { it.id })
            members.forEach { rows += ThemePickerRow.Choice(it.id, name(it), indented = true) }
        }
    }
    return rows
}

/** The name of a family, above its looks. */
@Composable
private fun ThemePickerHeading(label: String, control: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (control != null) {
            control()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Where one part of the list ends and the next begins. Quieter than a family
 * heading and carries a rule above it, so the two never read as the same thing.
 */
@Composable
private fun ThemePickerSectionHeading(label: String) {
    HorizontalDivider(Modifier.padding(top = 16.dp))
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

@Composable
private fun ThemePickerChoiceRow(
    name: String,
    selected: Boolean,
    indented: Boolean,
    onClick: () -> Unit,
    multiSelect: Boolean = false,
    enabled: Boolean = true,
    /**
     * Drawn small beside the name (#1306): two copies of one theme, or a
     * family's looks, read the same by name alone. Null draws the name only.
     */
    theme: ThemeSpec? = null,
    /** Key borders is off, so [theme] is drawn without them; see [ThemePreview]. */
    bareKeys: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = if (indented) 12.dp else 0.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (multiSelect) {
            Checkbox(checked = selected, onCheckedChange = { onClick() }, enabled = enabled)
        } else {
            RadioButton(selected = selected, onClick = onClick)
        }
        Spacer(Modifier.width(8.dp))
        if (theme != null) {
            Box(modifier = Modifier.width(ThemePickerThumbWidth)) {
                ThemePreview(theme, animatedBadge = false, cached = true, bareKeys = bareKeys)
            }
            Spacer(Modifier.width(12.dp))
        }
        Text(name, modifier = Modifier.weight(1f))
    }
}

/** How wide a theme's thumbnail is in the pickers' rows. */
private val ThemePickerThumbWidth = 72.dp

/**
 * The list of every selectable theme, for one half of the auto pair.
 *
 * Two modes in one dialog rather than two dialogs: the half either shows one
 * theme, which is what it has always done, or selects from a set. The control
 * at the top swaps the radio buttons for checkboxes, so the list itself, and
 * the reading of it, stay the same either way.
 */
@Composable
private fun ThemePickerDialog(
    title: String,
    settings: LiveSettings,
    selectedId: String,
    randomOn: Boolean,
    poolIds: Set<String>,
    onModeChange: (Boolean) -> Unit,
    onPick: (String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val rows = themePickerRows(settings)
    val customs = settings.watch { it.customThemes }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ChoiceControl(
                    options = listOf(
                        false to stringResource(R.string.theme_auto_slot_mode_one_label),
                        true to stringResource(R.string.theme_auto_slot_mode_random_label),
                    ),
                    selected = randomOn,
                    modifier = Modifier.padding(bottom = 4.dp),
                    label = stringResource(R.string.theme_auto_slot_mode_label),
                    detail = { random ->
                        ChoiceDetail(
                            icon = if (random) Icons.Outlined.Shuffle else Icons.Outlined.Palette,
                        )
                    },
                    onChange = onModeChange,
                )
                if (randomOn) {
                    Text(
                        stringResource(R.string.theme_auto_slot_random_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                for (row in rows) {
                    when (row) {
                        is ThemePickerRow.Section -> ThemePickerSectionHeading(row.label)
                        is ThemePickerRow.Family -> ThemePickerHeading(row.label) {
                            if (randomOn) FamilyPoolCheckbox(row.memberIds, poolIds, onToggle)
                        }
                        // Opens on the theme it is already set to. The list is
                        // every built-in plus every theme the user made, so the
                        // row that is on is routinely well below the fold.
                        is ThemePickerRow.Choice -> ScrollAnchor(row.id == selectedId) {
                            val inPool = row.id in poolIds
                            ThemePickerChoiceRow(
                                name = row.name,
                                selected = if (randomOn) inPool else row.id == selectedId,
                                indented = row.indented,
                                theme = remember(row.id, customs) { findThemeSpec(row.id, customs) },
                                bareKeys = settings.watch { it.accessibility.bareKeys },
                                multiSelect = randomOn,
                                // The set cannot be emptied: a half that selects
                                // at random from nothing has nothing to show.
                                enabled = !randomOn || !inPool || poolIds.size > 1,
                                onClick = {
                                    if (randomOn) onToggle(row.id, !inPool) else onPick(row.id)
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_done)) }
        },
    )
}

/**
 * The checkbox on a family heading: adds every look in the family to the set,
 * or takes them all out. Indeterminate while only some of them are in it, which
 * is a state the per-look checkboxes can reach on their own.
 */
@Composable
private fun FamilyPoolCheckbox(
    memberIds: List<String>,
    poolIds: Set<String>,
    onToggle: (String, Boolean) -> Unit,
) {
    val inPool = memberIds.count { it in poolIds }
    val state = when (inPool) {
        0 -> ToggleableState.Off
        memberIds.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    val label = stringResource(R.string.theme_picker_family_select_desc)
    TriStateCheckbox(
        state = state,
        onClick = {
            val add = state != ToggleableState.On
            memberIds.forEach { onToggle(it, add) }
        },
        modifier = Modifier.semantics { contentDescription = label },
    )
}

/**
 * [ThemePickerDialog] with an "Inherit" row at the top, for a keyboard mode —
 * where having no theme of its own is the default and the common case.
 */
@Composable
internal fun ModeThemePickerDialog(
    settings: LiveSettings,
    selectedId: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
    /** The layout editor borrows this picker for a layout's or a layer's theme. */
    title: String = stringResource(R.string.theme_mode_picker_title),
) {
    val inheritLabel = stringResource(R.string.theme_mode_inherit_label)
    val rows = themePickerRows(settings, defaultInBuiltIns = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ScrollAnchor(selectedId == null) {
                    ThemePickerChoiceRow(
                        name = inheritLabel,
                        selected = selectedId == null,
                        indented = false,
                        onClick = { onPick(null) },
                    )
                }
                for (row in rows) {
                    when (row) {
                        is ThemePickerRow.Section -> ThemePickerSectionHeading(row.label)
                        is ThemePickerRow.Family -> ThemePickerHeading(row.label)
                        is ThemePickerRow.Choice -> ScrollAnchor(row.id == selectedId) {
                            ThemePickerChoiceRow(
                                name = row.name,
                                selected = row.id == selectedId,
                                indented = row.indented,
                                onClick = { onPick(row.id) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_done)) }
        },
    )
}

/** The name of a key shape, in the language of the device. */
@Composable
internal fun keyShapeName(kind: KeyShapeKind): String = stringResource(
    when (kind) {
        KeyShapeKind.NONE -> R.string.theme_key_shape_none_label
        KeyShapeKind.ROUNDED -> R.string.theme_key_shape_rounded_label
        KeyShapeKind.SHARP -> R.string.theme_key_shape_sharp_label
        KeyShapeKind.PILL -> R.string.theme_key_shape_pill_label
        KeyShapeKind.CUT -> R.string.theme_key_shape_cut_label
        KeyShapeKind.SQUIRCLE -> R.string.theme_key_shape_squircle_label
        KeyShapeKind.ARCH -> R.string.theme_key_shape_arch_label
        KeyShapeKind.LEAF -> R.string.theme_key_shape_leaf_label
        KeyShapeKind.SLANT -> R.string.theme_key_shape_slant_label
        KeyShapeKind.HEXAGON -> R.string.theme_key_shape_hexagon_label
        KeyShapeKind.SCALLOP -> R.string.theme_key_shape_scallop_label
        KeyShapeKind.TICKET -> R.string.theme_key_shape_ticket_label
        KeyShapeKind.CIRCLE -> R.string.theme_key_shape_circle_label
        KeyShapeKind.COOKIE -> R.string.theme_key_shape_cookie_label
        KeyShapeKind.SUNNY -> R.string.theme_key_shape_sunny_label
        KeyShapeKind.FLOWER -> R.string.theme_key_shape_flower_label
        KeyShapeKind.CLOVER -> R.string.theme_key_shape_clover_label
        KeyShapeKind.OVAL -> R.string.theme_key_shape_oval_label
        KeyShapeKind.SEMICIRCLE -> R.string.theme_key_shape_semicircle_label
        KeyShapeKind.TRIANGLE -> R.string.theme_key_shape_triangle_label
        KeyShapeKind.ARROW -> R.string.theme_key_shape_arrow_label
        KeyShapeKind.FAN -> R.string.theme_key_shape_fan_label
        KeyShapeKind.DIAMOND -> R.string.theme_key_shape_diamond_label
        KeyShapeKind.CLAMSHELL -> R.string.theme_key_shape_clamshell_label
        KeyShapeKind.PENTAGON -> R.string.theme_key_shape_pentagon_label
        KeyShapeKind.GEM -> R.string.theme_key_shape_gem_label
        KeyShapeKind.VERY_SUNNY -> R.string.theme_key_shape_very_sunny_label
        KeyShapeKind.COOKIE_4 -> R.string.theme_key_shape_cookie_4_label
        KeyShapeKind.COOKIE_6 -> R.string.theme_key_shape_cookie_6_label
        KeyShapeKind.COOKIE_7 -> R.string.theme_key_shape_cookie_7_label
        KeyShapeKind.COOKIE_9 -> R.string.theme_key_shape_cookie_9_label
        KeyShapeKind.CLOVER_8 -> R.string.theme_key_shape_clover_8_label
        KeyShapeKind.BURST -> R.string.theme_key_shape_burst_label
        KeyShapeKind.SOFT_BURST -> R.string.theme_key_shape_soft_burst_label
        KeyShapeKind.BOOM -> R.string.theme_key_shape_boom_label
        KeyShapeKind.SOFT_BOOM -> R.string.theme_key_shape_soft_boom_label
        KeyShapeKind.PUFFY -> R.string.theme_key_shape_puffy_label
        KeyShapeKind.PUFFY_DIAMOND -> R.string.theme_key_shape_puffy_diamond_label
        KeyShapeKind.GHOST -> R.string.theme_key_shape_ghost_label
        KeyShapeKind.PIXEL_CIRCLE -> R.string.theme_key_shape_pixel_circle_label
        KeyShapeKind.PIXEL_TRIANGLE -> R.string.theme_key_shape_pixel_triangle_label
        KeyShapeKind.BUN -> R.string.theme_key_shape_bun_label
        KeyShapeKind.HEART -> R.string.theme_key_shape_heart_label
    },
)

/**
 * One key drawn in [kind], at the size and the proportions of a real key so the
 * shape reads the way it will on the keyboard. [radiusDp] is the theme's own
 * key radius, which two of the shapes follow.
 *
 * A letter key on a phone is about 31 dp across and 48 dp tall — taller than it
 * is wide. The swatch used to be 52 x 34, half again as wide as it was tall,
 * which flattered every shape that leans or points: a slant that eats a third
 * of a real key barely tilted, and the radius slider looked far gentler than it
 * is. Drawing the swatch at the real size means the same radius in dp draws the
 * same corner here and on the keyboard.
 */
@Composable
internal fun KeyShapeSwatch(kind: KeyShapeKind, radiusDp: Int, color: Color) {
    val shape = keyShapeFor(kind, radiusDp, bleedDp = KeySwatchGapDp)
    Box(
        modifier = Modifier
            // The horizontal room a key has either side of it on the keyboard,
            // which is what a leaning shape spills into. Without it the slant
            // would draw over whatever sits beside the swatch.
            .padding(horizontal = KeySwatchGapDp.dp)
            .width(31.dp)
            .height(48.dp)
            .then(
                if (kind == KeyShapeKind.NONE) {
                    // No shape fills nothing, and an empty slot reads as a swatch
                    // that failed to draw. A dashed line marks where the key sits
                    // without giving it an edge.
                    Modifier.drawBehind {
                        drawOutline(
                            outline = shape.createOutline(size, layoutDirection, this),
                            color = color,
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                                ),
                            ),
                        )
                    }
                } else {
                    Modifier.background(color, shape)
                },
            ),
    )
}

/** The keyboard's own horizontal key gap, which [KeyShapeSwatch] reproduces. */
private const val KeySwatchGapDp = 2.5f

/**
 * Small preview of a theme image file, for the editor's picker rows — a
 * texture, a press-effect particle, a background. Falls back to the plain
 * image glyph while there is nothing to show, so an unset row looks exactly
 * as it always has.
 *
 * The thumbnail keeps the picture's own shape. It used to be cropped square,
 * which is the one thing a preview must not do here: a wallpaper picked for
 * a phone screen is about half as wide as it is tall, and a centre crop threw
 * away everything the choice was made on — two different photos of the same
 * sky came back as the same blue square. It is fitted inside the 40 dp slot
 * instead, so the row's layout never moves and nothing is cut off.
 */
@Composable
internal fun ImageThumb(path: String?) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) {
            path?.let { p ->
                runCatching {
                    val bounds = android.graphics.BitmapFactory.Options()
                        .apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(p, bounds)
                    val sample = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / THUMB_DECODE_PX)
                    val opts = android.graphics.BitmapFactory.Options()
                        .apply { inSampleSize = sample }
                    android.graphics.BitmapFactory.decodeFile(p, opts)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        // The slot stays 40 dp square whatever the picture is; the image takes
        // as much of it as its own aspect allows, so the row beside it never
        // shifts as a thumbnail loads.
        Box(modifier = Modifier.size(THUMB_BOX_DP.dp), contentAlignment = Alignment.Center) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1))
                    .clip(RoundedCornerShape(6.dp)),
            )
        }
    } else {
        Icon(Icons.Outlined.Image, contentDescription = null)
    }
}

/** The square slot a picker-row thumbnail is fitted into, in dp. */
private const val THUMB_BOX_DP = 40

/** Longest edge a picker-row thumbnail decodes to; the box is [THUMB_BOX_DP]. */
private const val THUMB_DECODE_PX = 96

/** What chips draw with when a theme sets no chip radius; mirrors the keyboard. */
private const val DefaultChipRadiusDp = 12

/** Width of one tile in [KeyShapePickerDialog]: room for "4-sided cookie" on two lines. */
private const val ShapeTileWidthDp = 64

/**
 * Grid of every key shape, each drawn over its name, the picked one on a filled
 * tile. Shared by every shape a theme sets (keys, popups, tools, chips, menus
 * and cards), hence the caller's [title].
 *
 * A grid rather than the radio list it was: with the Material shapes of #1515
 * there are over forty, and a list of them was a long scroll in which the shape
 * the eye picks by sat at the far end of each row from the button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KeyShapePickerDialog(
    selected: KeyShapeKind?,
    radiusDp: Int,
    onPick: (KeyShapeKind) -> Unit,
    onDismiss: () -> Unit,
    @StringRes title: Int = R.string.theme_key_shape_title,
    // The menu and card shapes may be left on "Automatic", which derives a
    // safe shape instead of naming one; those pickers pass a reset handler.
    onAuto: (() -> Unit)? = null,
    // Only keys may have no shape at all (issue #149): a popup, a chip or a
    // card with no outline is its text floating over the board. The key
    // shape picker is the one caller that passes true.
    offerNone: Boolean = false,
    // What leaving it to [onAuto] is called, where it names no safe shape.
    @StringRes autoLabel: Int = R.string.theme_shape_auto_safe_label,
) {
    val scroll = rememberScrollState()
    // Where the grid sits in the column and where the picked tile sits in the
    // grid, so the dialog opens scrolled to the shape in use (the Heart is
    // eleven rows down).
    var gridTop by remember { mutableIntStateOf(-1) }
    var pickedTop by remember { mutableIntStateOf(-1) }
    LaunchedEffect(gridTop, pickedTop) {
        if (gridTop >= 0 && pickedTop > 0) scroll.scrollTo(gridTop + pickedTop)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(scroll)) {
                if (onAuto != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAuto() }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == null, onClick = { onAuto() })
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(autoLabel),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPlaced { gridTop = it.positionInParent().y.roundToInt() },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (kind in KeyShapeKind.entries) {
                        if (kind == KeyShapeKind.NONE && !offerNone) continue
                        val picked = kind == selected
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(ShapeTileWidthDp.dp)
                                .then(
                                    if (picked) {
                                        Modifier.onPlaced { pickedTop = it.positionInParent().y.roundToInt() }
                                    } else {
                                        Modifier
                                    },
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (picked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                )
                                .selectable(selected = picked, role = Role.RadioButton, onClick = { onPick(kind) })
                                .padding(vertical = 6.dp),
                        ) {
                            KeyShapeSwatch(
                                kind = kind,
                                radiusDp = radiusDp,
                                // The picked shape carries the accent, so the tile
                                // that is on reads at a glance from the swatches.
                                color = if (picked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                keyShapeName(kind),
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                modifier = Modifier.padding(horizontal = 2.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/** `7:00 AM` / `19:00`, following the phone's own 12-vs-24-hour setting. */
@Composable
private fun formatMinutesOfDay(minutes: Int): String {
    val context = LocalContext.current
    val calendar = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, minutes / 60)
        set(java.util.Calendar.MINUTE, minutes % 60)
    }
    // The Android formatter, not java.text's: only this one honours the
    // "use 24-hour format" switch, which is a system setting rather than
    // something the locale decides.
    return android.text.format.DateFormat.getTimeFormat(context).format(calendar.time)
}

/** Clock-face picker for one of the auto-theme switchover times. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeOfDayPickerDialog(
    title: String,
    minutes: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = minutes / 60,
        initialMinute = minutes % 60,
        is24Hour = android.text.format.DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) {
                Text(stringResource(R.string.theme_time_set_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * One theme's editor, as flights name it.
 *
 * The navigation route with its argument filled in, which is what a flight is
 * keyed on: the pattern (`theme_edit/{themeId}`) is the same string for every
 * theme and would hang one key on all of them.
 */
internal fun themeEditRoute(themeId: String): String = "theme_edit/$themeId"

/**
 * The name the theme editor's heading wears: the look the route names, as the
 * user typed it.
 *
 * Read by the nav graph rather than by the editor, because the heading belongs
 * to the frame around it. Null for a theme that is not there — a stale link, or
 * one deleted from under the back stack — and the frame then falls back to the
 * generic title.
 */
@Composable
internal fun themeEditTitle(settings: LiveSettings, themeId: String): String? =
    settings.watch { s ->
        s.customThemes.findThemeFamily(themeId)
            ?.selfAndVariants()
            ?.find { it.id == themeId }
    }
        ?.let { themeName(it) }
        ?.takeIf { it.isNotBlank() }

// ---- theme gallery ----

/**
 * What one picked theme file came to: how many gallery entries it added, 0 when
 * it could not be read, and what a one-file import says about it. A null
 * [message] means a dialog of the importer's own takes it from there.
 */
private class ThemeFileOutcome(val saved: Int, val message: String?, val lostPictures: Int = 0) {
    companion object {
        fun failed(message: String) = ThemeFileOutcome(0, message)
    }
}

/**
 * The one message a batch import ends on: how many themes came in, then the
 * files that did not, by name, so the user knows which to look at.
 */
private fun themeBatchSummary(
    context: android.content.Context,
    saved: Int,
    failed: List<String>,
    lostPictures: Int = 0,
): String =
    buildString {
        append(context.resources.safeQuantityString(R.plurals.theme_import_batch_saved, saved, saved))
        if (failed.isNotEmpty()) {
            append("\n\n").append(
                context.resources.safeQuantityString(
                    R.plurals.theme_import_batch_failed,
                    failed.size,
                    failed.size,
                    failed.joinToString(", "),
                ),
            )
        }
        appendLostPictures(context, lostPictures, R.plurals.theme_import_lost_pictures)
    }

/** A picked theme file as read, before it is stored: the theme, or what to say instead. */
private class ReadThemeFile(val unpacked: UnpackedTheme?, val openLook: Int, val error: Int)

/**
 * Reads the theme file at [uri] under [id], its pictures written out. Blocking.
 *
 * A file this app wrote decodes as itself. Anything else is read for the
 * colours it names before the plain decoder is tried: that one takes any JSON
 * object at all, and turned a chat assistant's theme into the default grey with
 * the file's name on it. The plain decoder's answer only counts when it sets
 * something, for the same reason.
 */
private fun readThemeFile(context: android.content.Context, uri: android.net.Uri, id: String): ReadThemeFile {
    val text = runCatching { context.contentResolver.readTextCapped(uri, MAX_THEME_BYTES) }.getOrNull()
        ?.firstJsonDocument()
        ?: return ReadThemeFile(null, 0, R.string.theme_import_unreadable_error)
    val ours = WMFileTypes.looksLikeThemeExport(text)
    val parsed = if (ours) {
        ThemeCodec.decode(text)
    } else {
        LooseTheme.read(text) ?: ThemeCodec.decode(text)?.takeUnless(ThemeCodec::isBlank)
    }
    // A theme of the app's own that does not parse is a damaged file, not the
    // wrong one, and saying "not a theme" sent people looking for another.
    parsed ?: return ReadThemeFile(
        null,
        0,
        if (ours) R.string.theme_import_damaged_error else R.string.theme_import_wrong_file_error,
    )
    return ReadThemeFile(UnpackedTheme.of(context, parsed, id), ThemeCodec.openLook(text), 0)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemesScreen(
    repository: SettingsRepository,
    settings: LiveSettings,
    onNavigate: (String) -> Unit,
    onEditTheme: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbar = LocalSettingsSnackbar.current

    // Export: pick a destination file, then write the pending theme's JSON
    // (with the background image embedded as base64) into it. The number is the look the card shows, for the import to open.
    var pendingExport by remember { mutableStateOf<Pair<ThemeSpec, Int>?>(null) }
    // The fonts, icons and shapes that go in the same file, when asked for.
    var pendingSetup by remember { mutableStateOf<ThemeSetup?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ThemeCodec.MIME_TYPE)
    ) { uri ->
        val (theme, openLook) = pendingExport ?: return@rememberLauncherForActivityResult
        val setup = pendingSetup
        pendingExport = null
        pendingSetup = null
        if (uri != null) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    val full = listOf(theme).withPhotosOnShow(repository).single()
                    ThemeExport.toFile(context, uri, full, openLook, setup)
                }?.let { message = it }
            }
        }
    }
    // Picked themes, all in one zip of theme files, parked like [pendingExport].
    var pendingBulkExport by remember { mutableStateOf<List<ThemeSpec>?>(null) }
    // How many themes a zip of theme files has given so far, while one is
    // being read; null the rest of the time.
    var bundleRead by remember { mutableStateOf<Int?>(null) }
    val bulkExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(PackBundle.MIME_TYPE)
    ) { uri ->
        val themes = pendingBulkExport
        pendingBulkExport = null
        if (uri == null || themes == null) return@rememberLauncherForActivityResult
        scope.launch {
            var lost = 0
            val ok = withContext(Dispatchers.IO) {
                val full = themes.withPhotosOnShow(repository)
                runCatching {
                    context.contentResolver.requireOutputStream(uri).use { out ->
                        PackBundle.write(
                            out,
                            full.map { theme ->
                                "${theme.name.ifBlank { "theme" }}.${ThemeCodec.FILE_EXTENSION}" to { stream: java.io.OutputStream ->
                                    lost += ThemeExport.write(theme, openLook = 0, out = stream)
                                }
                            },
                        )
                    }
                }.isSuccess
            }
            message = if (ok) {
                buildString {
                    append(context.resources.safeQuantityString(R.plurals.pick_exported_message, themes.size, themes.size))
                    appendLostPictures(context, lost, R.plurals.theme_export_lost_pictures)
                }
            } else {
                context.getString(R.string.pick_export_error)
            }
        }
    }
    // Whatever the last import had to say, shown in a dialog. A theme file
    // carries no format tag, so a file that is not one decodes to an
    // all-defaults theme or to nothing at all — either way the user has to be
    // told, or picking the wrong file looks like the button doing nothing.
    /**
     * Runs [one] over every file picked, for the import buttons whose picker
     * takes several files at once. One file says what that importer always
     * said. Several end on one summary rather than a dialog per file: how many
     * themes came in, and the names of the files that could not be read.
     *
     * Each file gets its own id stem. Files read in the same millisecond would
     * otherwise share one, and the second would replace the first.
     */
    fun importThemeFiles(
        uris: List<android.net.Uri>,
        one: suspend (uri: android.net.Uri, id: String, alone: Boolean) -> ThemeFileOutcome,
    ) {
        if (uris.isEmpty()) return
        scope.launch {
            val stamp = System.currentTimeMillis()
            if (uris.size == 1) {
                one(uris.single(), "custom_$stamp", true).message?.let { message = it }
                return@launch
            }
            var saved = 0
            val failed = ArrayList<String>()
            uris.forEachIndexed { index, uri ->
                val outcome = one(uri, "custom_${stamp}_b$index", false)
                if (outcome.saved > 0) {
                    saved += outcome.saved
                } else {
                    failed += withContext(Dispatchers.IO) { WMFileTypes.displayName(context, uri) }
                }
            }
            message = themeBatchSummary(context, saved, failed)
        }
    }
    /**
     * One theme file, or a zip of them. [into] is a batch of picked files
     * gathering its themes for one write at the end ([importWmThemeFiles]):
     * the themes go there instead of into the store, and the progress count
     * runs on from what the batch already has.
     */
    suspend fun importWmTheme(
        uri: android.net.Uri,
        id: String,
        alone: Boolean,
        into: MutableList<ThemeSpec>? = null,
    ): ThemeFileOutcome {
        // A zip of theme files, as Export selected writes: every theme in it,
        // none switched to, the way a batch of files comes in.
        if (withContext(Dispatchers.IO) { ThemeBundles.isBundle(context, uri) }) {
            val base = into?.size ?: 0
            if (into == null) bundleRead = 0
            val read = try {
                withContext(Dispatchers.IO) { ThemeBundles.read(context, uri, id) { bundleRead = base + it } }
            } finally {
                if (into == null) bundleRead = null
            }
            if (read.themes.isEmpty()) {
                return ThemeFileOutcome.failed(context.getString(R.string.theme_import_wrong_file_error))
            }
            if (into != null) {
                into += read.themes
                return ThemeFileOutcome(read.themes.size, null, read.lostPictures)
            }
            // One write for the whole zip, never one per theme: see ThemeBundles.
            // The ids are fresh, so nothing is replaced.
            repository.replaceCustomThemes(emptyList(), read.themes)
            return ThemeFileOutcome(
                read.themes.size,
                themeBatchSummary(context, read.themes.size, read.failed, read.lostPictures),
            )
        }
        val file = withContext(Dispatchers.IO) { readThemeFile(context, uri, id) }
        val unpacked = file.unpacked ?: return ThemeFileOutcome.failed(context.getString(file.error))
        val stored = unpacked.theme
        if (into != null) {
            into += stored
            return ThemeFileOutcome(1, null, unpacked.lostPictures)
        }
        repository.upsertCustomTheme(stored)
        // One file is applied, as it always was. A batch is not: switching to
        // each in turn would land on whichever file came last, which is not a
        // choice the user made. A family opens on the look it was exported
        // from, not always on its first one (#1825).
        if (alone) repository.setKeyboardThemeId(unpacked.lookId(file.openLook))
        return ThemeFileOutcome(1, themeImportedMessage(context, stored.name, unpacked), unpacked.lostPictures)
    }
    /**
     * Theme files picked together, zips of them included: read one at a time
     * with the progress dialog counting, then saved in one write, as a zip's
     * themes are. A file at a time had each one rewrite the whole settings
     * store and the theme library (see ThemeBundles). One file goes the way
     * it always went, switched to.
     */
    fun importWmThemeFiles(uris: List<android.net.Uri>) {
        if (uris.size <= 1) {
            importThemeFiles(uris) { uri, id, alone -> importWmTheme(uri, id, alone) }
            return
        }
        scope.launch {
            val stamp = System.currentTimeMillis()
            val gathered = ArrayList<ThemeSpec>()
            val failed = ArrayList<String>()
            var lost = 0
            bundleRead = 0
            try {
                uris.forEachIndexed { index, uri ->
                    val before = gathered.size
                    lost += importWmTheme(uri, "custom_${stamp}_b$index", alone = false, into = gathered).lostPictures
                    if (gathered.size == before) {
                        failed += withContext(Dispatchers.IO) { WMFileTypes.displayName(context, uri) }
                    }
                    bundleRead = gathered.size
                }
                if (gathered.isNotEmpty()) repository.replaceCustomThemes(emptyList(), gathered)
            } finally {
                bundleRead = null
            }
            message = themeBatchSummary(context, gathered.size, failed, lost)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importWmThemeFiles(uris) }
    suspend fun importFlorisTheme(uri: android.net.Uri, base: String): ThemeFileOutcome {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.requireInputStream(uri).use {
                    FlexTheme.read(it, dynamicSnyggPalette(context))
                }
            }.getOrElse { FlexResult.Unreadable }
        }
        if (result !is FlexResult.Converted) {
            return ThemeFileOutcome.failed(context.getString(R.string.import_floris_unreadable_body))
        }
        val dir = withContext(Dispatchers.IO) { themeImagesDir(context) }
        val stored = withContext(Dispatchers.IO) {
            result.themes.mapIndexed { index, converted ->
                // A day and night pair need distinct ids: the extracted
                // image file names are keyed on the id, so a shared one
                // would have the second theme overwrite the first's images.
                converted.stored(
                    if (index == 0) base else "${base}_v$index",
                    dir,
                    FontStore.get(context),
                )
            }
        }
        // One entry, not N: an extension's themes are the looks of one
        // theme, named after the extension itself.
        val entry = groupAsFamily(stored, result.title)
        repository.upsertCustomTheme(entry)
        // Saved, not switched to. A converted theme is exactly the thing
        // worth looking at before it becomes the keyboard.
        return ThemeFileOutcome(
            1,
            if (stored.size >= 2) {
                context.safeString(
                    R.string.import_floris_done_family,
                    themeFamilyName(context, entry),
                    stored.size,
                )
            } else {
                context.resources.safeQuantityString(
                    R.plurals.import_floris_done,
                    stored.size,
                    stored.size,
                )
            },
        )
    }
    val florisLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importThemeFiles(uris) { uri, id, _ -> importFlorisTheme(uri, id) } }
    // A FUTO theme is a ZIP, read and saved the way the file dialog does it.
    suspend fun importFutoTheme(uri: android.net.Uri, id: String): ThemeFileOutcome {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.requireInputStream(uri).use { FutoTheme.read(it, deviceWallpaperPalette(context)) }
            }.getOrElse { FutoThemeResult.Unreadable }
        }
        return if (result is FutoThemeResult.Converted) {
            ThemeFileOutcome(1, saveFutoTheme(context, repository, result, id))
        } else {
            ThemeFileOutcome.failed(context.getString(R.string.import_futo_theme_unreadable_body))
        }
    }
    val futoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importThemeFiles(uris) { uri, id, _ -> importFutoTheme(uri, id) } }
    // HeliBoard and LeanType have no theme file: a theme is a line of JSON,
    // copied out of their colour screen and pasted into a forum post. So this
    // import takes text from either source, and the button opens a two-way
    // chooser rather than a file picker.
    var heliChooser by remember { mutableStateOf(false) }
    suspend fun heliTheme(text: String?, id: String): ThemeFileOutcome {
        if (text.isNullOrBlank()) {
            return ThemeFileOutcome.failed(context.getString(R.string.import_heli_clipboard_empty_body))
        }
        val result = withContext(Dispatchers.Default) { HeliTheme.read(text) }
        if (result !is HeliResult.Converted) {
            return ThemeFileOutcome.failed(context.getString(R.string.import_heli_unreadable_body))
        }
        val stored = result.theme.copy(id = id)
        repository.upsertCustomTheme(stored)
        // Saved, not switched to, for the reason the FlorisBoard import is:
        // a converted theme is the thing worth looking at first.
        return ThemeFileOutcome(
            1,
            buildString {
                append(
                    context.safeString(
                        R.string.import_heli_done,
                        stored.name,
                        result.coloursUsed,
                        result.coloursRead,
                    ),
                )
                // The same list the other two imports show. "N of M colours" on
                // its own never said which M − N, and for the all-colours export
                // it is nearly always the emoji board.
                if (result.dropped.isNotEmpty()) {
                    append("\n\n").append(context.getString(R.string.import_repairs_pending_title))
                    for (line in result.dropped) append("\n• ").append(heliDroppedLine(context, line))
                }
            },
        )
    }
    suspend fun applyHeliTheme(text: String?) {
        message = heliTheme(text, "custom_${System.currentTimeMillis()}").message
    }
    // A Kyng share code is one line of text (`KBTH1.…`), so its button reads
    // the clipboard straight away. Only a palette the user built in Kyng
    // carries colours; see KyngShareCode.
    suspend fun applyKyngTheme(text: String?) {
        val id = "custom_${System.currentTimeMillis()}"
        val result = withContext(Dispatchers.Default) { KyngShareCode.read(text.orEmpty(), id) }
        message = when (result) {
            is KyngShareCode.Result.Converted -> {
                repository.upsertCustomTheme(result.theme)
                buildString {
                    append(context.safeString(R.string.import_kyng_done, result.theme.name))
                    if (result.catalogParts.isNotEmpty()) {
                        append("\n\n").append(context.getString(R.string.import_kyng_catalog_parts))
                    }
                }
            }
            is KyngShareCode.Result.CatalogPaletteOnly -> context.getString(R.string.import_kyng_catalog_palette)
            KyngShareCode.Result.Damaged -> context.getString(R.string.import_kyng_damaged)
            KyngShareCode.Result.NotACode -> context.getString(R.string.import_kyng_no_code)
        }
    }
    val heliLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        importThemeFiles(uris) { uri, id, _ ->
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.readTextCapped(uri)
                }.getOrNull()
            }
            heliTheme(text, id)
        }
    }
    // Multiling O has no theme file either: a theme is the colours block of its
    // settings export, pasted or saved to a text file, or a link to the
    // community theme page with the block in it. The same two-way chooser.
    var multilingChooser by remember { mutableStateOf(false) }
    suspend fun multilingTheme(text: String?, id: String): ThemeFileOutcome {
        if (text.isNullOrBlank()) {
            return ThemeFileOutcome.failed(context.getString(R.string.import_heli_clipboard_empty_body))
        }
        val result = withContext(Dispatchers.Default) { MultilingTheme.read(text) }
        if (result !is MultilingThemeResult.Converted) {
            return ThemeFileOutcome.failed(context.getString(R.string.import_multiling_theme_unreadable_body))
        }
        val stored = result.theme.copy(id = id)
        repository.upsertCustomTheme(stored)
        // Saved, not switched to, like the other converted themes.
        return ThemeFileOutcome(
            1,
            buildString {
                append(
                    context.safeString(
                        R.string.import_heli_done,
                        stored.name,
                        result.coloursUsed,
                        result.coloursRead,
                    ),
                )
                if (result.dropped.isNotEmpty()) {
                    append("\n\n").append(context.getString(R.string.import_repairs_pending_title))
                    for (line in result.dropped) append("\n• ").append(multilingDroppedLine(context, line))
                }
            },
        )
    }
    suspend fun applyMultilingTheme(text: String?) {
        message = multilingTheme(text, "custom_${System.currentTimeMillis()}").message
    }
    val multilingLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        importThemeFiles(uris) { uri, id, _ ->
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.readTextCapped(uri)
                }.getOrNull()
            }
            multilingTheme(text, id)
        }
    }
    // Kinetica has no theme file: its look is a few settings, and they travel
    // in its backup, a text file. Only the theme is read out of it.
    suspend fun importKineticaTheme(uri: android.net.Uri, id: String): ThemeFileOutcome {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.readTextCapped(uri)?.let(KineticaTheme::read)
            }.getOrNull() ?: KineticaThemeResult.NotATheme
        }
        if (result !is KineticaThemeResult.Converted) {
            return ThemeFileOutcome.failed(context.getString(R.string.import_kinetica_unreadable_body))
        }
        // A theme that switched with the phone's dark mode is a family of
        // two looks, so the ids are minted for the variant too.
        val stored = result.theme.withFreshIds(id)
        repository.upsertCustomTheme(stored)
        // Saved, not switched to, like the other converted themes.
        return ThemeFileOutcome(
            1,
            buildString {
                append(context.safeString(R.string.import_kinetica_done, stored.familyName ?: stored.name))
                if (result.dropped.isNotEmpty()) {
                    append("\n\n").append(context.getString(R.string.import_repairs_pending_title))
                    for (line in result.dropped) append("\n• ").append(kineticaDroppedLine(context, line))
                }
            },
        )
    }
    val kineticaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importThemeFiles(uris) { uri, id, _ -> importKineticaTheme(uri, id) } }
    // A `.clinktheme`, exported from Clink (an iOS keyboard) or downloaded
    // from one of its theme repositories.
    suspend fun importClinkTheme(uri: android.net.Uri, id: String): ThemeFileOutcome {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.readTextCapped(uri)?.let(ClinkTheme::read)
            }.getOrNull() ?: ClinkThemeResult.NotATheme
        }
        if (result == ClinkThemeResult.ProtectedPackage) {
            return ThemeFileOutcome.failed(context.getString(R.string.import_clink_protected_body))
        }
        if (result !is ClinkThemeResult.Converted) {
            return ThemeFileOutcome.failed(context.getString(R.string.import_clink_unreadable_body))
        }
        // A theme that switched with light and dark mode is a family of
        // two looks, so the ids are minted for the variant too.
        val stored = result.theme.withFreshIds(id)
        repository.upsertCustomTheme(stored)
        // Saved, not switched to, like the other converted themes.
        return ThemeFileOutcome(
            1,
            buildString {
                append(context.safeString(R.string.import_clink_done, stored.familyName ?: stored.name))
                if (result.dropped.isNotEmpty()) {
                    append("\n\n").append(context.getString(R.string.import_repairs_pending_title))
                    for (line in result.dropped) append("\n• ").append(clinkDroppedLine(context, line))
                }
            },
        )
    }
    val clinkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importThemeFiles(uris) { uri, id, _ -> importClinkTheme(uri, id) } }
    // A theme read off a screenshot of a keyboard. Not part of the batch
    // imports: the pictures it takes are several views of one keyboard, read
    // together into one theme.
    var themeCopyOpen by remember { mutableStateOf(false) }
    if (themeCopyOpen) {
        ThemeCopyDialogs(
            repository = repository,
            settings = settings,
            onDismiss = { themeCopyOpen = false },
            onMessage = { message = it },
        )
    }
    // Gboard themes: a ZIP picked here, or the Rboard collection on its own
    // screen. What was read waits in gboardRead for the dialogs to take it.
    var gboardChooser by remember { mutableStateOf(false) }
    var gboardRead by remember { mutableStateOf<GboardResult.Converted?>(null) }
    suspend fun importGboardTheme(uri: android.net.Uri, id: String, alone: Boolean): ThemeFileOutcome {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val name = WMFileTypes.displayName(context, uri).substringBeforeLast('.')
                context.contentResolver.requireInputStream(uri).use { GboardTheme.read(it, name) }
            }.getOrElse { GboardResult.Unreadable }
        }
        if (result !is GboardResult.Converted) {
            return ThemeFileOutcome.failed(gboardFailureMessage(context, result))
        }
        // One file opens the preview, or a pack's list, and the dialogs save
        // and report it. A batch has no room for a dialog per file, so it
        // saves every theme in the file, the way the pack list's Add all does.
        if (alone) {
            gboardRead = result
        } else {
            result.themes.forEachIndexed { index, theme ->
                saveGboardTheme(context, repository, theme, baseId = if (index == 0) id else "${id}_p$index")
            }
        }
        return ThemeFileOutcome(result.themes.size, null)
    }
    val gboardLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> importThemeFiles(uris) { uri, id, alone -> importGboardTheme(uri, id, alone) } }
    // The custom theme the community publish dialog is open for.
    var publishing by remember { mutableStateOf<ThemeSpec?>(null) }
    publishing?.let { PublishThemeDialog(it, settings.value) { publishing = null } }
    fun saveExport(theme: ThemeSpec, shownId: String, setup: ThemeSetup?) {
        pendingExport = theme to theme.selfAndVariants().indexOfFirst { it.id == shownId }.coerceAtLeast(0)
        pendingSetup = setup
        exportLauncher.launchPicker(context, "${theme.name.ifBlank { "theme" }}.${ThemeCodec.FILE_EXTENSION}")
    }
    // The theme in use, with what the settings draw around it: asked about
    // before the file picker, since a theme file holds only the theme.
    var asking by remember { mutableStateOf<Triple<ThemeSpec, String, ThemeSetup>?>(null) }
    asking?.let { (theme, shownId, setup) ->
        ThemeSetupDialog(
            setup = setup,
            theme = theme,
            onPick = { whole ->
                asking = null
                saveExport(theme, shownId, setup.takeIf { whole })
            },
            onDismiss = { asking = null },
        )
    }
    fun exportFile(theme: ThemeSpec, shownId: String) {
        scope.launch {
            val now = settings.value
            val worn = if (now.autoTheme.enabled) now.effectiveThemeId(now.autoDarkSlotNow()) else now.keyboardThemeId
            val setup = if (theme.selfAndVariants().any { it.id == worn }) {
                withContext(Dispatchers.IO) { ThemeSetups.of(context, theme, now) }
            } else {
                null
            }
            if (setup == null) saveExport(theme, shownId, null) else asking = Triple(theme, shownId, setup)
        }
    }
    // The export button offers a link first, and the file behind it.
    var sharing by remember { mutableStateOf<ShareOffer?>(null) }
    sharing?.let { offer -> ShareLinkDialog(offer) { sharing = null } }
    fun export(theme: ThemeSpec, shownId: String) {
        val name = if (theme.variants.isEmpty()) themeName(context, theme) else themeFamilyName(context, theme)
        sharing = ShareOffer(
            kind = ShareLink.Kind.THEME,
            title = context.safeString(R.string.share_link_title, name),
            onFile = { exportFile(theme, shownId) },
        ) { ShareText.theme(repository, theme, shownId) }
    }
    fun duplicateAndEdit(base: ThemeSpec) {
        scope.launch {
            val id = "custom_${System.currentTimeMillis()}"
            val copyName = context.safeString(R.string.theme_duplicate_name, base.name)
            // The copy is of one look alone: carrying the variants over
            // as-is would smuggle built-in (or another device's) ids into
            // the custom store, where they must never exist.
            repository.upsertCustomTheme(
                base.copy(id = id, name = copyName, variants = emptyList(), familyName = null),
            )
            repository.setKeyboardThemeId(id)
            onEditTheme(id)
        }
    }
    fun duplicateFamilyAndEdit(entry: ThemeSpec) {
        scope.launch {
            val id = "custom_${System.currentTimeMillis()}"
            // withFreshIds remints the whole family, so the "no foreign ids
            // in the custom store" rule holds for every look. The looks keep
            // their names; the copy marker goes on the group label, which is
            // what the card shows.
            val groupName = context.safeString(
                R.string.theme_duplicate_name,
                themeFamilyName(context, entry),
            )
            repository.upsertCustomTheme(
                entry.withFreshIds(id).copy(familyName = groupName),
            )
            repository.setKeyboardThemeId(id)
            onEditTheme(id)
        }
    }

    // Light or dark, Auto (light and dark) and App colors have a page of their
    // own (#1451). Laid out here they stood between the title and the gallery,
    // and the gallery is what nearly every visit to this screen is for.
    val autoOn = settings.watch { it.autoTheme.enabled }
    // Every way of bringing a theme in, behind one row (#1452): they were ten
    // buttons over the gallery, five rows of them on a phone, for something
    // done now and then.
    var importSheetOpen by remember { mutableStateOf(false) }
    SettingsGroup {
        item {
            NavRow(
                R.string.theme_modes_title,
                stringResource(R.string.theme_modes_subtitle),
                value = stringResource(themeModeLabelRes(settings.watch { it.themeMode })),
                route = THEME_MODES_ROUTE,
            ) { onNavigate(THEME_MODES_ROUTE) }
        }
        item {
            // Both draw key edges of their own, so there is nothing to switch
            // off while either is on.
            val outlined = settings.watch { it.accessibility.highContrast || it.accessibility.keyOutlines }
            val contrast = settings.watch { it.accessibility.highContrast }
            ToggleSetting(
                R.string.theme_key_borders_title,
                stringResource(R.string.theme_key_borders_subtitle),
                checked = settings.watch { it.accessibility.keyBorders },
                enabled = !outlined,
                disabledReason = if (outlined) {
                    rememberDisabledReason(
                        stringResource(R.string.theme_key_borders_forced_reason),
                        if (contrast) R.string.accessibility_high_contrast_title else R.string.accessibility_key_outlines_title,
                    )
                } else {
                    null
                },
                default = SettingsDefaults.accessibility.keyBorders,
                info = stringResource(R.string.theme_key_borders_info),
            ) { scope.launch { repository.setKeyBorders(it) } }
        }
        item {
            NavRow(
                R.string.theme_import_row_title,
                stringResource(R.string.theme_import_row_subtitle),
            ) { importSheetOpen = true }
        }
    }

    // The gallery is a grid of theme cards, which are their own surfaces, so
    // it keeps a plain header rather than being wrapped in a settings card.
    val grouped = settings.watch { it.themeGalleryGrouped() }
    // The "?" used to describe whichever style was live, which said nothing
    // about the other two; each style now describes itself in the picker.
    SectionHeaderPublic(stringResource(R.string.theme_gallery_section_title))
    if (autoOn) {
        // Not a sentence telling the user where to go: the card carries the
        // switch that makes the gallery live again.
        StateBanner(
            text = stringResource(R.string.theme_gallery_auto_on_picks_body),
            action = stringResource(CommonR.string.common_disable),
        ) { scope.launch { repository.setAutoThemeEnabled(false) } }
    }
    HighContrastThemeBanner(repository, settings)
    ThemePinsBanner(repository, settings)
    ChoiceControl(
        options = ThemeGalleryStyle.entries.map { it to stringResource(themeGalleryStyleLabelRes(it)) },
        selected = settings.watch { it.appUi.themeGalleryStyle },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        label = stringResource(R.string.theme_gallery_style_label),
        detail = { style -> ChoiceDetail(stringResource(themeGalleryStyleDescRes(style))) },
    ) { style -> scope.launch { repository.setThemeGalleryStyle(style) } }
    val newThemeName = stringResource(R.string.theme_new_default_name)
    val newThemeDark = isSystemInDarkTheme()
    val customs = settings.watch { it.customThemes }.sortedBy { it.name.lowercase() }
    // The theme in use leads Your themes (#1452), so editing it does not start
    // with a hunt down an alphabetical list. Taken as the screen opens and not
    // after every tap: a card that jumped to the top the moment it was pressed
    // would pull the rest of the list out from under the finger.
    val inUseId = settings.watch {
        if (it.autoTheme.enabled) it.effectiveThemeId(it.autoDarkSlotNow()) else it.keyboardThemeId
    }
    val leadId = remember { inUseId }
    val customEntries = (if (grouped) customs else customs.flattenedThemes()).let { entries ->
        val lead = entries.indexOfFirst { entry ->
            if (grouped) entry.selfAndVariants().any { it.id == leadId } else entry.id == leadId
        }
        if (lead <= 0) entries else listOf(entries[lead]) + entries.filterIndexed { index, _ -> index != lead }
    }
    // Which look each family's card is showing, when the user tapped a dot.
    // Falls back to the selected member, then the parent, in the card logic.
    val shownVariant = remember { mutableStateMapOf<String, String>() }
    // Long-pressing a card in Your themes starts picking, the Notes list's
    // gesture: taps then tick cards instead of switching to them, and the
    // dock carries what can be done to all of them at once. Read through the
    // cards on screen, so a card deleted from under it, or a switch between
    // grouped and flat, drops out of the count.
    var pickedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val livePicked = customEntries.mapNotNullTo(LinkedHashSet()) { it.id.takeIf { id -> id in pickedIds } }
    val picking = livePicked.isNotEmpty()
    var confirmBulkDelete by remember { mutableStateOf(false) }
    BackHandler(enabled = picking) { pickedIds = emptySet() }
    // The looks behind the picked cards, in the order they show: a card is a
    // whole family in the grouped gallery and one look in the flat one.
    val pickedCards = customEntries.filter { it.id in livePicked }
    val pickedLooks = pickedCards.flatMap { card ->
        if (grouped) card.selfAndVariants().map { it.id } else listOf(card.id)
    }
    // Ungrouping only means something for a look that shares a family.
    val canUngroup = pickedLooks.any { id -> (customs.findThemeFamily(id)?.variants?.size ?: 0) > 0 }
    /**
     * Writes [change] in one go and offers to undo it. Every look keeps its
     * id, so the theme in use stays on whichever family it lands in.
     */
    fun regroup(change: ThemeRegroup?, doneMessage: String) {
        pickedIds = emptySet()
        change ?: return
        // A card that showed one look of a family now heads another, or none.
        shownVariant.clear()
        scope.launch { repository.replaceCustomThemes(change.before.map { it.id }, change.after) }
        snackbar?.undo(doneMessage, context.getString(CommonR.string.common_undo)) {
            scope.launch { repository.replaceCustomThemes(change.after.map { it.id }, change.before) }
        }
    }
    if (!picking) {
        RegisterAddFab(stringResource(R.string.theme_create_action)) {
            scope.launch {
                val id = "custom_${System.currentTimeMillis()}"
                // Was hard-coded dark on a phone set to light, and always the
                // first swatch. Follows whatever the keyboard is wearing now,
                // which is the only signal available at this point.
                repository.upsertCustomTheme(
                    themeFromSeed(id, newThemeName, SeedSwatches.first(), dark = newThemeDark)
                )
                repository.setKeyboardThemeId(id)
                onEditTheme(id)
            }
        }
    } else {
        RegisterDock {
            ThemePickBar(
                count = livePicked.size,
                allPicked = livePicked.size == customEntries.size,
                onClear = { pickedIds = emptySet() },
                onSelectAll = { pickedIds = customEntries.mapTo(HashSet()) { it.id } },
                onDelete = { confirmBulkDelete = true },
                onExport = {
                    // As a card exports: a family card the family, a flat card its one look.
                    pendingBulkExport = customEntries.filter { it.id in livePicked }.map { entry ->
                        if (grouped) entry else entry.copy(variants = emptyList(), familyName = null)
                    }
                    bulkExportLauncher.launch(PackBundle.fileName("themes"))
                },
                onGroup = if (pickedCards.size >= 2) {
                    {
                        // Named after the first card, as it reads in the
                        // gallery; the editor's family name row renames it.
                        val first = pickedCards.first()
                        val label = if (grouped) themeFamilyName(context, first) else themeName(context, first)
                        regroup(
                            customs.gatheringLooks(pickedLooks, label),
                            context.resources.safeQuantityString(
                                R.plurals.theme_grouped_snackbar, pickedCards.size, pickedCards.size, label,
                            ),
                        )
                    }
                } else {
                    null
                },
                onUngroup = if (canUngroup) {
                    {
                        val split = customs.separatingLooks(pickedLooks) { family, look ->
                            // "Dark" on its own card says nothing; "Nord (Dark)" does.
                            val label = themeFamilyName(context, family)
                            val name = themeName(context, look)
                            if (name.contains(label, ignoreCase = true)) name
                            else context.safeString(R.string.theme_ungrouped_look_name, label, name)
                        }
                        val count = split?.after?.size ?: 0
                        regroup(
                            split,
                            context.resources.safeQuantityString(R.plurals.theme_ungrouped_snackbar, count, count),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }

    /**
     * Deletes [entries], cards of Your themes, and offers to put them back.
     * A card is a family in the grouped gallery and one look in the flat one,
     * so a card that is a family's look drops that look alone.
     */
    fun deleteThemes(entries: List<ThemeSpec>, deletedMessage: String) {
        if (entries.isEmpty()) return
        // Kept for the undo bar: every family touched, as it stood, and the
        // selection, which the delete moves off it. The images stay on disk
        // for a day whatever happens (see themePhotoSweepPlan), so putting the
        // specs back brings their pictures back with them.
        val before = settings.value
        val families = entries
            .mapNotNull { before.customThemes.findThemeFamily(it.id) }
            .distinctBy { it.id }
        if (families.isNotEmpty()) {
            snackbar?.undo(deletedMessage, context.getString(CommonR.string.common_undo)) {
                scope.launch {
                    for (family in families) repository.upsertCustomTheme(family)
                    if (settings.value.keyboardThemeId != before.keyboardThemeId) {
                        repository.setKeyboardThemeId(before.keyboardThemeId)
                    }
                }
            }
        }
        scope.launch {
            // Looks before whole families: a family deleted first would leave
            // its looks' deletes nothing to find. Image files are always left
            // to the sweep: "Add look" and family copies share paths between
            // specs, and only the sweep knows what else still points at a file.
            val stored = settings.value.customThemes
            val withParent = entries.map { it to stored.findThemeFamily(it.id) }
            for ((entry, parent) in withParent) {
                if (parent != null && parent.id != entry.id) {
                    repository.deleteCustomThemeVariant(parent.id, entry.id)
                }
            }
            for ((entry, parent) in withParent) {
                if (parent == null || parent.id == entry.id) repository.deleteCustomTheme(entry.id)
            }
        }
    }
    if (confirmBulkDelete && picking) {
        val count = livePicked.size
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text(pluralStringResource(R.plurals.theme_bulk_delete_title, count, count)) },
            text = { Text(stringResource(R.string.theme_bulk_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmBulkDelete = false
                    val doomed = customEntries.filter { it.id in livePicked }
                    pickedIds = emptySet()
                    deleteThemes(
                        doomed,
                        context.resources.safeQuantityString(R.plurals.theme_bulk_deleted_snackbar, doomed.size, doomed.size),
                    )
                }) { Text(stringResource(CommonR.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkDelete = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
    if (importSheetOpen) {
        val kyngClipboard = LocalClipboardManager.current
        ThemeImportSheet(onDismiss = { importSheetOpen = false }) { source ->
            importSheetOpen = false
            when (source) {
                ThemeImportSource.FILE -> importLauncher.launch(ThemeCodec.IMPORT_MIME_TYPES + PackBundle.MIME_TYPE)
                ThemeImportSource.SCREENSHOT -> { themeCopyOpen = true }
                ThemeImportSource.FLORIS -> florisLauncher.launch(FlexTheme.IMPORT_MIME_TYPES)
                ThemeImportSource.HELI -> { heliChooser = true }
                ThemeImportSource.FUTO -> futoLauncher.launch(FutoTheme.IMPORT_MIME_TYPES)
                ThemeImportSource.MULTILING -> { multilingChooser = true }
                ThemeImportSource.KINETICA -> kineticaLauncher.launch(KineticaTheme.IMPORT_MIME_TYPES)
                ThemeImportSource.CLINK -> clinkLauncher.launch(ClinkTheme.IMPORT_MIME_TYPES)
                ThemeImportSource.KYNG -> {
                    val pasted = kyngClipboard.getText()?.text
                    scope.launch { applyKyngTheme(pasted) }
                }
                // The Play build has no Rboard browser (it would fetch a
                // collection of unlicensed third-party artwork from inside the
                // app), so there is nothing to choose between and the row
                // opens the file picker.
                // The offline build cannot fetch the collection either.
                ThemeImportSource.GBOARD -> if (BuildConfig.ENABLE_PLAY_STORE || OfflineBuild.isThisBuild) {
                    gboardLauncher.launch(GboardTheme.IMPORT_MIME_TYPES)
                } else {
                    gboardChooser = true
                }
            }
        }
    }
    if (gboardChooser) {
        AlertDialog(
            onDismissRequest = { gboardChooser = false },
            title = { Text(stringResource(R.string.import_gboard_title)) },
            text = { Text(stringResource(R.string.import_gboard_chooser_body)) },
            confirmButton = {
                TextButton(onClick = {
                    gboardChooser = false
                    onNavigate(RBOARD_THEMES_ROUTE)
                }) { Text(stringResource(R.string.import_gboard_browse_action)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    gboardChooser = false
                    gboardLauncher.launch(GboardTheme.IMPORT_MIME_TYPES)
                }) { Text(stringResource(R.string.import_gboard_file_action)) }
            },
        )
    }
    gboardRead?.let { read ->
        GboardImportDialogs(
            result = read,
            repository = repository,
            onDismiss = { gboardRead = null },
            onMessage = { message = it },
        )
    }
    if (heliChooser) {
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { heliChooser = false },
            title = { Text(stringResource(R.string.import_heli_title)) },
            text = { Text(stringResource(R.string.import_heli_body)) },
            confirmButton = {
                TextButton(onClick = {
                    heliChooser = false
                    val pasted = clipboard.getText()?.text
                    scope.launch { applyHeliTheme(pasted) }
                }) { Text(stringResource(R.string.import_heli_paste_action)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    heliChooser = false
                    heliLauncher.launch(HeliTheme.IMPORT_MIME_TYPES)
                }) { Text(stringResource(R.string.import_heli_file_action)) }
            },
        )
    }
    if (multilingChooser) {
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { multilingChooser = false },
            title = { Text(stringResource(R.string.import_multiling_theme_title)) },
            text = { Text(stringResource(R.string.import_multiling_theme_body)) },
            confirmButton = {
                TextButton(onClick = {
                    multilingChooser = false
                    val pasted = clipboard.getText()?.text
                    scope.launch { applyMultilingTheme(pasted) }
                }) { Text(stringResource(R.string.import_heli_paste_action)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    multilingChooser = false
                    multilingLauncher.launch(MultilingTheme.IMPORT_MIME_TYPES)
                }) { Text(stringResource(R.string.import_heli_file_action)) }
            },
        )
    }
    Spacer(Modifier.height(8.dp))

    // The cards are drawn in the screen's own body rather than in rows, so the
    // theme that is on is read once, here, for all of them.
    // With Auto light and dark on, the half that is due now: the keyboard
    // reads that, not the manual selection, so the ring goes on it too.
    val selectedThemeId = settings.watch {
        if (it.autoTheme.enabled) it.effectiveThemeId(it.autoDarkSlotNow()) else it.keyboardThemeId
    }
    // Which rows of cards are composed: the ones near the screen, see
    // [ThemeGalleryRow]. Saved, so coming back from the editor composes the
    // rows that were on screen at once, at the heights they had.
    val galleryWindow = rememberSaveable(saver = GalleryWindow.Saver) { GalleryWindow() }
    val customRowCount = (customEntries.size + 1) / 2
    val builtinEntries = if (grouped) BuiltInThemes else BuiltInThemes.flattenedThemes()
    val galleryRowCount = customRowCount + (builtinEntries.size + 1) / 2
    val gallerySettled = rememberScreenSettled()
    LaunchedEffect(gallerySettled, galleryRowCount) {
        if (!gallerySettled) return@LaunchedEffect
        // One row a frame from the moment the entrance lands, so the rows
        // near the screen fill in over a few frames rather than in one long one.
        while (galleryWindow.admitted < galleryRowCount) {
            withFrameNanos { }
            galleryWindow.admitted++
        }
    }
    // Default (system) card first, then customs, then built-ins — two per row.
    val bareKeys = settings.watch { it.accessibility.bareKeys }
    DefaultThemeCard(
        selected = selectedThemeId == DEFAULT_THEME_ID,
        bareKeys = bareKeys,
        onSelect = { scope.launch { repository.useTheme(settings.value, DEFAULT_THEME_ID) } },
    )
    // The theme being tried on, from the eye on its card: (family, shown look).
    var trying by remember { mutableStateOf<Pair<ThemeSpec, String>?>(null) }
    // A pencil tap on a family card asks what to copy: (family, shown look).
    var copyScopeFor by remember { mutableStateOf<Pair<ThemeSpec, ThemeSpec>?>(null) }
    if (customEntries.isNotEmpty()) {
        SectionHeaderPublic(stringResource(R.string.theme_custom_section_title))
    }
    customEntries.chunked(2).forEachIndexed { rowIndex, rowThemes ->
        ThemeGalleryRow(galleryWindow, "c", rowIndex, rowThemes, grouped) {
            Row(modifier = Modifier.padding(horizontal = 12.dp)) {
                for (entry in rowThemes) {
                    Box(modifier = Modifier.weight(1f)) {
                        // Keyed on the theme, not on the slot: adding or deleting
                        // a theme shifts every card after it along a place, and a
                        // card must not play the selection ring and tick at a slot
                        // that merely changed hands. See [ThemeCard].
                        key(entry.id) {
                            val members = if (grouped) entry.selfAndVariants() else listOf(entry)
                            val isFamily = members.size > 1
                            val shownId = if (isFamily) {
                                shownVariant[entry.id]
                                    ?: members.find { it.id == selectedThemeId }?.id
                                    ?: entry.id
                            } else {
                                entry.id
                            }
                            val shown = members.find { it.id == shownId } ?: entry
                            // Downloaded themes are custom themes, so this is where an
                            // addon's Use button lands — on the card, not on the header.
                            // A family card answers for every id it holds.
                            HighlightableItem(members.map { it.id }) {
                                ThemeCard(
                                    theme = shown,
                                    bareKeys = bareKeys,
                                    selected = members.any { it.id == selectedThemeId },
                                    onSelect = { scope.launch { repository.useTheme(settings.value, shown.id) } },
                                    onPreview = { trying = (if (grouped) entry else shown.copy(variants = emptyList())) to shown.id },
                                    onEdit = { onEditTheme(shown.id) },
                                    editRoute = themeEditRoute(shown.id),
                                    onExport = {
                                        // A family card exports the family; a flat card
                                        // exports the one look it shows.
                                        export(
                                            if (grouped) entry
                                            else entry.copy(variants = emptyList(), familyName = null),
                                            shownId,
                                        )
                                    },
                                    // Shared the way it exports: the family, or the one look.
                                    onPublish = {
                                        publishing = if (grouped) entry
                                        else entry.copy(variants = emptyList(), familyName = null)
                                    },
                                    onDelete = {
                                        val deletedName = if (isFamily && grouped) themeFamilyName(context, entry) else themeName(context, shown)
                                        deleteThemes(
                                            listOf(entry),
                                            context.safeString(R.string.theme_deleted_snackbar, deletedName),
                                        )
                                    },
                                    picking = picking,
                                    picked = entry.id in livePicked,
                                    onLongClick = {
                                        pickedIds = if (entry.id in livePicked) livePicked - entry.id else livePicked + entry.id
                                    },
                                    title = if (isFamily) themeFamilyName(entry) else null,
                                    subtitle = if (isFamily) themeName(shown) else null,
                                    swatches = if (isFamily) {
                                        {
                                            VariantSwatchRow(entry, shownId) { variant ->
                                                shownVariant[entry.id] = variant.id
                                                scope.launch { repository.useTheme(settings.value, variant.id) }
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
                if (rowThemes.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    SectionHeaderPublic(
        stringResource(R.string.theme_builtin_section_title),
        info = stringResource(R.string.theme_panel_pin_body),
    )
    val panelBuiltIns = settings.watch { it.toolbarBehavior.themesPanelBuiltIns ?: DefaultThemesPanelBuiltIns }
    builtinEntries.chunked(2).forEachIndexed { rowIndex, rowThemes ->
        ThemeGalleryRow(galleryWindow, "b", customRowCount + rowIndex, rowThemes, grouped) {
            Row(modifier = Modifier.padding(horizontal = 12.dp)) {
                for (entry in rowThemes) {
                    Box(modifier = Modifier.weight(1f)) {
                        // Keyed on the theme, not on the slot: switching between
                        // grouped and flat reshuffles which card sits where, and
                        // a card must not play the selection ring and tick at a
                        // slot that merely changed hands. See [ThemeCard].
                        key(entry.id) {
                            val members = if (grouped) entry.selfAndVariants() else listOf(entry)
                            val isFamily = members.size > 1
                            val shownId = if (isFamily) {
                                shownVariant[entry.id]
                                    ?: members.find { it.id == selectedThemeId }?.id
                                    ?: entry.id
                            } else {
                                entry.id
                            }
                            val shown = members.find { it.id == shownId } ?: entry
                            val pinned = shown.id in panelBuiltIns
                            ThemeCard(
                                theme = shown,
                                bareKeys = bareKeys,
                                selected = members.any { it.id == selectedThemeId },
                                onSelect = { scope.launch { repository.useTheme(settings.value, shown.id) } },
                                onPreview = { trying = (if (grouped) entry else shown.copy(variants = emptyList())) to shown.id },
                                // A family card asks whether the copy is of the shown
                                // look or of the whole set; a lone card just copies.
                                onEdit = {
                                    if (isFamily) copyScopeFor = entry to shown else duplicateAndEdit(shown)
                                },
                                onExport = {
                                    export(
                                        if (grouped) entry
                                        else entry.copy(variants = emptyList(), familyName = null),
                                        shownId,
                                    )
                                },
                                onDelete = null,
                                title = if (isFamily) themeFamilyName(entry) else null,
                                subtitle = if (isFamily) themeName(shown) else null,
                                // The pin is per look, not per family: the keyboard
                                // panel lists looks, so the toggle names what shows.
                                panelShown = pinned,
                                onTogglePanel = {
                                    scope.launch { repository.setThemesPanelBuiltIn(shown.id, !pinned) }
                                },
                                swatches = if (isFamily) {
                                    {
                                        VariantSwatchRow(entry, shownId) { variant ->
                                            shownVariant[entry.id] = variant.id
                                            scope.launch { repository.useTheme(settings.value, variant.id) }
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
                if (rowThemes.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    // After the built-ins, where someone who has looked through everything the
    // app ships with is standing: the themes other people made, to try on and
    // install from here (#1859), then the door to the rest of the store.
    ThemeShelf(settings, onNavigate)
    // One row for getting more (#43), as Layout & size has (#1318): the
    // community repository is one of the stores the add-on screen lists, so
    // a second row for it only split the same catalogue in two.
    if (!OfflineBuild.isThisBuild) SettingsGroup {
        item {
            AddonStoreRow(AddonType.Theme, onNavigate, subtitle = stringResource(R.string.theme_get_more_subtitle))
        }
    }
    Spacer(Modifier.height(24.dp))

    trying?.let { (family, shownId) ->
        GalleryThemeTry(scope, repository, settings, family, shownId) { trying = null }
    }

    bundleRead?.let { count ->
        AlertDialog(
            onDismissRequest = {},
            properties = androidx.compose.ui.window.DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
            text = {
                Column {
                    Text(pluralStringResource(R.plurals.theme_import_bundle_progress, count, count))
                    androidx.compose.material3.LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                }
            },
            confirmButton = {},
        )
    }
    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { message = null }) {
                    Text(stringResource(CommonR.string.common_ok))
                }
            },
        )
    }
    copyScopeFor?.let { (entry, shown) ->
        AlertDialog(
            onDismissRequest = { copyScopeFor = null },
            title = { Text(stringResource(R.string.theme_copy_scope_title)) },
            text = { Text(stringResource(R.string.theme_copy_scope_body, themeName(shown))) },
            confirmButton = {
                TextButton(onClick = {
                    copyScopeFor = null
                    duplicateFamilyAndEdit(entry)
                }) {
                    Text(stringResource(R.string.theme_copy_scope_all))
                }
            },
            dismissButton = {
                // Two actions in the dismiss slot on purpose — same shape as
                // the addon requires dialog (AlertDialogFlowRow takes both).
                TextButton(onClick = {
                    copyScopeFor = null
                    duplicateAndEdit(shown)
                }) {
                    Text(stringResource(R.string.theme_copy_scope_one))
                }
                TextButton(onClick = { copyScopeFor = null }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}

/** One way into Your themes, as the Import a theme sheet lists them (#1452). */
private enum class ThemeImportSource(@StringRes val title: Int, @StringRes val subtitle: Int) {
    FILE(R.string.theme_import_file_title, R.string.theme_import_file_subtitle),
    SCREENSHOT(R.string.theme_copy_action, R.string.theme_import_screenshot_subtitle),
    FLORIS(R.string.theme_import_floris_action, R.string.theme_import_floris_subtitle),
    HELI(R.string.theme_import_heli_action, R.string.theme_import_heli_subtitle),
    FUTO(R.string.theme_import_futo_action, R.string.theme_import_futo_subtitle),
    MULTILING(R.string.theme_import_multiling_action, R.string.theme_import_multiling_subtitle),
    KINETICA(R.string.theme_import_kinetica_action, R.string.theme_import_kinetica_subtitle),
    CLINK(R.string.theme_import_clink_action, R.string.theme_import_clink_subtitle),
    KYNG(R.string.theme_import_kyng_action, R.string.theme_import_kyng_subtitle),
    GBOARD(R.string.theme_import_gboard_action, R.string.theme_import_gboard_subtitle),
}

/**
 * Import a theme, as a sheet of sources: a theme file, a screenshot, then the
 * other keyboards one by one. Not a [ChoiceSheet], whose radio buttons read as
 * a setting with a current answer; nothing here is selected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeImportSheet(onDismiss: () -> Unit, onPick: (ThemeImportSource) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        // The sheet keeps its content clear of the navigation bar itself, so
        // no padding for it here (see ChoiceSheet).
        ScrollRail(state = rememberScrollRailState(), fadeColor = BottomSheetDefaults.ContainerColor) {
            Text(
                stringResource(R.string.theme_import_row_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(8.dp))
            for (source in ThemeImportSource.entries) {
                if (source == ThemeImportSource.FLORIS) {
                    Text(
                        stringResource(R.string.theme_import_other_keyboards_heading),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                WmRow(
                    title = stringResource(source.title),
                    subtitle = stringResource(
                        // The Play build opens a Gboard file straight away: it
                        // has no Rboard collection to offer beside it.
                        if (source == ThemeImportSource.GBOARD && BuildConfig.ENABLE_PLAY_STORE) {
                            R.string.theme_import_gboard_file_subtitle
                        } else {
                            source.subtitle
                        },
                    ),
                    icon = when (source) {
                        ThemeImportSource.FILE -> Icons.Outlined.FileDownload
                        ThemeImportSource.SCREENSHOT -> Icons.Outlined.Screenshot
                        ThemeImportSource.KYNG -> Icons.Outlined.ContentPaste
                        else -> Icons.Outlined.SwapHoriz
                    },
                    onClick = { onPick(source) },
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** Keyboard themes › Theme modes (#1451). */
internal const val THEME_MODES_ROUTE = "themes/modes"

/**
 * Keyboard themes › Theme modes: light or dark, Auto (light and dark) and App
 * colors. They sat over the theme gallery until #1451, so every visit to pick
 * or edit a theme began with a scroll past rows that are set once.
 */
@Composable
internal fun ThemeModesSettings(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    SettingsGroup(stringResource(R.string.theme_mode_section_title)) {
        item {
            ChoiceControl(
                options = ThemeMode.entries.map { it to stringResource(themeModeLabelRes(it)) },
                selected = settings.watch { it.themeMode },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                label = stringResource(R.string.theme_mode_choice_label),
                detail = { mode -> ChoiceDetail(stringResource(themeModeDescRes(mode))) },
            ) { mode -> scope.launch { repository.setThemeMode(mode) } }
        }
        item {
            ToggleSetting(
                R.string.theme_material_you_title,
                stringResource(R.string.theme_material_you_subtitle),
                checked = settings.watch { it.dynamicColor },
                default = SettingsDefaults.dynamicColor,
                info = stringResource(R.string.theme_material_you_info),
            ) { scope.launch { repository.setDynamicColor(it) } }
        }
    }

    // null = closed; true = choosing the light theme; false = the dark theme.
    var pickerForLight by remember { mutableStateOf<Boolean?>(null) }
    // null = closed; true = editing when day starts, false = when night does.
    var timePickerForDay by remember { mutableStateOf<Boolean?>(null) }
    // What decides which rows the auto group holds, and what its "?" says;
    // each row reads its own value.
    val autoOn = settings.watch { it.autoTheme.enabled }
    val autoTrigger = settings.watch { it.autoTheme.trigger }
    val shuffles = settings.watch { it.autoTheme.usesRandomSlot }
    // The chosen trigger's explanation rides in the section's "?" with the
    // rest; the one state that needs doing something about — sun times with
    // no place to compute them for — is a banner instead.
    val hasSunLocation = settings.watch { it.weather.latitude != null && it.weather.longitude != null }
    val sunPlace = settings.watch { it.weather.placeName }.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.theme_auto_trigger_sun_place_fallback)
    val triggerNote = when (autoTrigger) {
        AutoThemeTrigger.SYSTEM -> stringResource(R.string.theme_auto_trigger_system_body)
        AutoThemeTrigger.SUN ->
            if (hasSunLocation) stringResource(R.string.theme_auto_trigger_sun_body, sunPlace) else null
        else -> null
    }
    SettingsGroup(
        stringResource(R.string.theme_auto_section_title),
        info = listOfNotNull(stringResource(R.string.theme_auto_section_body), triggerNote)
            .joinToString("\n\n"),
        level = SettingLevel.STANDARD,
    ) {
        item {
            ToggleSetting(
                R.string.theme_auto_title,
                stringResource(R.string.theme_auto_subtitle),
                checked = autoOn,
                default = SettingsDefaults.autoTheme.enabled,
                info = stringResource(R.string.theme_auto_info),
            ) { scope.launch { repository.setAutoThemeEnabled(it) } }
        }
        if (autoOn) {
            item {
                NavRow(
                    R.string.theme_auto_light_title,
                    value = autoSlotSummary(settings, darkSlot = false),
                ) { pickerForLight = true }
            }
            item {
                NavRow(
                    R.string.theme_auto_dark_title,
                    value = autoSlotSummary(settings, darkSlot = true),
                ) { pickerForLight = false }
            }
            item(visible = shuffles, level = SettingLevel.ADVANCED) {
                ChoiceSetting(
                    title = R.string.theme_shuffle_interval_title,
                    subtitle = stringResource(R.string.theme_shuffle_interval_subtitle),
                    options = RotationInterval.entries
                        .map { it to stringResource(it.labelRes) },
                    selected = settings.watch { it.autoTheme.shuffleInterval },
                    default = SettingsDefaults.autoTheme.shuffleInterval,
                    info = stringResource(R.string.theme_shuffle_interval_info),
                ) { value -> scope.launch { repository.setAutoThemeShuffleInterval(value) } }
            }
            item(visible = shuffles) {
                ActionRow(
                    title = R.string.theme_shuffle_now_title,
                    subtitle = stringResource(R.string.theme_shuffle_now_subtitle),
                    action = stringResource(R.string.theme_shuffle_now_action),
                ) { scope.launch { repository.shuffleAutoThemeNow() } }
            }
            item {
                ChoiceControl(
                    options = AutoThemeTrigger.entries.map { it to stringResource(it.labelRes) },
                    selected = autoTrigger,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    label = stringResource(R.string.theme_auto_trigger_label),
                    detail = { trigger ->
                        ChoiceDetail(stringResource(autoTriggerDescRes(trigger)))
                    },
                ) { trigger -> scope.launch { repository.setAutoThemeTrigger(trigger) } }
            }
            when (autoTrigger) {
                AutoThemeTrigger.SYSTEM -> Unit
                AutoThemeTrigger.SCHEDULE -> {
                    item {
                        NavRow(
                            R.string.theme_auto_light_from_title,
                            value = formatMinutesOfDay(settings.watch { it.autoTheme.dayStartMinutes }),
                        ) { timePickerForDay = true }
                    }
                    item {
                        NavRow(
                            R.string.theme_auto_dark_from_title,
                            value = formatMinutesOfDay(settings.watch { it.autoTheme.nightStartMinutes }),
                        ) { timePickerForDay = false }
                    }
                }
                AutoThemeTrigger.SUN -> if (!hasSunLocation) {
                    item { StateBanner(stringResource(R.string.theme_auto_trigger_sun_no_location_body)) }
                }
            }
        }
    }
    timePickerForDay?.let { forDay ->
        TimeOfDayPickerDialog(
            title = stringResource(
                if (forDay) R.string.theme_auto_light_from_title
                else R.string.theme_auto_dark_from_title,
            ),
            minutes = settings.watch {
                if (forDay) it.autoTheme.dayStartMinutes else it.autoTheme.nightStartMinutes
            },
            onPick = { picked ->
                scope.launch {
                    if (forDay) repository.setAutoThemeDayStart(picked)
                    else repository.setAutoThemeNightStart(picked)
                }
                timePickerForDay = null
            },
            onDismiss = { timePickerForDay = null },
        )
    }
    pickerForLight?.let { forLight ->
        val darkSlot = !forLight
        ThemePickerDialog(
            title = stringResource(
                if (forLight) R.string.theme_auto_light_title else R.string.theme_auto_dark_title,
            ),
            settings = settings,
            selectedId = settings.watch { it.autoTheme.slotFixedId(darkSlot) },
            randomOn = settings.watch { it.autoTheme.slotRandom(darkSlot) },
            poolIds = settings.watch { it.autoTheme.slotPool(darkSlot) },
            onModeChange = { on ->
                scope.launch { repository.setAutoThemeSlotRandom(darkSlot, on) }
            },
            onPick = { id ->
                scope.launch {
                    if (forLight) repository.setAutoThemeLightId(id)
                    else repository.setAutoThemeDarkId(id)
                }
                // Selecting one theme closes the dialog; assembling a set does
                // not, because that takes more than one press.
                pickerForLight = null
            },
            onToggle = { id, inPool ->
                scope.launch { repository.setAutoThemePoolMember(darkSlot, id, inPool) }
            },
            onDismiss = { pickerForLight = null },
        )
    }

    AppColorsGroup(repository, settings)
    Spacer(Modifier.height(24.dp))
}

// ---- gallery windowing ----

/**
 * Which rows of the theme gallery are composed, and how tall each one was.
 *
 * The settings screens scroll a `Column`, not a lazy list (see [WmScreen]), so
 * the gallery used to compose every card it had — each a whole miniature
 * keyboard — before it could draw one, and kept all of them, with their
 * decoded photos, for as long as the screen was open. With forty built-ins and
 * a few dozen imported themes that was the slow open and the stutter on
 * scroll. Rows now compose only near the screen, the way a lazy list's items
 * do, and stand in for themselves with their measured height everywhere else.
 */
@Stable
private class GalleryWindow(
    /** Each row's height with its cards in, by row key, in pixels. */
    val heights: HashMap<String, Int> = HashMap(),
    /** The rows that were near the screen when it was last left. */
    val restored: Set<String> = emptySet(),
) {
    /** The rows near the screen now, which is what [Saver] keeps. */
    val nearNow = HashSet<String>()

    /** How many rows the reveal after the entrance has let in; see [ThemeGalleryRow]. */
    var admitted by mutableIntStateOf(0)

    companion object {
        val Saver: Saver<GalleryWindow, Any> = listSaver(
            save = { window ->
                val keys = ArrayList<String>(window.heights.size)
                val heights = IntArray(window.heights.size)
                window.heights.entries.forEachIndexed { index, (key, height) ->
                    keys += key
                    heights[index] = height
                }
                listOf(keys, heights, ArrayList(window.nearNow))
            },
            restore = { saved ->
                @Suppress("UNCHECKED_CAST")
                val keys = saved[0] as List<String>
                val heights = saved[1] as IntArray
                @Suppress("UNCHECKED_CAST")
                val near = saved[2] as List<String>
                GalleryWindow(HashMap(keys.zip(heights.toList()).toMap()), near.toSet())
            },
        )
    }
}

/**
 * One row of gallery cards, composed only while it is within a screen of the
 * window, and otherwise a placeholder of the height it last had.
 *
 * Three things compose a row whatever its place:
 *
 * - it was on screen when the gallery was left for the editor, so the card the
 *   user comes back to is there for the preview to fly back into, and the
 *   scroll offset restored over the rows above it lands on the same card;
 * - a search or an addon's Use button names one of its themes, so the
 *   highlight has a card to scroll to and pulse;
 * - it is near the screen and the entrance has landed. Rows are let in one a
 *   frame after that, so they never pile into the opening animation.
 *
 * A row comes in within one screen of the window and goes only past two, so a
 * row at the edge does not flap in and out as the list moves by a pixel.
 */
@Composable
private fun ThemeGalleryRow(
    window: GalleryWindow,
    section: String,
    index: Int,
    rowThemes: List<ThemeSpec>,
    grouped: Boolean,
    content: @Composable () -> Unit,
) {
    val members = rowThemes.map { if (grouped) it.selfAndVariants() else listOf(it) }
    val rowKey = section + rowThemes.joinToString("|") { it.id }
    key(rowKey) {
        val restored = rowKey in window.restored
        var near by remember { mutableStateOf(restored) }
        val reach = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
        val targets = SettingsHighlight.targetItems
        val named = targets.isNotEmpty() && members.any { looks -> looks.any { it.id in targets } }
        // Through derivedStateOf, so each frame of the reveal recomposes the
        // one row it lets in rather than every row on the screen.
        val admitted by remember(index) { derivedStateOf { index < window.admitted } }
        val shown = named || (near && (restored || admitted))
        val slab = MaterialTheme.colorScheme.surfaceContainer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    val top = coords.positionInRoot().y
                    val margin = if (near) reach * 2 else reach
                    val now = top + coords.size.height > -margin && top < reach + margin
                    if (now != near) near = now
                    if (now) window.nearNow += rowKey else window.nearNow -= rowKey
                }
                .then(
                    if (shown) {
                        Modifier.onSizeChanged { window.heights[rowKey] = it.height }
                    } else {
                        Modifier.galleryPlaceholder(window.heights[rowKey], members.map { it.size }, slab)
                    },
                ),
        ) {
            if (shown) content()
        }
    }
}

/**
 * A row of cards that is not composed: the height it had, or a close guess at
 * it, with the shape of its previews drawn in so a row arriving reads as one
 * filling in. [looks] is how many looks each card holds, which decides whether
 * it has a dot row and a second name line.
 */
private fun Modifier.galleryPlaceholder(known: Int?, looks: List<Int>, slab: Color): Modifier =
    layout { measurable, constraints ->
        val width = constraints.maxWidth
        val height = known ?: looks.maxOf { galleryCardHeight(width, it) }
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { placeable.place(0, 0) }
    }.drawBehind {
        val card = (size.width - GalleryRowPadding.toPx() * 2) / 2f
        val inset = GalleryCardInset.toPx()
        val preview = card - inset * 2
        looks.indices.forEach { column ->
            drawRoundRect(
                color = slab,
                topLeft = Offset(GalleryRowPadding.toPx() + card * column + inset, inset),
                size = Size(preview, preview / GalleryPreviewAspect),
                cornerRadius = CornerRadius(10.dp.toPx()),
            )
        }
    }

/**
 * About how tall a card holding [looks] looks is in a row [width] pixels wide,
 * from the card's own measurements; only for a row never yet composed.
 */
private fun Density.galleryCardHeight(width: Int, looks: Int): Int {
    val card = (width - GalleryRowPadding.toPx() * 2) / 2f
    val inner = card - GalleryCardInset.toPx() * 2
    var height = GalleryCardInset.toPx() * 2 + inner / GalleryPreviewAspect +
        4.dp.toPx() + 20.sp.toPx() + 34.dp.toPx()
    if (looks > 1) {
        val perLine = ((inner + 2.dp.toPx()) / 30.dp.toPx()).toInt().coerceAtLeast(1)
        val lines = (looks + perLine - 1) / perLine
        height += 16.sp.toPx() + 6.dp.toPx() + lines * 24.dp.toPx() + (lines - 1) * 6.dp.toPx()
    }
    return height.roundToInt()
}

/** A gallery row's side padding, and a card's padding plus its inner padding, as [ThemeCard] lays them. */
private val GalleryRowPadding = 12.dp
private val GalleryCardInset = 10.dp

/** Width to height of a theme preview; mirrors ThemePreview's portrait shape. */
private const val GalleryPreviewAspect = 1.7f

/** The label of one [ThemeGalleryStyle] choice. */
/**
 * The keyboard taking the colors of the app it types in (issue #592).
 *
 * Only the switch until it is on: the rest are refinements of a feature the
 * user has not asked for yet. The per-app choices themselves are made on the
 * keyboard, in the app they are about; here they can only be counted and
 * cleared.
 */
@Composable
private fun AppColorsGroup(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    val on = settings.watch { it.appColors.enabled }
    val picks = settings.watch { it.appColors.pickByPackage.size }
    SettingsGroup(
        stringResource(R.string.theme_app_colors_section_title),
        info = stringResource(R.string.theme_app_colors_section_body),
    ) {
        item {
            ToggleSetting(
                R.string.theme_app_colors_title,
                stringResource(R.string.theme_app_colors_subtitle),
                checked = on,
                default = SettingsDefaults.appColors.enabled,
                info = stringResource(R.string.theme_app_colors_info),
            ) { scope.launch { repository.setAppColorsEnabled(it) } }
        }
        item(visible = on, level = SettingLevel.STANDARD) {
            ChoiceSetting(
                title = R.string.theme_app_colors_scope_title,
                options = AppColorScope.entries.map { it to stringResource(appColorScopeLabelRes(it)) },
                selected = settings.watch { it.appColors.scope },
                default = SettingsDefaults.appColors.scope,
                detail = { ChoiceDetail(stringResource(appColorScopeDescRes(it))) },
                info = stringResource(R.string.theme_app_colors_scope_info),
            ) { value -> scope.launch { repository.setAppColorsScope(value) } }
        }
        item(visible = on, level = SettingLevel.ADVANCED) {
            ChoiceSetting(
                title = R.string.theme_app_colors_source_title,
                options = AppColorSource.entries.map { it to stringResource(appColorSourceLabelRes(it)) },
                selected = settings.watch { it.appColors.source },
                default = SettingsDefaults.appColors.source,
                detail = { ChoiceDetail(stringResource(appColorSourceDescRes(it))) },
                info = stringResource(R.string.theme_app_colors_source_info),
            ) { value -> scope.launch { repository.setAppColorsSource(value) } }
        }
        item(visible = on, level = SettingLevel.STANDARD) {
            ChoiceSetting(
                title = R.string.theme_app_colors_style_title,
                subtitle = stringResource(R.string.theme_app_colors_style_subtitle),
                options = PaletteStyle.entries.map { it to stringResource(it.labelRes) },
                selected = settings.watch { it.appColors.style },
                default = SettingsDefaults.appColors.style,
                detail = { style ->
                    ChoiceDetail(
                        description = stringResource(paletteStyleDescRes(style)),
                        leading = { PaletteStyleSwatch(style) },
                    )
                },
                info = stringResource(R.string.theme_app_colors_style_info),
            ) { value -> scope.launch { repository.setAppColorsStyle(value) } }
        }
        item(visible = on && picks > 0, waitsOnSetting = false) {
            ActionRow(
                title = R.string.theme_app_colors_reset_title,
                subtitle = pluralStringResource(R.plurals.theme_app_colors_reset_subtitle, picks, picks),
                action = stringResource(R.string.theme_app_colors_reset_action),
            ) { scope.launch { repository.clearAppColorPicks() } }
        }
    }
}

/**
 * One style, drawn as the three colours it grows out of a sample app colour.
 * The sample is a plain blue because the screen has no app in hand; on the
 * keyboard the same swatches are drawn in the real app's colour.
 */
@Composable
private fun PaletteStyleSwatch(style: PaletteStyle) {
    val colors = remember(style) { paletteStyleSwatch(PALETTE_SAMPLE_SEED, style) }
    Canvas(Modifier.size(width = 24.dp, height = 12.dp)) {
        val radius = size.height / 2f
        colors.forEachIndexed { index, argb ->
            drawCircle(
                color = Color(argb.toInt()),
                radius = radius,
                center = Offset(radius + index * radius * 1.2f, radius),
            )
        }
    }
}

private const val PALETTE_SAMPLE_SEED = 0xFF1E88E5L

private fun appColorScopeLabelRes(scope: AppColorScope): Int = when (scope) {
    AppColorScope.FOLLOWING -> R.string.theme_app_colors_scope_following_label
    AppColorScope.ALL -> R.string.theme_app_colors_scope_all_label
}

private fun appColorScopeDescRes(scope: AppColorScope): Int = when (scope) {
    AppColorScope.FOLLOWING -> R.string.theme_app_colors_scope_following_desc
    AppColorScope.ALL -> R.string.theme_app_colors_scope_all_desc
}

private fun appColorSourceLabelRes(source: AppColorSource): Int = when (source) {
    AppColorSource.AUTO -> R.string.theme_app_colors_source_auto_label
    AppColorSource.ICON -> R.string.theme_app_colors_source_icon_label
    AppColorSource.APP_THEME -> R.string.theme_app_colors_source_app_label
}

private fun appColorSourceDescRes(source: AppColorSource): Int = when (source) {
    AppColorSource.AUTO -> R.string.theme_app_colors_source_auto_desc
    AppColorSource.ICON -> R.string.theme_app_colors_source_icon_desc
    AppColorSource.APP_THEME -> R.string.theme_app_colors_source_app_desc
}

private fun paletteStyleDescRes(style: PaletteStyle): Int = when (style) {
    PaletteStyle.TONAL_SPOT -> R.string.theme_app_colors_style_tonal_spot_desc
    PaletteStyle.VIBRANT -> R.string.theme_app_colors_style_vibrant_desc
    PaletteStyle.EXPRESSIVE -> R.string.theme_app_colors_style_expressive_desc
    PaletteStyle.FIDELITY -> R.string.theme_app_colors_style_fidelity_desc
    PaletteStyle.NEUTRAL -> R.string.theme_app_colors_style_neutral_desc
    PaletteStyle.MONOCHROME -> R.string.theme_app_colors_style_monochrome_desc
    PaletteStyle.RAINBOW -> R.string.theme_app_colors_style_rainbow_desc
    PaletteStyle.FRUIT_SALAD -> R.string.theme_app_colors_style_fruit_salad_desc
}

private fun themeGalleryStyleLabelRes(style: ThemeGalleryStyle): Int = when (style) {
    ThemeGalleryStyle.AUTO -> R.string.theme_gallery_style_auto_label
    ThemeGalleryStyle.GROUPED -> R.string.theme_gallery_style_grouped_label
    ThemeGalleryStyle.FLAT -> R.string.theme_gallery_style_flat_label
}

/** What each gallery style shows, one line, for the picker sheet. */
@StringRes
private fun themeGalleryStyleDescRes(style: ThemeGalleryStyle): Int = when (style) {
    ThemeGalleryStyle.AUTO -> R.string.theme_gallery_style_auto_desc
    ThemeGalleryStyle.GROUPED -> R.string.theme_gallery_style_grouped_desc
    ThemeGalleryStyle.FLAT -> R.string.theme_gallery_style_flat_desc
}

/**
 * One dot per look of a family. Each dot is the look's board — its gradient
 * when it has one, its board colour otherwise, so Pitch black reads black and
 * the light looks read light — with the accent as a small core so same-board
 * colorways still tell apart. Tapping a dot both turns the card's preview to
 * that look and applies it — the card is the whole picker, with no second
 * level to open.
 */
@Composable
internal fun VariantSwatchRow(
    family: ThemeSpec,
    shownId: String,
    onPick: (ThemeSpec) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    ) {
        family.selfAndVariants().forEach { variant ->
            val shown = variant.id == shownId
            val label = themeName(variant)
            // Opaque even when the theme's own board is see-through over a
            // photo — a transparent dot would read as a hole in the card.
            val fill = variant.boardGradient?.brush()
                ?: SolidColor(Color(variant.boardBackground or 0xFF000000L))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (shown) 2.dp else 1.dp,
                        color = if (shown) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = CircleShape,
                    )
                    .semantics { contentDescription = label }
                    .clickable { onPick(variant) }
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(fill),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(variant.accent)),
                )
            }
        }
    }
}

@Composable
private fun DefaultThemeCard(selected: Boolean, bareKeys: Boolean, onSelect: () -> Unit) {
    // Preview approximated from the app's own Material scheme.
    val scheme = MaterialTheme.colorScheme
    val preview = remember(scheme) { defaultThemeLookalike(scheme) }
    Row(modifier = Modifier.padding(horizontal = 12.dp)) {
        Box(modifier = Modifier.weight(1f)) {
            ThemeCard(
                theme = preview.copy(name = stringResource(R.string.theme_default_name)),
                bareKeys = bareKeys,
                selected = selected,
                onSelect = onSelect,
                onEdit = null,
                onExport = null,
                onDelete = null,
                subtitle = stringResource(R.string.theme_default_card_subtitle),
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

/**
 * The Default theme approximated as a spec from the app's own Material
 * scheme. Default has no spec of its own (the keyboard derives it from the
 * scheme), so anything that draws "the current theme" outside the keyboard,
 * its gallery card and the keycap catcher's paddle, starts from this.
 */
internal fun defaultThemeLookalike(scheme: ColorScheme): ThemeSpec =
    themeFromSeed("preview_default", "Default", scheme.primary.argb(), dark = false).copy(
        boardBackground = scheme.surfaceContainerLow.argb(),
        keyBackground = scheme.surfaceContainerHighest.argb(),
        keyText = scheme.onSurface.argb(),
        modifierKeyBackground = scheme.surfaceContainerHigh.argb(),
        enterKeyBackground = scheme.primary.argb(),
        enterKeyText = scheme.onPrimary.argb(),
        accent = scheme.primary.argb(),
    )

/** A theme card's outline, which its selection ring follows. */
private val ThemeCardShape = RoundedCornerShape(14.dp)

/** How long the picked card takes to put its ring and tick on. */
private const val CardSelectMs = 180

/** How long the card left behind takes to let go of its tick: a little quicker. */
private const val CardDeselectMs = 140

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThemeCard(
    theme: ThemeSpec,
    selected: Boolean,
    onSelect: () -> Unit,
    onEdit: (() -> Unit)?,
    onExport: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    /** Tries the theme on, to type in before choosing it (#1859); null draws no eye. */
    onPreview: (() -> Unit)? = null,
    subtitle: String? = null,
    /** Opens the community publish dialog; null on built-ins, which are not the user's to publish. */
    onPublish: (() -> Unit)? = null,
    /** Whether this theme sits on the keyboard Themes tool's shortlist; null hides the toggle. */
    panelShown: Boolean? = null,
    onTogglePanel: (() -> Unit)? = null,
    /** Replaces the theme's own name as the card title — the family's label. */
    title: String? = null,
    /** A family card's dot row, under the preview; null on single-look cards. */
    swatches: (@Composable () -> Unit)? = null,
    /**
     * The editor this card's pencil opens, when it opens one directly. The
     * preview and the name then fly into that screen's own preview and
     * heading, so the card reads as the thing being opened.
     *
     * Null on the cards whose pencil does something else first — a built-in is
     * copied before it is edited, and the copy has an id this card never sees.
     */
    editRoute: String? = null,
    /**
     * Ticks or unticks the card for the gallery's bulk actions; null on the
     * cards those cannot act on (the built-ins and Default). While [picking],
     * a plain tap does the same, rather than switching to the theme.
     */
    onLongClick: (() -> Unit)? = null,
    /** Whether the gallery is picking cards; the ring and the tick then mean picked, not in use. */
    picking: Boolean = false,
    picked: Boolean = false,
    /** Key borders is off, so the preview draws the labels alone; see [ThemePreview]. */
    bareKeys: Boolean = false,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    val picks = picking && onLongClick != null
    val ringOn = if (picks) picked else selected
    // A built-in theme draws its translated name; a theme the user made keeps
    // the name the user typed.
    val displayName = title ?: themeName(theme)
    // The editor is headed with the *look's* name. On a plain card that is the
    // headline; on a family card the headline is the family's label and the
    // look's name is the line under it. The flight has to leave from whichever
    // of the two says the same word the heading will.
    val nameTag = if (editRoute == null) Modifier
    else Modifier.wmSharedBounds(takeOffKey("title", editRoute))
    // Picking a theme moves the ring from one card to another. It thickens and
    // takes the accent over a moment on the card picked, and lets go of it on
    // the card left, rather than both snapping. Read in the draw phase below,
    // so each frame of it redraws the two cards without recomposing them —
    // each card holds a whole keyboard preview. The gallery keys every card
    // on its theme, so this plays when the pick changes and not when a card
    // is handed a different slot.
    val reduceMotion = LocalReduceMotion.current
    val ringTarget = if (ringOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val ringWidthTarget = if (ringOn) 2.dp else 1.dp
    val ringColor by animateColorAsState(
        ringTarget,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = CardSelectMs),
        label = "themeCardRing",
    )
    val ringWidth by animateDpAsState(
        ringWidthTarget,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = CardSelectMs),
        label = "themeCardRingWidth",
    )
    Column(
        modifier = Modifier
            .padding(4.dp)
            .clip(ThemeCardShape)
            .drawWithCache {
                val outline = ThemeCardShape.createOutline(size, layoutDirection, this)
                onDrawWithContent {
                    drawContent()
                    // Reduce motion reads the target, not a value a frame
                    // behind it. The stroke is centred on the edge and twice
                    // the ring's width: the clip above cuts it to exactly the
                    // ring's width inside the card, which is what `border`
                    // drew here before.
                    val width = if (reduceMotion) ringWidthTarget else ringWidth
                    drawOutline(
                        outline,
                        color = if (reduceMotion) ringTarget else ringColor,
                        style = Stroke(width = width.toPx() * 2f),
                    )
                }
            }
            .then(
                if (onLongClick == null) {
                    Modifier.clickable(onClick = onSelect)
                } else {
                    Modifier.combinedClickable(
                        onClick = if (picks) onLongClick else onSelect,
                        onLongClick = onLongClick,
                        onLongClickLabel = stringResource(R.string.theme_pick_label),
                    )
                },
            )
            .padding(6.dp),
    ) {
        Box {
            ThemePreview(
                theme,
                modifier = if (editRoute == null) Modifier
                else Modifier.wmSharedBounds(takeOffKey("preview", editRoute)),
                // Drawn once and kept as a picture: the gallery is dozens of
                // cards, and a glass or photo theme is a lot of work per card.
                cached = true,
                bareKeys = bareKeys,
            )
            // On the preview's own corner rather than in the row of buttons
            // below, which is already as wide as a card on a narrow phone.
            // Built like the add-on gallery's download badge (StatusBadge),
            // same disc, size and inset, so the two corners match (#1859).
            if (onPreview != null && !picks) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(onClick = onPreview, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Outlined.Visibility,
                            contentDescription = stringResource(R.string.theme_try_desc, displayName),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        swatches?.invoke()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    displayName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 4.dp, top = 4.dp)
                        .then(if (title == null) nameTag else Modifier),
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .then(if (title != null) nameTag else Modifier),
                    )
                }
            }
            val check: @Composable () -> Unit = {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = stringResource(R.string.theme_selected_desc),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            // The tick answers the tap: it pops in on the card picked while
            // the one on the card left shrinks away. While picking it is a
            // checkbox, drawn only: the whole card is what takes the tap.
            if (picks) {
                Checkbox(checked = picked, onCheckedChange = null, modifier = Modifier.size(18.dp))
            } else if (reduceMotion) {
                if (selected) check()
            } else {
                AnimatedVisibility(
                    visible = selected,
                    enter = scaleIn(tween(durationMillis = CardSelectMs), initialScale = 0.5f) +
                        fadeIn(tween(durationMillis = CardSelectMs)),
                    exit = scaleOut(tween(durationMillis = CardDeselectMs), targetScale = 0.5f) +
                        fadeOut(tween(durationMillis = CardDeselectMs)),
                ) { check() }
            }
        }
        if (onEdit != null || onExport != null || onDelete != null) {
            // Switched off while picking, as a swipe on a picked note is: the
            // next tap is meant for a tick, not for one card's pencil or bin.
            // Kept in place, so the cards do not shrink under the finger that
            // has just long-pressed one.
            Row(Modifier.alpha(if (picks) 0.38f else 1f)) {
                if (onEdit != null) {
                    // Wrapped even with no route: a card that opens a copy
                    // still has to say which screen the next one was opened
                    // from, or the flight that lands there is keyed on nothing.
                    val edit = takeOffClick(onEdit)
                    IconButton(onClick = edit, modifier = Modifier.size(34.dp), enabled = !picks) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.theme_edit_desc, displayName),
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onExport != null) {
                    IconButton(onClick = onExport, modifier = Modifier.size(34.dp), enabled = !picks) {
                        Icon(
                            Icons.Outlined.FileUpload,
                            contentDescription = stringResource(R.string.theme_export_desc, displayName),
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onPublish != null) {
                    IconButton(onClick = onPublish, modifier = Modifier.size(34.dp), enabled = !picks) {
                        Icon(
                            Icons.Outlined.Public,
                            contentDescription = stringResource(R.string.community_publish_theme_desc, displayName),
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(34.dp), enabled = !picks) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.theme_delete_desc, displayName),
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (panelShown != null && onTogglePanel != null) {
                    IconButton(onClick = onTogglePanel, modifier = Modifier.size(34.dp), enabled = !picks) {
                        Icon(
                            Icons.Outlined.PushPin,
                            contentDescription = stringResource(
                                if (panelShown) {
                                    R.string.theme_panel_shown_desc
                                } else {
                                    R.string.theme_panel_hidden_desc
                                },
                                displayName,
                            ),
                            modifier = Modifier.size(17.dp),
                            tint = if (panelShown) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.theme_delete_title)) },
            text = { Text(stringResource(R.string.theme_delete_message, displayName)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) {
                    Text(stringResource(CommonR.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }
}

/**
 * The dock while cards of Your themes are picked: how many, grouping their
 * looks into one theme or splitting them apart, every card at once, and
 * deleting them. Close (or back) stops picking.
 */
@Composable
private fun ThemePickBar(
    count: Int,
    allPicked: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onDelete: () -> Unit,
    /** Saves the picked cards in one zip of theme files. */
    onExport: () -> Unit,
    /** Gathers the picked cards' looks into one family; null with fewer than two cards. */
    onGroup: (() -> Unit)?,
    /** Lets the picked looks stand alone; null when none of them shares a family. */
    onUngroup: (() -> Unit)?,
) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClear) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_cancel))
            }
            Text(
                pluralStringResource(R.plurals.theme_picked_count, count, count),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (onGroup != null) {
                IconButton(onClick = onGroup) {
                    Icon(Icons.Outlined.UnfoldLess, contentDescription = stringResource(R.string.theme_group_action))
                }
            }
            if (onUngroup != null) {
                IconButton(onClick = onUngroup) {
                    Icon(Icons.Outlined.UnfoldMore, contentDescription = stringResource(R.string.theme_ungroup_action))
                }
            }
            IconButton(onClick = onSelectAll, enabled = !allPicked) {
                Icon(Icons.Outlined.SelectAll, contentDescription = stringResource(CommonR.string.common_select_all))
            }
            IconButton(onClick = onExport) {
                Icon(Icons.Outlined.FileUpload, contentDescription = stringResource(R.string.pick_export_action))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(CommonR.string.common_delete))
            }
        }
    }
}

// ---- theme editor ----

/**
 * The family stored under [routeId], and the look [lookId] inside it — the
 * family itself once that look has gone. Null once the family has gone too.
 */
private fun openFamilyAndLook(
    settings: KeyboardSettings,
    routeId: String,
    lookId: String,
): Pair<ThemeSpec, ThemeSpec>? {
    val family = settings.customThemes.findThemeFamily(routeId) ?: return null
    return family to (family.selfAndVariants().find { it.id == lookId } ?: family)
}

/** What a row reads for the instant between its look being deleted and the editor closing. */
private val GoneLook = ThemeSpec(id = "", name = "")

/**
 * The look the theme editor has open, read a field at a time.
 *
 * Every edit rewrites the stored theme, so read as one object the look was new
 * on every write and every row of the editor recomposed to find its own field
 * unchanged. Through [watch] a row recomposes when the field it draws changes
 * and not otherwise.
 */
@Stable
private class OpenLook(
    private val settings: LiveSettings,
    /** The id the route named, which finds the family that stores it. */
    private val routeId: String,
    /** The look being edited: the family itself or one of its variants. */
    val id: String,
) {
    /** The family and the look as stored now, for a write; null once deleted. */
    fun now(): Pair<ThemeSpec, ThemeSpec>? = openFamilyAndLook(settings.value, routeId, id)

    /** [pick] of the look, recomposing the caller only when that changes. */
    @Composable
    fun <R> watch(pick: (ThemeSpec) -> R): R = watchWith { _, look -> pick(look) }

    /** [pick] of the settings and the look, for a value that falls back to a setting. */
    @Composable
    fun <R> watchWith(pick: (KeyboardSettings, ThemeSpec) -> R): R =
        settings.watch { pick(it, openFamilyAndLook(it, routeId, id)?.second ?: GoneLook) }
}

/**
 * The theme editor's undo and redo (#665): whole theme families, like the
 * layout editor's whole layouts, so every write the screen makes is covered
 * without each one knowing about it — the rows, the pickers, the photo
 * sources, a variant added or deleted.
 *
 * It watches the stored family rather than the writes. A change that lands
 * within [THEME_UNDO_GROUP_MS] of the one before it joins its step, so a
 * slider's drag or a name typed out is one undo, not one per frame or letter.
 * A family this history wrote back itself (an undo or a redo) is recognised
 * and not recorded as a new edit. Session-scoped, as the layout editor's is.
 *
 * A photo is a file the theme points at. Picking a new one leaves the old
 * file for the daily sweep, so undoing a photo change finds its picture.
 */
@Stable
private class ThemeEditHistory {
    var undo by mutableStateOf(emptyList<ThemeSpec>())
        private set
    var redo by mutableStateOf(emptyList<ThemeSpec>())
        private set

    /**
     * Bumped when an undo or a redo has landed in storage. The text fields
     * that keep their own copy while typing are keyed on it, so they show the
     * restored text instead of what was typed before.
     */
    var restores by mutableIntStateOf(0)
        private set
    private var last: ThemeSpec? = null
    private var lastAt = 0L
    private var restoring: ThemeSpec? = null

    /** The family as stored now; called whenever it changes. */
    fun observe(family: ThemeSpec?) {
        if (family == null) return
        val before = last
        last = family
        if (before == null || before == family) return
        if (family == restoring) {
            restoring = null
            lastAt = 0L
            restores++
            return
        }
        val now = SystemClock.uptimeMillis()
        if (undo.isEmpty() || now - lastAt > THEME_UNDO_GROUP_MS) {
            undo = (undo + before).takeLast(UndoDepth)
        }
        redo = emptyList()
        lastAt = now
    }

    /** The family to write back for one step back, or null with none left. */
    fun stepBack(): ThemeSpec? {
        val target = undo.lastOrNull() ?: return null
        val current = last ?: return null
        undo = undo.dropLast(1)
        redo = redo + current
        restoring = target
        return target
    }

    /** The family to write back for one step forward again. */
    fun stepForward(): ThemeSpec? {
        val target = redo.lastOrNull() ?: return null
        val current = last ?: return null
        redo = redo.dropLast(1)
        undo = (undo + current).takeLast(UndoDepth)
        restoring = target
        return target
    }
}

/**
 * The theme editor's writes to the family [familyId], one at a time.
 *
 * A slider's drag makes dozens of edits, and each write saves every theme the
 * user has. Started one per edit, they queued up and were still landing long
 * after the drag. Here the edits made during a write wait together and go in
 * as the next one. Each runs on what is stored by then, so none of them can
 * put back what another had changed. Used from the main thread only.
 */
private class ThemeEdits(
    private val repository: SettingsRepository,
    private val scope: CoroutineScope,
    private val familyId: String,
    /** The wallpaper's palettes now, which the colour picker's Palette tab offers; null below Android 12. */
    private val tones: () -> WallpaperTones?,
) {
    private val waiting = ArrayList<(ThemeSpec) -> ThemeSpec>()
    private var writing = false

    fun add(edit: (ThemeSpec) -> ThemeSpec) {
        waiting += edit
        if (writing) return
        writing = true
        scope.launch {
            try {
                // Leaving the editor must not lose the last of a drag.
                withContext(NonCancellable) {
                    while (waiting.isNotEmpty()) {
                        val batch = waiting.toList()
                        waiting.clear()
                        val palette = tones()
                        repository.editCustomTheme(familyId) { family ->
                            // A colour taken off the Palette tab is recorded
                            // as its shade, so a theme that follows the
                            // wallpaper keeps that palette and tone when the
                            // wallpaper changes (Telegram 17184).
                            batch.fold(family) { theme, edit -> edit(theme) }.withPalettePicks(palette)
                        }
                    }
                }
            } finally {
                writing = false
            }
        }
    }
}

/** Theme edits closer together than this undo as one step; see [ThemeEditHistory]. */
private const val THEME_UNDO_GROUP_MS = 800L

/**
 * High contrast repaints the keys, the board and the hints over whatever theme
 * is on, and the previews here draw the theme as it is stored. Without a word
 * about it, a theme edited to the user's own colours looks right in every card
 * and wrong on the keyboard (#493).
 */
@Composable
private fun HighContrastThemeBanner(repository: SettingsRepository, settings: LiveSettings) {
    if (!settings.watch { it.accessibility.highContrast }) return
    val scope = rememberCoroutineScope()
    StateBanner(
        text = stringResource(R.string.theme_high_contrast_on_body),
        action = stringResource(CommonR.string.common_disable),
    ) { scope.launch { repository.setHighContrastKeys(false) } }
}

/**
 * The editor draws the theme's keys as they are stored, so with Key borders
 * off (#356) every key colour picked here would seem to do nothing on the
 * keyboard. The gallery's cards already draw the keys without borders, so the
 * note is the editor's alone.
 */
@Composable
private fun KeyBordersOffBanner(repository: SettingsRepository, settings: LiveSettings) {
    if (!settings.watch { it.accessibility.bareKeys }) return
    val scope = rememberCoroutineScope()
    StateBanner(
        text = stringResource(R.string.theme_key_borders_off_body),
        action = stringResource(CommonR.string.common_enable),
    ) { scope.launch { repository.setKeyBorders(true) } }
}

/**
 * Says where the keyboard keeps a theme of its own (issue #806): a layout, one
 * of its pages, one of its panel tabs, a shared panel layout. Those draw in
 * their own theme whatever is picked here, and the editor's preview leaves
 * them out (#779), so without this the two disagree with nothing saying why.
 * Clear takes the theme off every place listed.
 */
@Composable
private fun ThemePinsBanner(repository: SettingsRepository, settings: LiveSettings) {
    val sharedPanels by repository.customPanelLayouts.collectAsStateWithLifecycle(emptyList())
    val pins = settings.watch { it.themePins(sharedPanels) }
    if (pins.isEmpty()) return
    val scope = rememberCoroutineScope()
    val places = mutableListOf<String>()
    for (pin in pins) {
        val theme = themeDisplayName(settings, pin.themeId)
        val panel = pin.layerKey?.let(::panelKindForLayerKey)
        val layer = LayoutLayer.entries.firstOrNull { it.key == pin.layerKey }
        val layerName = layer?.let { stringResource(layerTitleRes(it)) } ?: pin.layerKey
        places += when {
            pin.layoutName == null && panel != null ->
                stringResource(R.string.theme_pin_shared_panel, stringResource(panelTitleRes(panel)), theme)
            pin.layerKey == null -> stringResource(R.string.theme_pin_layout, pin.layoutName.orEmpty(), theme)
            panel != null -> stringResource(
                R.string.theme_pin_panel, pin.layoutName.orEmpty(), stringResource(panelTitleRes(panel)), theme,
            )
            else -> stringResource(R.string.theme_pin_layer, pin.layoutName.orEmpty(), layerName.orEmpty(), theme)
        }
    }
    StateBanner(
        text = stringResource(R.string.theme_pins_body, places.joinToString("; ")),
        action = stringResource(R.string.theme_pins_clear_action),
    ) { scope.launch { repository.clearThemePins(pins) } }
}

@Composable
fun ThemeEditorScreen(
    repository: SettingsRepository,
    settings: LiveSettings,
    themeId: String,
    onNavigate: (String) -> Unit = {},
) {
    val follows = settings.watch { it.customThemes.findThemeFamily(themeId)?.followWallpaper == true }
    CompositionLocalProvider(LocalColorPickerOpensOnPalette provides follows) {
        ThemeEditorContent(repository, settings, themeId, onNavigate)
    }
}

/**
 * The Key caps art group of [ThemeEditorContent] (#1396, #1675): the picture
 * cut across the keys, which keys show it, and the keys' own picture. Kept out
 * of [ThemeEditorContent], whose frame is at its dex budget.
 */
@Composable
private fun KeyCapsArtGroup(
    look: OpenLook,
    settings: LiveSettings,
    pictures: PictureChoice,
    edits: ThemeEdits,
) {
    // Read and written here rather than handed in, so the call in
    // ThemeEditorContent builds no lambda and holds no extra registers.
    fun update(transform: (ThemeSpec) -> ThemeSpec) =
        edits.add { family -> family.replacingMember(look.id, transform) }
    val portraitImage = look.watch { it.backgroundImage }
    val hasImage = portraitImage != null
    val picturedKeys = look.watch { it.pictureOnKeys }
    SettingsGroup(
        stringResource(R.string.theme_key_caps_art_section_title),
        foldKey = "theme/key_caps_art",
        info = stringResource(R.string.theme_key_caps_art_section_body),
    ) {
        item { KeyCapsPictureRow(portraitImage) { pictures.choose(BackgroundSlot.PORTRAIT, onKeys = true) } }
        item {
            // One photo cut up across the keys: the glass samples the
            // picture on every key and the board is a plain colour between
            // them. Writes ordinary glass fields; see withPictureOnKeys.
            val cut = look.watch { it.pictureOnKeys }
            ToggleSetting(
                R.string.theme_picture_on_keys_title,
                stringResource(
                    if (hasImage) R.string.theme_picture_on_keys_subtitle else R.string.theme_picture_on_keys_no_image,
                ),
                checked = cut,
                info = stringResource(R.string.theme_picture_on_keys_info),
                // Left on with no picture, it can still be turned off.
                enabled = hasImage || cut,
                disabledReason = DisabledReason(stringResource(R.string.theme_picture_on_keys_no_image)),
            ) { on -> update { t -> t.withPictureOnKeys(on) } }
        }
        // Which keys show it (#1675); the rest stay as the theme drew them.
        item(visible = picturedKeys, level = SettingLevel.STANDARD) {
            PictureKeysRow(settings, look.watch { it }) { change -> update(change) }
        }
        // A picture of their own, the board keeping the theme picture (#1675).
        item(visible = picturedKeys, level = SettingLevel.STANDARD) {
            KeyPictureRow(look.watch { it }) { change -> update(change) }
        }
    }
}

/** Runs [action] when the phone's own keyboard comes up, WM Keyboard or another one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnPhoneKeyboardUp(action: () -> Unit) {
    // Ours says so itself, which a window that gets no keyboard inset needs.
    val ours by KeyboardControls.windowShown.collectAsState()
    val up = ours || WindowInsets.isImeVisible
    val current by rememberUpdatedState(action)
    LaunchedEffect(up) { if (up) current() }
}

/** Closes the phone's keyboard and leaves the text box that had it. */
@Composable
private fun rememberPutPhoneKeyboardAway(): () -> Unit {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return {
        focus.clearFocus()
        keyboard?.hide()
    }
}

@Composable
private fun ThemeEditorContent(
    repository: SettingsRepository,
    settings: LiveSettings,
    themeId: String,
    onNavigate: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // The route id can name a variant; the editor opens on that look, inside
    // the family entry that stores it. The family's id and the open look's are
    // what decide the screen; each row reads its own field of the look below.
    val familyId = settings.watch { it.customThemes.findThemeFamily(themeId)?.id }
    if (familyId == null) {
        Text(
            stringResource(R.string.theme_editor_missing_body),
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    // Which look is open. Survives process death; a look deleted meanwhile
    // falls back to the family itself.
    var editingId by rememberSaveable(familyId) { mutableStateOf(themeId) }
    val editing = editingId
    val lookId = settings.watch { openFamilyAndLook(it, themeId, editing)?.second?.id } ?: familyId
    val look = remember(settings, themeId, lookId) { OpenLook(settings, themeId, lookId) }
    // Every write goes through the family entry: editing a look must never
    // promote it to a top-level theme of its own.
    val edits = remember(repository, familyId) {
        val app = context.applicationContext
        ThemeEdits(repository, scope, familyId) { deviceWallpaperPalette(app)?.tones }
    }
    fun update(transform: (ThemeSpec) -> ThemeSpec) =
        edits.add { family -> family.replacingMember(look.id, transform) }
    // Undo and redo over every write to this theme (#665); see ThemeEditHistory.
    val history = remember(familyId) { ThemeEditHistory() }
    val storedFamily = settings.watch { it.customThemes.findThemeFamily(themeId) }
    LaunchedEffect(history, storedFamily) { history.observe(storedFamily) }
    fun restore(family: ThemeSpec?) {
        family ?: return
        edits.add { family }
    }

    var cropOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var cropLandscapeOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var shapePickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var popupShapePickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var chipShapePickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var menuShapePickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var cardShapePickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var toolShapePickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    val pictures = remember(lookId) { PictureChoice() }

    // The photo rows appear only once the user has started using photos.
    // Somebody who sets one picture from their gallery -- which is most people
    // -- never sees either, and the screen they do use stays shorter for it.
    val collection by produceState(initialValue = emptyList<PoolEntry>(), themeId) {
        value = PhotoBackgroundManager.readPool(context).entries
    }
    // What decides which rows the groups hold, and what their "?" says; each
    // row reads its own value.
    val rotateOn = settings.watch { it.photoBackground.rotateEnabled }
    val hasPhotoKeys = settings.watch { s ->
        s.providerCredentials().any { it.typeId in PHOTO_KEY_TYPES && it.apiKey.isNotBlank() }
    }
    val showRotation = collection.isNotEmpty() || rotateOn
    val showServices = hasPhotoKeys || collection.any { it.credit != null }
    val popupsOn = settings.watch { it.popup.enabled }
    val hasVariants = settings.watch { it.customThemes.findThemeFamily(themeId)?.variants?.isNotEmpty() == true }
    val hasImage = look.watch { it.backgroundImage != null }
    val imagePlays = look.watch { it.backgroundAnimated }
    // Whether either picture can play, read off the files: a still one has
    // no use for the Play switch (#1403).
    val portraitImage = look.watch { it.backgroundImage }
    val landscapeImagePath = look.watch { it.backgroundImageLandscape }
    val imageCanMove by produceState(initialValue = imagePlays, portraitImage, landscapeImagePath) {
        value = withContext(Dispatchers.IO) {
            listOfNotNull(portraitImage, landscapeImagePath).any { isAnimatedImageFile(File(it)) }
        }
    }
    val hasLandscapeImage = look.watch { it.backgroundImageLandscape != null }
    val photoCredit = look.watch { it.backgroundPhoto }
    val landscapePhotoCredit = look.watch { it.backgroundPhotoLandscape }
    val hasOneHandedFill = look.watch { it.oneHandedPanelBackground != null }
    val hasKeyBorder = look.watch { it.keyBorderColor != null }
    val hasKeyShadow = look.watch { it.keyElevationDp > 0f }
    val hasPressedHighlight = look.watch { it.pressedKeyLook?.highlight != null }
    val texturedSlots = look.watch { t -> KeyTextureSlot.entries.filter { it.pathIn(t) != null }.toSet() }
    val overrideIds = look.watch { it.keyOverrides.keys.sorted() }
    val decals = look.watch { it.decals }
    val hasPopupBorder = look.watch { it.popupBorderColor != null }
    val popupHighlight = look.watch { it.popupSelectedBackground }
    val hasToolBorder = look.watch { it.toolBorderColor != null }
    val hasChipBorder = look.watch { it.chipBorderColor != null }
    val chipRadiusShown = look.watch { t ->
        keyShapeKindOrNull(t.chipShape).let {
            it == null || it == KeyShapeKind.ROUNDED || it == KeyShapeKind.CUT
        }
    }
    val themeAnimates = look.watch { it.animation != ThemeAnimation.NONE }
    val effectKind = look.watch { keyEffectKindOrNull(it.keyEffect) }
    val effectImages = look.watch { it.keyEffectImages }
    val effectColourCustom = look.watch { keyEffectColorMode(it.keyEffectColor) == KeyEffectColorMode.CUSTOM }

    ThemePictureDialog(repository, settings, look, pictures, onNavigate)

    // Live preview, pinned under the bar so it stays put while the sections
    // below scroll (#43). The keyboard itself, not a mock-up (#148): a
    // miniature at real proportions here, and at actual size docked along the
    // bottom of the window when the floating button asks for it, where the
    // sections scroll above it the way an app does over the keyboard. One
    // typed buffer serves both, so switching between them loses nothing.
    val previewSandbox = remember(familyId) { mutableStateOf(ThemePreviewSandbox()) }
    var keyboardDocked by rememberSaveable(familyId) { mutableStateOf(false) }
    // Picking (#265): the preview stops typing and every press on it opens the
    // style of what was pressed — a key's own sheet, the toolbar's, the strip's.
    var picking by rememberSaveable(familyId) { mutableStateOf(false) }
    var partSheet by rememberSaveable(lookId) { mutableStateOf<ThemePart?>(null) }
    var overrideEditorId by rememberSaveable(lookId) { mutableStateOf<String?>(null) }
    // The picked key's own name for the sheet's heading ("Left", "Clipboard"),
    // which an id alone cannot always give back.
    var overrideEditorTitle by rememberSaveable(lookId) { mutableStateOf<String?>(null) }
    // Several keys at once (Telegram 6201, a whole number row in one colour):
    // with the chip on, a press adds the key to [severalIds] or takes it back
    // out, and Style opens one sheet whose every change reaches them all
    // ([overrideGroup]). Off, a press opens the key's own sheet as before.
    var pickSeveral by rememberSaveable(familyId) { mutableStateOf(false) }
    var severalIds by rememberSaveable(lookId) { mutableStateOf(listOf<String>()) }
    var overrideGroup by rememberSaveable(lookId) { mutableStateOf(listOf<String>()) }
    val picker = remember(lookId) {
        PreviewPicker(
            // One part open at a time: the section for what was pressed takes
            // the place of whatever was open under the preview.
            onKey = { pick ->
                if (pickSeveral) {
                    severalIds = if (pick.id in severalIds) severalIds - pick.id else severalIds + pick.id
                } else {
                    partSheet = null
                    overrideGroup = emptyList()
                    overrideEditorTitle = pick.title
                    overrideEditorId = pick.id
                }
            },
            onToolbar = {
                overrideEditorId = null
                partSheet = ThemePart.TOOLBAR
            },
            onStrip = {
                overrideEditorId = null
                partSheet = ThemePart.STRIP
            },
        )
    }
    // Back takes the docked keyboard down first, as it would a real one.
    BackHandler(enabled = keyboardDocked) { keyboardDocked = false }
    // The phone's keyboard, called up over it, takes its place (Telegram
    // 18626): Samsung's quick setting opens it with no text box to type in,
    // and there were two keyboards on the page.
    OnPhoneKeyboardUp { keyboardDocked = false }
    val putPhoneKeyboardAway = rememberPutPhoneKeyboardAway()
    // …and leaves picking once nothing it opened is still up.
    BackHandler(enabled = picking && partSheet == null && overrideEditorId == null) { picking = false }
    // Leaving picking, or the several-keys chip, drops the keys gathered so far.
    LaunchedEffect(picking, pickSeveral) { if (!picking || !pickSeveral) severalIds = emptyList() }
    // Picking happens on the pinned miniature, where an open sheet leaves the
    // keyboard in sight above it; the docked one would sit under the sheet.
    LaunchedEffect(picking) { if (picking) keyboardDocked = false }
    // The strip shows only while there is something on it, so its sheet puts a
    // few words there, and taking them away again brings the toolbar back.
    val sampleWords = stringResource(R.string.theme_pick_strip_sample_words)
    LaunchedEffect(partSheet, sampleWords) {
        val sample = if (partSheet == ThemePart.STRIP) {
            sampleWords.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
        val box = previewSandbox.value.copy(sampleSuggestions = sample)
        previewSandbox.value = if (sample.isEmpty()) box else box.showingPanel(PanelMode.NONE)
    }
    val reduceMotion = settings.watch { it.reduceMotion }
    val previewScale = rememberPreviewScale(PreviewScaleSlot.THEME_EDITOR)
    // The heading scrolls away over the pinned keyboard; see RegisterHidingHeader.
    RegisterHidingHeader()
    RegisterPinned {
        AnimatedVisibility(
            visible = !keyboardDocked,
            enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
            exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut(),
        ) {
            Column {
                AnimatedVisibility(
                    visible = picking,
                    enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
                    exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut(),
                ) {
                    PickBar(
                        settings = settings,
                        sandbox = previewSandbox,
                        onPart = {
                            overrideEditorId = null
                            partSheet = it
                        },
                        onDone = { picking = false },
                        several = SeveralKeys(
                            on = pickSeveral,
                            ids = severalIds,
                            onToggle = { pickSeveral = it },
                            onStyle = {
                                severalIds.firstOrNull()?.let { first ->
                                    partSheet = null
                                    overrideGroup = severalIds
                                    overrideEditorTitle = null
                                    overrideEditorId = first
                                }
                            },
                        ),
                    )
                }
                // Edge to edge (#769): inset, the miniature drew every key a
                // size the keyboard never is. The grips under its corners
                // make it smaller instead (#967), for a phone where the full
                // width left the sections below no room.
                ScalablePreview(
                    scale = previewScale.floatValue,
                    onScale = { previewScale.floatValue = it },
                    onScaleSettled = {
                        previewScale.floatValue = it
                        storePreviewScale(context, PreviewScaleSlot.THEME_EDITOR, it)
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    ThemeKeyboardPreview(
                        settings = settings.watch { it },
                        theme = look.watch { it },
                        sandbox = previewSandbox,
                        miniature = true,
                        keepKeyBorders = true,
                        // The gallery card's miniature grows into this one. Both
                        // draw the same theme at two sizes, which is what
                        // [wmSharedBounds] is for — the keys scale rather than
                        // being laid out again mid-flight.
                        modifier = Modifier.wmSharedBounds(landingKey("preview")),
                        picker = picker.takeIf { picking },
                        previewScale = previewScale.floatValue,
                    )
                }
                // The way into picking, worded (#769): it was a bare pencil in
                // the corner of the keyboard, and nobody could tell it from a
                // key. Undo and redo sit beside it (#665), each while it has a step.
                if (!picking) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(enabled = history.undo.isNotEmpty(), onClick = { restore(history.stepBack()) }) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Undo,
                                contentDescription = stringResource(R.string.theme_editor_undo_desc),
                            )
                        }
                        IconButton(enabled = history.redo.isNotEmpty(), onClick = { restore(history.stepForward()) }) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Redo,
                                contentDescription = stringResource(R.string.theme_editor_redo_desc),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        FilledTonalButton(onClick = { picking = true }) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.theme_pick_start_label))
                        }
                    }
                }
            }
        }
    }
    RegisterDock {
        AnimatedVisibility(
            visible = keyboardDocked,
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                slideInVertically { it } + expandVertically(expandFrom = Alignment.Top)
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                slideOutVertically { it } + shrinkVertically(shrinkTowards = Alignment.Top)
            },
        ) {
            ThemeKeyboardPreview(
                settings = settings.watch { it },
                theme = look.watch { it },
                sandbox = previewSandbox,
                miniature = false,
                onHide = { keyboardDocked = false },
                keepKeyBorders = true,
            )
        }
    }
    RegisterFab {
        FloatingActionButton(
            onClick = {
                keyboardDocked = !keyboardDocked
                // Picking lives on the pinned miniature, so the docked board
                // is for typing again.
                if (keyboardDocked) {
                    picking = false
                    putPhoneKeyboardAway()
                }
            },
        ) {
            Icon(
                if (keyboardDocked) Icons.Outlined.KeyboardHide else Icons.Outlined.Keyboard,
                contentDescription = stringResource(
                    if (keyboardDocked) {
                        R.string.theme_preview_keyboard_hide_desc
                    } else {
                        R.string.theme_preview_keyboard_show_desc
                    },
                ),
            )
        }
    }

    // The part being styled (#265), on the page straight under the pinned
    // preview rather than on a sheet pulled up over it (#769): a sheet covered
    // the keyboard it was changing once it was dragged up, and its scrim dimmed
    // the rest. Back closes the part before it leaves picking.
    BackHandler(enabled = partSheet != null || overrideEditorId != null) {
        partSheet = null
        overrideEditorId = null
        overrideEditorTitle = null
    }
    overrideEditorId?.let { id ->
        // The keys this sheet styles together, when it was opened from Style
        // on several picked keys; just [id] otherwise.
        val group = overrideGroup.takeIf { id in it && it.size > 1 }
        KeyOverrideDialog(
            id = id,
            title = overrideEditorTitle
                ?: group?.let { pluralStringResource(R.plurals.theme_pick_several_title, it.size, it.size) },
            look = look,
            popupsShown = popupsOn,
            // The theme's own effect group hides itself under reduce motion,
            // and a per-key burst is the same burst.
            effectsShown = !reduceMotion,
            onChange = { changed ->
                if (group == null) {
                    update { t -> t.copy(keyOverrides = t.keyOverrides + (id to changed)) }
                } else {
                    // What changed on the first key, and only that, on every
                    // key picked: a key's own border survives a new fill.
                    update { t ->
                        val before = t.keyOverrides[id] ?: KeyOverride()
                        t.copy(
                            keyOverrides = t.keyOverrides + group.associateWith { other ->
                                (t.keyOverrides[other] ?: KeyOverride()).withChangesOf(before, changed)
                            },
                        )
                    }
                }
            },
            onDismiss = {
                overrideEditorId = null
                overrideEditorTitle = null
                overrideGroup = emptyList()
            },
        )
    }
    if (partSheet == ThemePart.TOOLBAR) {
        ThemePartSheet(
            title = stringResource(R.string.theme_toolbar_section_title),
            onDismiss = { partSheet = null },
        ) {
            SettingsGroup {
                item {
                    // The fill behind the tools, its own row or the strip while the
                    // tools hold it. Auto follows the suggestion strip's fill, which
                    // itself follows the board, so the fallback swatch walks that chain.
                    NullableColorRow(
                        R.string.theme_toolbar_background_title,
                        look.watch { it.toolbarBackground },
                        fallback = look.watch { it.suggestionBarBackground ?: it.boardBackground },
                        supportsAlpha = true,
                        info = stringResource(R.string.theme_toolbar_background_body),
                        onChange = { update { t -> t.copy(toolbarBackground = it) } },
                    )
                }
                item(level = SettingLevel.STANDARD) {
                    val toolShape = look.watchWith { s, t -> toolShapeKindOrNull(t.toolShape) ?: s.toolShape }
                    WmRow(
                        title = stringResource(R.string.theme_tool_shape_title),
                        icon = SettingsRowIcons[R.string.theme_tool_shape_title],
                        subtitle = keyShapeName(toolShape),
                        trailing = {
                            KeyShapeSwatch(
                                kind = toolShape,
                                radiusDp = look.watchWith { s, t -> t.toolCircleRadiusDp ?: s.toolCircleRadiusDp },
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = { toolShapePickerOpen = true },
                    )
                }
                item {
                    NullableColorRow(
                        R.string.theme_tool_icons_title, look.watch { it.toolbarIcon },
                        fallback = look.watch { t ->
                            colorOf(t.keyText).copy(alpha = 0.65f)
                                .compositeOver(colorOf(t.boardBackground)).argb()
                        },
                        onChange = { update { t -> t.copy(toolbarIcon = it) } },
                    )
                }
                item(level = SettingLevel.STANDARD) {
                    NullableColorRow(
                        R.string.theme_tool_circles_title,
                        look.watch { it.toolCircleBackground }, fallback = look.watch { it.effectiveToolCircle() },
                        supportsAlpha = true,
                        onChange = { update { t -> t.copy(toolCircleBackground = it) } },
                    )
                }
                item(level = SettingLevel.STANDARD) {
                    NullableColorRow(
                        R.string.theme_tool_circle_active_title,
                        look.watch { it.toolCircleActiveBackground }, fallback = look.watch { it.effectivePressed() },
                        supportsAlpha = true,
                        onChange = { update { t -> t.copy(toolCircleActiveBackground = it) } },
                    )
                }
                item(level = SettingLevel.ADVANCED) {
                    // The glyph on an active tool. Its own row rather than a shade of
                    // the fill: a FlorisBoard sheet states the two separately, and
                    // deriving one from the other threw away a colour the theme set.
                    NullableColorRow(
                        R.string.theme_tool_circle_active_icon_title,
                        look.watch { it.toolCircleActiveIcon },
                        fallback = look.watch { it.toolCircleActiveBackground?.let(::onColorFor) ?: it.accent },
                        onChange = { update { t -> t.copy(toolCircleActiveIcon = it) } },
                    )
                }
                item(level = SettingLevel.STANDARD) {
                    // Colour then width, the way the key border is set: the colour is
                    // what turns the outline on, and the width row appears with it.
                    NullableColorRow(
                        R.string.theme_tool_border_title,
                        look.watch { it.toolBorderColor }, fallback = look.watch { it.toolbarIcon ?: it.keyText },
                        supportsAlpha = true,
                        onChange = { update { t -> t.copy(toolBorderColor = it) } },
                    )
                }
                if (hasToolBorder) {
                    item(level = SettingLevel.ADVANCED) {
                        SliderRow(
                            R.string.theme_tool_border_width_title,
                            value = look.watch { it.toolBorderWidthDp },
                            range = 0f..3f,
                            display = { "%.1f dp".format(it) },
                        ) { update { t -> t.copy(toolBorderWidthDp = (it * 10).toInt() / 10f) } }
                    }
                }
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_tool_elevation_title,
                        value = look.watch { it.toolElevationDp },
                        range = 0f..MAX_ELEVATION_DP,
                        display = { "%.1f dp".format(it) },
                    ) { update { t -> t.copy(toolElevationDp = (it * 10).toInt() / 10f) } }
                }
            }
        }
    }
    // The popups as a part of their own (#769): the bubble a press raises and
    // the alternates a hold opens, drawn in the draft at the top so a colour
    // or a shape can be judged without holding a key on the preview.
    if (partSheet == ThemePart.POPUP) {
        ThemePartSheet(
            title = stringResource(R.string.theme_popup_part_title),
            onDismiss = { partSheet = null },
        ) {
            PopupStylePreview(
                settings = settings.watch { it },
                themeId = look.id,
                bubbleShown = popupsOn,
            )
            SettingsGroup {
                item {
                    NullableColorRow(
                        R.string.theme_popup_background_title,
                        look.watch { it.popupBackground }, fallback = look.watch { it.effectivePopup() },
                        supportsAlpha = true,
                        onChange = { update { t -> t.copy(popupBackground = it) } },
                    )
                }
                item {
                    NullableColorRow(
                        R.string.theme_popup_text_title,
                        look.watch { it.popupText }, fallback = look.watch { it.keyText },
                        onChange = { update { t -> t.copy(popupText = it) } },
                    )
                }
                item(level = SettingLevel.STANDARD) {
                    // Beside the popup colours rather than down in Corners, where it
                    // sat behind the custom-radii switch: the shape is not a radius,
                    // and a theme that wants round popups on the standard radii had to
                    // turn a slider group on to reach it.
                    val popupShape = look.watchWith { s, t -> keyShapeKindOrNull(t.popupShape) ?: s.popup.shape }
                    WmRow(
                        title = stringResource(R.string.theme_popup_shape_title),
                        icon = SettingsRowIcons[R.string.theme_popup_shape_title],
                        subtitle = keyShapeName(popupShape),
                        trailing = {
                            KeyShapeSwatch(
                                kind = popupShape,
                                radiusDp = look.watchWith { s, t -> t.popupCornerRadiusDp ?: s.popup.cornerRadiusDp },
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = { popupShapePickerOpen = true },
                    )
                }
                // The preview bubble is the only thing that reads the placement, and
                // no bubble is ever published while key popups are switched off. The
                // theme keeps whatever was authored here — the row is hidden, not
                // cleared — so an exported theme is unaffected.
                if (popupsOn) item(level = SettingLevel.STANDARD) {
                    // Placement: whether the bubble grows out of the key or floats
                    // detached above it; the first option leaves the global setting
                    // in charge.
                    ChoiceSetting(
                        title = R.string.theme_popup_placement_title,
                        options = listOf(
                            null to stringResource(R.string.theme_popup_placement_default_label),
                            "key" to stringResource(R.string.theme_popup_placement_key_label),
                            "float" to stringResource(R.string.theme_popup_placement_float_label),
                        ),
                        selected = look.watch { t ->
                            t.popupPlacement
                                ?.lowercase()
                                ?.takeIf { it == "key" || it == "float" }
                        },
                        detail = { value ->
                            ChoiceDetail(
                                stringResource(
                                    when (value) {
                                        "key" -> R.string.theme_popup_placement_key_desc
                                        "float" -> R.string.theme_popup_placement_float_desc
                                        else -> R.string.theme_popup_placement_default_desc
                                    },
                                ),
                                when (value) {
                                    "key" -> Icons.Outlined.Keyboard
                                    "float" -> Icons.Outlined.Layers
                                    else -> Icons.Outlined.Tune
                                },
                            )
                        },
                        info = stringResource(R.string.theme_popup_placement_info),
                    ) { value -> update { t -> t.copy(popupPlacement = value) } }
                }
                item(level = SettingLevel.STANDARD) {
                    NullableColorRow(
                        R.string.theme_popup_border_title,
                        look.watch { it.popupBorderColor }, fallback = look.watch { it.popupText ?: it.keyText },
                        onChange = { update { t -> t.copy(popupBorderColor = it) } },
                    )
                }
                if (hasPopupBorder) {
                    item(level = SettingLevel.ADVANCED) {
                        SliderRow(
                            R.string.theme_border_width_title,
                            value = look.watch { it.popupBorderWidthDp },
                            range = 0f..3f,
                            display = { "%.1f dp".format(it) },
                        ) { update { t -> t.copy(popupBorderWidthDp = (it * 10).toInt() / 10f) } }
                    }
                }
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_popup_elevation_title,
                        value = look.watch { it.popupElevationDp ?: DEFAULT_POPUP_ELEVATION_DP },
                        range = 0f..MAX_ELEVATION_DP,
                        display = { "%.1f dp".format(it) },
                    ) { update { t -> t.copy(popupElevationDp = (it * 10).toInt() / 10f) } }
                }
                item(level = SettingLevel.STANDARD) {
                    // The highlight under the alternate your finger is on, and under
                    // the selected row of the language picker.
                    NullableColorRow(
                        R.string.theme_popup_selected_title,
                        look.watch { it.popupSelectedBackground }, fallback = look.watch { it.accent },
                        supportsAlpha = true,
                        info = stringResource(R.string.theme_popup_selected_body),
                        onChange = { update { t -> t.copy(popupSelectedBackground = it) } },
                    )
                }
                popupHighlight?.let { highlight ->
                    item(level = SettingLevel.ADVANCED) {
                        NullableColorRow(
                            R.string.theme_popup_selected_text_title,
                            look.watch { it.popupSelectedText },
                            fallback = onColorFor(highlight),
                            onChange = { update { t -> t.copy(popupSelectedText = it) } },
                        )
                    }
                }
                item(level = SettingLevel.STANDARD) {
                    // Circle, square or only a border under the alternate the
                    // finger is on (Telegram 11089).
                    PopupHighlightShapeRow(look.watch { it.popupHighlightShape }) { shape ->
                        update { t -> t.withPopupHighlight(shape) }
                    }
                }
                item(level = SettingLevel.ADVANCED) {
                    // The list menus (language picker, clipboard and emoji menus)
                    // derive a safe shape from the popup shape unless named here — a
                    // slanted bubble is charming, a slanted menu clips its rows.
                    val menuShape = look.watch { keyShapeKindOrNull(it.menuShape) }
                    val effective = menuShape ?: safeContainerKind(
                        look.watchWith { s, t -> keyShapeKindOrNull(t.popupShape) ?: s.popup.shape },
                    )
                    WmRow(
                        title = stringResource(R.string.theme_menu_shape_title),
                        icon = SettingsRowIcons[R.string.theme_menu_shape_title],
                        subtitle = if (menuShape == null) {
                            stringResource(
                                R.string.theme_shape_auto_safe_value,
                                keyShapeName(effective),
                            )
                        } else {
                            keyShapeName(menuShape)
                        },
                        trailing = {
                            KeyShapeSwatch(
                                kind = effective,
                                radiusDp = look.watchWith { s, t -> t.popupCornerRadiusDp ?: s.popup.cornerRadiusDp },
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = { menuShapePickerOpen = true },
                    )
                }
            }
        }
    }
    // The strip's own colours and the size of the words beside the first one,
    // opened when the strip is pressed on the preview (#265). The preview puts
    // a few words on the strip while it is open.
    if (partSheet == ThemePart.STRIP) {
        ThemePartSheet(
            title = stringResource(R.string.theme_strip_sheet_title),
            onDismiss = { partSheet = null },
        ) {
            SettingsGroup {
                item {
                    // The strip follows the board until the theme says otherwise, so
                    // its fallback swatch is the board's own colour and Auto is the
                    // resting state (issue #109).
                    NullableColorRow(
                        R.string.theme_suggestion_bar_title,
                        look.watch { it.suggestionBarBackground },
                        fallback = look.watch { it.boardBackground },
                        supportsAlpha = true,
                        info = stringResource(R.string.theme_suggestion_bar_body),
                        onChange = { update { t -> t.copy(suggestionBarBackground = it) } },
                    )
                }
                item {
                    NullableColorRow(
                        R.string.theme_suggestion_text_title,
                        look.watch { it.suggestionText }, fallback = look.watch { it.keyText },
                        onChange = { update { t -> t.copy(suggestionText = it) } },
                    )
                }
                item(level = SettingLevel.STANDARD) {
                    // The suggestions beside the primary one: their own colour, and
                    // their size as a share of the primary's (#504). Auto is the
                    // strip's text colour at full size, which is what they always were.
                    NullableColorRow(
                        R.string.theme_other_suggestions_title,
                        look.watch { it.secondarySuggestionText },
                        fallback = look.watch { it.suggestionText ?: it.keyText },
                        info = stringResource(R.string.theme_other_suggestions_body),
                        onChange = { update { t -> t.copy(secondarySuggestionText = it) } },
                    )
                }
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_other_suggestions_size_title,
                        value = look.watch { it.secondarySuggestionScale ?: 1f },
                        range = SECONDARY_SUGGESTION_SCALE_RANGE,
                        display = { "${(it * 100).roundToInt()}%" },
                        info = stringResource(R.string.theme_other_suggestions_size_body),
                    ) {
                        // Stored in 5% steps, and the resting value stays null so a
                        // theme that never touched the slider stays "same size".
                        val stepped = (it * 20).roundToInt() / 20f
                        update { t -> t.copy(secondarySuggestionScale = stepped.takeIf { s -> s != 1f }) }
                    }
                }
                item(level = SettingLevel.STANDARD) {
                    // The pills under the words while Coloured suggestions is on
                    // (#510). Auto is the accent washed thin, which is all they were.
                    NullableColorRow(
                        R.string.theme_suggestion_pill_title,
                        look.watch { it.suggestionPillBackground },
                        fallback = look.watch { it.accent.withAlphaFraction(if (it.dark) 0.16f else 0.10f) },
                        supportsAlpha = true,
                        info = stringResource(R.string.theme_suggestion_pill_body),
                        onChange = { update { t -> t.copy(suggestionPillBackground = it) } },
                    )
                }
                item(level = SettingLevel.STANDARD) {
                    NullableColorRow(
                        R.string.theme_primary_suggestion_pill_title,
                        look.watch { it.primarySuggestionPillBackground },
                        fallback = look.watch { t ->
                            // The same resolution the keyboard makes: the plain pill
                            // laid over itself, or the accent a step deeper.
                            t.suggestionPillBackground?.let { pill ->
                                val a = pill.alphaFraction()
                                pill.withAlphaFraction(1f - (1f - a) * (1f - a))
                            } ?: t.accent.withAlphaFraction(if (t.dark) 0.34f else 0.24f)
                        },
                        supportsAlpha = true,
                        info = stringResource(R.string.theme_primary_suggestion_pill_body),
                        onChange = { update { t -> t.copy(primarySuggestionPillBackground = it) } },
                    )
                }
            }
        }
    }

    val untitledName = stringResource(R.string.theme_untitled_name)
    val offLabel = stringResource(CommonR.string.common_off)

    // The theme's looks: a chip per member, an add chip, and — when a
    // variant is open — a way to delete it. Everything below the row edits
    // the open look alone.
    var confirmDeleteVariant by remember(lookId) { mutableStateOf(false) }
    HighContrastThemeBanner(repository, settings)
    KeyBordersOffBanner(repository, settings)
    ThemePinsBanner(repository, settings)
    SettingsGroup(stringResource(R.string.theme_variant_section_title), foldKey = "theme/variant") {
        item {
            val members = settings.watch { s ->
                s.customThemes.findThemeFamily(themeId)?.selfAndVariants()?.map { it.id to it.name }.orEmpty()
            }
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                members.forEach { (memberId, memberName) ->
                    FilterChip(
                        selected = memberId == lookId,
                        onClick = { editingId = memberId },
                        label = { Text(memberName.ifBlank { untitledName }) },
                    )
                }
                AssistChip(
                    onClick = {
                        scope.launch {
                            val (family, theme) = look.now() ?: return@launch
                            if (family.variants.size < MAX_THEME_VARIANTS) {
                                val vid = "${family.id}_v${System.currentTimeMillis()}"
                                // A copy of the open look. Image paths are
                                // shared, not copied: the sweep keeps a file
                                // as long as any member points at it.
                                val fresh = theme.copy(
                                    id = vid,
                                    name = context.safeString(
                                        R.string.theme_duplicate_name,
                                        theme.name,
                                    ),
                                    variants = emptyList(),
                                    familyName = null,
                                )
                                repository.upsertCustomTheme(
                                    family.copy(variants = family.variants + fresh),
                                )
                                editingId = vid
                            }
                        }
                    },
                    enabled = members.size - 1 < MAX_THEME_VARIANTS,
                    label = { Text(stringResource(R.string.theme_variant_add_action)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Add, contentDescription = null, Modifier.size(16.dp))
                    },
                )
                if (lookId != familyId) {
                    IconButton(
                        onClick = { confirmDeleteVariant = true },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.theme_variant_delete_action),
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (hasVariants) {
            item {
                // Same local-echo pattern as the name field below: the field
                // is the source of truth while the user types.
                val storedFamilyName = settings.watch { it.customThemes.findThemeFamily(themeId)?.familyName }
                var familyNameText by rememberSaveable(familyId, history.restores) {
                    mutableStateOf(storedFamilyName.orEmpty())
                }
                OutlinedTextField(
                    value = familyNameText,
                    onValueChange = { text ->
                        familyNameText = text
                        scope.launch {
                            val (family, _) = look.now() ?: return@launch
                            repository.upsertCustomTheme(
                                family.copy(familyName = text.ifBlank { null }),
                            )
                        }
                    },
                    label = { Text(stringResource(R.string.theme_family_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
    if (confirmDeleteVariant) {
        AlertDialog(
            onDismissRequest = { confirmDeleteVariant = false },
            title = { Text(stringResource(R.string.theme_variant_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.theme_variant_delete_message,
                        look.watch { it.name }.ifBlank { untitledName },
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteVariant = false
                    val doomedId = lookId
                    editingId = familyId
                    scope.launch { repository.deleteCustomThemeVariant(familyId, doomedId) }
                }) {
                    Text(stringResource(CommonR.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteVariant = false }) {
                    Text(stringResource(CommonR.string.common_cancel))
                }
            },
        )
    }

    val storedName = look.watch { it.name }
    var name by rememberSaveable(lookId, history.restores) { mutableStateOf(storedName) }
    OutlinedTextField(
        value = name,
        onValueChange = {
            name = it
            update { t -> t.copy(name = it.ifBlank { untitledName }) }
        },
        label = { Text(stringResource(R.string.theme_name_label)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    )

    val seedImageNote = stringResource(R.string.photo_seed_keeps_image_body)
        .takeIf { hasImage || hasLandscapeImage }
    SettingsGroup(
        stringResource(R.string.theme_seed_section_title),
        foldKey = "theme/seed",
        info = listOfNotNull(stringResource(R.string.theme_seed_section_body), seedImageNote)
            .joinToString("\n\n"),
    ) {
        // Changing the seed or the light/dark switch rebuilds every colour. The
        // board keeps how see-through it is, so the photo stays visible -- but
        // it is worth saying, because the colours around it do all change.
        item {
            // No `default`: the switch belongs to the theme being edited, and
            // a theme's own light/dark is whatever it was authored as. There is
            // no shipped value to reset it to.
            ToggleSetting(
                R.string.theme_editor_dark_title,
                stringResource(R.string.theme_editor_dark_subtitle),
                checked = look.watch { it.dark },
                info = stringResource(R.string.theme_editor_dark_info),
            ) { dark -> update { t -> t.reseeded(t.enterKeyBackground, dark) } }
        }
        item {
            // Issue #357. The theme keeps its own colours and the keyboard moves
            // them onto the wallpaper on the way to the screen, so this is a
            // switch rather than a one-way conversion: off gives them back.
            val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            ToggleSetting(
                R.string.theme_follow_wallpaper_title,
                stringResource(
                    if (supported) {
                        R.string.theme_follow_wallpaper_subtitle
                    } else {
                        R.string.theme_follow_wallpaper_unsupported
                    },
                ),
                checked = look.watch { it.followWallpaper },
                info = stringResource(R.string.theme_follow_wallpaper_info),
                enabled = supported,
                disabledReason = DisabledReason(stringResource(R.string.theme_follow_wallpaper_unsupported)),
            ) { follow -> update { t -> t.copy(followWallpaper = follow) } }
        }
        item {
            LazyRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SeedSwatches) { seed ->
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colorOf(seed))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable { update { t -> t.reseeded(seed, t.dark) } },
                    )
                }
            }
        }
    }

    SettingsGroup(
        stringResource(R.string.theme_board_section_title),
        foldKey = "theme/board",
        // Not with the picture on the keys, where the board is a solid colour.
        info = stringResource(R.string.theme_background_image_alpha_body)
            .takeIf { look.watch { it.backgroundImage != null && !it.pictureOnKeys } },
    ) {
        item {
            ColorRow(
                R.string.theme_board_background_title,
                look.watch { it.boardBackground },
                supportsAlpha = true,
            ) {
                update { t -> t.copy(boardBackground = it) }
            }
        }
        item(level = SettingLevel.STANDARD) {
            val boardBackground = look.watch { it.boardBackground }
            val accent = look.watch { it.accent }
            GradientEditor(
                title = R.string.theme_board_gradient_title,
                subtitle = stringResource(R.string.theme_board_gradient_subtitle),
                gradient = look.watch { it.boardGradient },
                defaultGradient = GradientSpec(
                    colors = listOf(boardBackground or 0xFF000000L, accent),
                    type = GradientType.LINEAR,
                    angleDeg = 135f,
                ),
                onChange = { update { t -> t.copy(boardGradient = it) } },
            )
        }
        item(level = SettingLevel.STANDARD) {
            // The navigation bar follows the board until the theme says
            // otherwise, so its fallback swatch is the board's own colour and
            // Auto is the resting state (issue #109). The strip's twin of this
            // row lives on the strip's own sheet (#265).
            NullableColorRow(
                R.string.theme_navigation_bar_title,
                look.watch { it.navigationBarBackground },
                fallback = look.watch { it.boardBackground },
                supportsAlpha = true,
                info = stringResource(R.string.theme_navigation_bar_body),
                onChange = { update { t -> t.copy(navigationBarBackground = it) } },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            // The rail beside the board in one-handed mode. Auto leaves it
            // transparent, so the board runs on behind it.
            NullableColorRow(
                R.string.theme_one_handed_title,
                look.watch { it.oneHandedPanelBackground },
                fallback = look.watch { it.boardBackground },
                supportsAlpha = true,
                info = stringResource(R.string.theme_one_handed_body),
                onChange = { update { t -> t.copy(oneHandedPanelBackground = it) } },
            )
        }
        // Nested: the glyphs only need their own colour once the rail has a
        // fill of its own to sit on.
        if (hasOneHandedFill) {
            item(level = SettingLevel.ADVANCED) {
                NullableColorRow(
                    R.string.theme_one_handed_icon_title,
                    look.watch { it.oneHandedPanelIcon },
                    fallback = look.watch { it.secondaryText ?: it.suggestionText ?: it.keyText },
                    onChange = { update { t -> t.copy(oneHandedPanelIcon = it) } },
                )
            }
        }
        item(level = SettingLevel.ADVANCED) {
            // Before the first picture row, where someone about to pick one
            // looks for how big it should be (#397).
            NavRow(
                R.string.theme_assets_title,
                subtitle = stringResource(R.string.theme_assets_subtitle),
            ) { onNavigate(themeAssetsRoute(look.id)) }
        }
        item {
            BackgroundImageRow(
                settings = settings,
                look = look,
                onDelete = { scope.launch { repository.clearThemePhoto(look.id, landscape = false) } },
                onClick = { pictures.choose(BackgroundSlot.PORTRAIT) },
            )
        }
        photoCredit?.let { credit ->
            // Both services make it necessary to name the photographer where
            // their photo is shown, so the credit sits on the row itself.
            item { PhotoCreditRow(credit) { url -> openLink(context, url) } }
        }
        if (hasImage) {
            item {
                NavRow(
                    R.string.theme_crop_image_title,
                    subtitle = stringResource(R.string.theme_crop_image_subtitle),
                ) { cropOpen = true }
            }
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_image_opacity_title,
                    value = look.watch { it.backgroundImageOpacity },
                    range = 0f..1f,
                    display = { "${(it * 100).toInt()}%" },
                ) { update { t -> t.copy(backgroundImageOpacity = it) } }
            }
            // Darkens the picture itself (#1222), where lowering the opacity
            // fades it into the board colour: over a light board that is
            // lighter, never darker. Reaches the picture on the keys too.
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_image_brightness_title,
                    value = look.watch { it.backgroundImageBrightness },
                    range = IMAGE_BRIGHTNESS_MIN..1f,
                    display = { "${(it * 100).roundToInt()}%" },
                    info = stringResource(R.string.theme_image_brightness_info),
                ) { update { t -> t.copy(backgroundImageBrightness = (it * 100).roundToInt() / 100f) } }
            }
            // Only for a picture that stands still (#1403): blurring a
            // moving one re-renders the effect every frame and broke it, so
            // the row is not there to be reached while it plays. Turning the
            // animation off below brings it back.
            item(visible = !imagePlays, level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_image_blur_title,
                    value = look.watch { it.backgroundImageBlur },
                    range = 0f..25f,
                    display = { if (it < 0.5f) offLabel else it.toInt().toString() },
                    // On the keys' slices as well while the picture is on
                    // them (#1395); see withImageBlur.
                ) { update { t -> t.withImageBlur(it) } }
            }
            // The switch only for a picture that can move at all.
            if (!reduceMotion && imageCanMove) item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.theme_background_animated_title,
                    stringResource(R.string.theme_background_animated_subtitle),
                    checked = look.watch { it.backgroundAnimated },
                    info = stringResource(R.string.theme_background_animated_info),
                ) { on ->
                    update { t ->
                        t.copy(
                            backgroundAnimated = on,
                            backgroundImageBlur = if (on) 0f else t.backgroundImageBlur,
                        )
                    }
                }
            }
        }
        item(level = SettingLevel.STANDARD) {
            val landscapeImage = look.watch { it.backgroundImageLandscape }
            WmRow(
                title = stringResource(R.string.theme_background_image_landscape_title),
                subtitle = stringResource(
                    if (landscapeImage == null) {
                        R.string.theme_background_image_landscape_none
                    } else {
                        R.string.theme_background_image_replace
                    },
                ),
                leading = { ImageThumb(landscapeImage) },
                trailing = {
                    val existingLandscapeImage = landscapeImage
                    if (existingLandscapeImage != null) {
                        TextButton(onClick = {
                            scope.launch { repository.clearThemePhoto(look.id, landscape = true) }
                        }) { Text(stringResource(CommonR.string.common_delete)) }
                    }
                },
                onClick = { pictures.choose(BackgroundSlot.LANDSCAPE) },
            )
        }
        landscapePhotoCredit?.let { credit ->
            item(level = SettingLevel.STANDARD) { PhotoCreditRow(credit) { url -> openLink(context, url) } }
        }
        if (hasLandscapeImage) {
            item(level = SettingLevel.STANDARD) {
                NavRow(
                    R.string.theme_crop_landscape_title,
                    subtitle = stringResource(R.string.theme_crop_image_subtitle),
                ) { cropLandscapeOpen = true }
            }
        }
        // Only offered once there is something to rotate. Most people set one
        // photo and stop, and a row for a feature they have not started is
        // clutter in the one screen they do use.
        item(visible = showRotation, level = SettingLevel.STANDARD, waitsOnSetting = false) {
            NavRow(
                R.string.photo_rotation_title,
                subtitle = stringResource(R.string.photo_rotation_subtitle),
                value = stringResource(
                    if (rotateOn) {
                        CommonR.string.common_on
                    } else {
                        CommonR.string.common_off
                    },
                ),
                route = PHOTO_ROTATION_ROUTE,
            ) { onNavigate(PHOTO_ROTATION_ROUTE) }
        }
        // Likewise: somebody who never opens the online picker has no key to
        // manage. The picker's own "add a key" action reaches this screen.
        item(visible = showServices && !OfflineBuild.isThisBuild, level = SettingLevel.STANDARD, waitsOnSetting = !OfflineBuild.isThisBuild) {
            NavRow(
                R.string.photo_services_title,
                subtitle = stringResource(R.string.photo_services_subtitle),
                route = PHOTO_HUB_ROUTE,
            ) { onNavigate(PHOTO_HUB_ROUTE) }
        }
    }

    val cropSource = look.watch { it.backgroundImage }
    if (cropOpen && cropSource != null) {
        CropImageDialog(
            path = cropSource,
            landscape = false,
            onCropped = { newPath ->
                scope.launch {
                    val (family, theme) = look.now() ?: return@launch
                    // The crop decodes one frame and writes it back, so an
                    // animation does not survive it. Whether the theme still
                    // animates is now down to the other orientation's image.
                    val stillAnimated = withContext(Dispatchers.IO) {
                        theme.backgroundImageLandscape?.let { isAnimatedImageFile(File(it)) } == true
                    }
                    repository.upsertCustomTheme(
                        family.replacingMember(theme.id) {
                            theme.copy(
                                backgroundImage = newPath,
                                backgroundAnimated = stillAnimated,
                            )
                        },
                    )
                    repository.showOwnThemePhoto(theme.id)
                }
                cropOpen = false
            },
            onDismiss = { cropOpen = false },
        )
    }
    val cropLandscapeSource = look.watch { it.backgroundImageLandscape }
    if (cropLandscapeOpen && cropLandscapeSource != null) {
        CropImageDialog(
            path = cropLandscapeSource,
            landscape = true,
            onCropped = { newPath ->
                scope.launch {
                    val (family, theme) = look.now() ?: return@launch
                    // As above: the cropped landscape image is a still now, so
                    // only the portrait one can keep the flag on.
                    val stillAnimated = withContext(Dispatchers.IO) {
                        theme.backgroundImage?.let { isAnimatedImageFile(File(it)) } == true
                    }
                    repository.upsertCustomTheme(
                        family.replacingMember(theme.id) {
                            theme.copy(
                                backgroundImageLandscape = newPath,
                                backgroundAnimated = stillAnimated,
                            )
                        },
                    )
                    repository.showOwnThemePhoto(theme.id)
                }
                cropLandscapeOpen = false
            },
            onDismiss = { cropLandscapeOpen = false },
        )
    }

    if (shapePickerOpen) {
        KeyShapePickerDialog(
            selected = look.watch { it.keyShape },
            radiusDp = look.watchWith { s, t -> t.keyCornerRadiusDp ?: s.keyCornerRadiusDp },
            onPick = { kind ->
                update { t -> t.copy(keyShape = kind) }
                shapePickerOpen = false
            },
            onDismiss = { shapePickerOpen = false },
            offerNone = true,
        )
    }
    if (popupShapePickerOpen) {
        KeyShapePickerDialog(
            selected = look.watchWith { s, t -> keyShapeKindOrNull(t.popupShape) ?: s.popup.shape },
            radiusDp = look.watchWith { s, t -> t.popupCornerRadiusDp ?: s.popup.cornerRadiusDp },
            onPick = { kind ->
                update { t -> t.copy(popupShape = kind.name) }
                popupShapePickerOpen = false
            },
            onDismiss = { popupShapePickerOpen = false },
            title = R.string.theme_popup_shape_title,
        )
    }
    if (toolShapePickerOpen) {
        KeyShapePickerDialog(
            selected = look.watchWith { s, t -> toolShapeKindOrNull(t.toolShape) ?: s.toolShape },
            radiusDp = look.watchWith { s, t -> t.toolCircleRadiusDp ?: s.toolCircleRadiusDp },
            onPick = { kind ->
                update { t -> t.copy(toolShape = kind.name) }
                toolShapePickerOpen = false
            },
            onDismiss = { toolShapePickerOpen = false },
            title = R.string.theme_tool_shape_title,
            offerNone = true,
        )
    }
    if (chipShapePickerOpen) {
        KeyShapePickerDialog(
            selected = look.watch { keyShapeKindOrNull(it.chipShape) ?: KeyShapeKind.ROUNDED },
            radiusDp = look.watch { it.chipCornerRadiusDp ?: DefaultChipRadiusDp },
            onPick = { kind ->
                update { t -> t.copy(chipShape = kind.name) }
                chipShapePickerOpen = false
            },
            onDismiss = { chipShapePickerOpen = false },
            title = R.string.theme_chip_shape_title,
        )
    }
    if (menuShapePickerOpen) {
        KeyShapePickerDialog(
            selected = look.watch { keyShapeKindOrNull(it.menuShape) },
            radiusDp = look.watchWith { s, t -> t.popupCornerRadiusDp ?: s.popup.cornerRadiusDp },
            onPick = { kind ->
                update { t -> t.copy(menuShape = kind.name) }
                menuShapePickerOpen = false
            },
            onDismiss = { menuShapePickerOpen = false },
            title = R.string.theme_menu_shape_title,
            onAuto = {
                update { t -> t.copy(menuShape = null) }
                menuShapePickerOpen = false
            },
        )
    }
    if (cardShapePickerOpen) {
        KeyShapePickerDialog(
            selected = look.watch { keyShapeKindOrNull(it.cardShape) },
            radiusDp = look.watch { it.chipCornerRadiusDp ?: DefaultChipRadiusDp },
            onPick = { kind ->
                update { t -> t.copy(cardShape = kind.name) }
                cardShapePickerOpen = false
            },
            onDismiss = { cardShapePickerOpen = false },
            title = R.string.theme_card_shape_title,
            onAuto = {
                update { t -> t.copy(cardShape = null) }
                cardShapePickerOpen = false
            },
        )
    }

    val honeycombOn = look.watch { it.honeycomb }
    SettingsGroup(stringResource(R.string.theme_keys_section_title), foldKey = "theme/keys") {
        item {
            // A row plus a dialog, not a segmented row: a dozen shapes never fit
            // side by side, and a name on its own ("Squircle", "Leaf") does not
            // say what the key will look like. The dialog draws each one.
            val keyShape = look.watch { it.keyShape }
            WmRow(
                title = stringResource(R.string.theme_key_shape_title),
                icon = SettingsRowIcons[R.string.theme_key_shape_title],
                subtitle = keyShapeName(keyShape),
                trailing = {
                    KeyShapeSwatch(
                        kind = keyShape,
                        radiusDp = look.watchWith { s, t -> t.keyCornerRadiusDp ?: s.keyCornerRadiusDp },
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                onClick = { shapePickerOpen = true },
            )
        }
        item {
            // Under the shape, since it is one (#1390): every layout drawn as
            // a honeycomb, as a layout's own Honeycomb grid switch draws it.
            ToggleSetting(
                R.string.theme_honeycomb_title,
                stringResource(R.string.theme_honeycomb_subtitle),
                checked = look.watch { it.honeycomb },
                info = stringResource(R.string.theme_honeycomb_info),
            ) { on -> update { t -> t.copy(honeycomb = on) } }
        }
        // The bottom row (Symbols, comma, Space, period, Enter) as plain keys
        // under the theme's honeycomb. Only with the switch above: a layout's
        // own honeycomb is drawn as its author laid it out.
        item(visible = honeycombOn) {
            ToggleSetting(
                R.string.theme_honeycomb_plain_bottom_title,
                stringResource(R.string.theme_honeycomb_plain_bottom_subtitle),
                checked = look.watch { it.honeycombPlainBottomRow },
            ) { on -> update { t -> t.copy(honeycombPlainBottomRow = on) } }
        }
        item {
            // The hexagons as 0.6.7 drew them, before their corners followed
            // the key radius (#1563). Shown whether or not the switch above is
            // on: a layout's own honeycomb is drawn by this theme too.
            ToggleSetting(
                R.string.theme_honeycomb_pointed_title,
                stringResource(R.string.theme_honeycomb_pointed_subtitle),
                checked = look.watch { it.honeycombPointed },
            ) { on -> update { t -> t.copy(honeycombPointed = on) } }
        }
        item {
            ColorRow(
                R.string.theme_letter_keys_title,
                look.watch { it.keyBackground },
                supportsAlpha = true,
            ) {
                update { t -> t.copy(keyBackground = it) }
            }
        }
        item(level = SettingLevel.STANDARD) {
            GradientEditor(
                title = R.string.theme_key_gradient_title,
                subtitle = stringResource(R.string.theme_key_gradient_subtitle),
                gradient = look.watch { it.keyGradient },
                defaultGradient = GradientSpec(
                    colors = listOf(0x26FFFFFF, 0x00FFFFFF),
                    type = GradientType.LINEAR,
                    angleDeg = 90f,
                ),
                onChange = { update { t -> t.copy(keyGradient = it) } },
            )
        }
        item(level = SettingLevel.STANDARD) {
            // The same gradient on Shift, ?123, Enter and the rest (#1578),
            // kept in step with the letter keys' rather than copied once, so
            // reshaping it reshapes them all. Only with a gradient to spread.
            val hasGradient = look.watch { it.keyGradient != null }
            ToggleSetting(
                R.string.theme_key_gradient_every_key_title,
                stringResource(R.string.theme_key_gradient_every_key_subtitle),
                checked = look.watch { it.keyGradientEveryKey },
                enabled = hasGradient,
            ) { on -> update { t -> t.copy(keyGradientEveryKey = on) } }
        }
        item {
            ColorRow(R.string.theme_key_text_title, look.watch { it.keyText }) {
                update { t -> t.copy(keyText = it) }
            }
        }
        // A halo round the letters (#1222): keys over a busy photo stay readable.
        item {
            NullableColorRow(
                R.string.theme_key_text_outline_title,
                look.watch { it.keyTextOutline }, fallback = 0xFF000000,
                supportsAlpha = true,
                info = stringResource(R.string.theme_key_text_outline_body),
                onChange = { update { t -> t.copy(keyTextOutline = it) } },
            )
        }
        item {
            ColorRow(
                R.string.theme_modifier_keys_title,
                look.watch { it.modifierKeyBackground },
                supportsAlpha = true,
            ) {
                update { t -> t.copy(modifierKeyBackground = it) }
            }
        }
        item(level = SettingLevel.STANDARD) {
            NullableColorRow(
                R.string.theme_modifier_key_text_title,
                look.watch { it.modifierKeyText }, fallback = look.watch { it.keyText },
                onChange = { update { t -> t.copy(modifierKeyText = it) } },
            )
        }
        item(level = SettingLevel.STANDARD) {
            // Telegram group: one look for every key, without matching the
            // modifier and Enter colours to the letters by hand. One step,
            // so it undoes in one; each colour stays editable after.
            WmRow(
                title = stringResource(R.string.theme_match_letter_keys_title),
                icon = SettingsRowIcons[R.string.theme_match_letter_keys_title],
                subtitle = stringResource(R.string.theme_match_letter_keys_subtitle),
                onClick = {
                    update { t ->
                        t.copy(
                            modifierKeyBackground = t.keyBackground,
                            modifierKeyText = null,
                            enterKeyBackground = t.keyBackground,
                            enterKeyText = t.keyText,
                        )
                    }
                },
            )
        }
        item(level = SettingLevel.STANDARD) {
            NullableColorRow(
                R.string.theme_hint_text_title,
                look.watch { it.hintText }, fallback = look.watch { it.keyText },
                supportsAlpha = true,
                onChange = { update { t -> t.copy(hintText = it) } },
            )
        }
        item {
            // Alpha like the other two key faces: a see-through enter key is
            // half of a see-through keyboard (#504).
            ColorRow(
                R.string.theme_enter_key_title,
                look.watch { it.enterKeyBackground },
                supportsAlpha = true,
            ) {
                update { t -> t.copy(enterKeyBackground = it) }
            }
        }
        item(level = SettingLevel.STANDARD) {
            ColorRow(R.string.theme_enter_key_icon_title, look.watch { it.enterKeyText }) {
                update { t -> t.copy(enterKeyText = it) }
            }
        }
        item(level = SettingLevel.STANDARD) {
            NullableColorRow(
                R.string.theme_pressed_key_title,
                look.watch { it.pressedKeyBackground }, fallback = look.watch { it.effectivePressed() },
                onChange = { update { t -> t.copy(pressedKeyBackground = it) } },
            )
        }
        // The held key's shape, and what shows round it (#1855).
        item(level = SettingLevel.STANDARD) {
            PressedKeyShapeRow(
                selected = look.watch { it.pressedKeyLook?.shapeKind },
                keyShape = look.watch { it.keyShape },
                radiusDp = look.watchWith { s, t -> t.keyCornerRadiusDp ?: s.keyCornerRadiusDp },
            ) { kind -> update { t -> t.withPressedKey { it.copy(shape = kind?.name) } } }
        }
        item(level = SettingLevel.STANDARD) {
            NullableColorRow(
                R.string.theme_pressed_highlight_title,
                look.watch { it.pressedKeyLook?.highlight },
                fallback = look.watch { it.accent },
                supportsAlpha = true,
                info = stringResource(R.string.theme_pressed_highlight_body),
                onChange = { color -> update { t -> t.withPressedKey { it.copy(highlight = color) } } },
            )
        }
        item(visible = hasPressedHighlight, level = SettingLevel.STANDARD) {
            SliderRow(
                R.string.theme_pressed_highlight_width_title,
                value = look.watch { it.pressedKeyLook?.highlightWidthDp ?: DEFAULT_PRESSED_HIGHLIGHT_WIDTH_DP },
                range = PRESSED_HIGHLIGHT_WIDTH_RANGE,
                display = { "%.1f dp".format(it) },
            ) { width ->
                update { t -> t.withPressedKey { it.copy(highlightWidthDp = (width * 10).roundToInt() / 10f) } }
            }
        }
        // The labels while held (Telegram 7588): a pressed face far from the
        // key's own needs a label colour of its own, per class.
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_pressed_key_text_title,
                look.watch { it.pressedKeyText }, fallback = look.watch { it.keyText },
                onChange = { update { t -> t.copy(pressedKeyText = it) } },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_pressed_modifier_key_text_title,
                look.watch { it.pressedModifierKeyText },
                fallback = look.watch { it.modifierKeyText ?: it.keyText },
                onChange = { update { t -> t.copy(pressedModifierKeyText = it) } },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_pressed_enter_key_text_title,
                look.watch { it.pressedEnterKeyText },
                fallback = look.watch { it.modifierKeyText ?: it.keyText },
                onChange = { update { t -> t.copy(pressedEnterKeyText = it) } },
            )
        }
        item(level = SettingLevel.STANDARD) {
            NullableColorRow(
                R.string.theme_key_border_title,
                look.watch { it.keyBorderColor }, fallback = look.watch { it.keyText },
                onChange = { update { t -> t.copy(keyBorderColor = it) } },
            )
        }
        if (hasKeyBorder) {
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_border_width_title,
                    value = look.watch { it.keyBorderWidthDp },
                    range = 0f..3f,
                    display = { "%.1f dp".format(it) },
                ) { update { t -> t.copy(keyBorderWidthDp = (it * 10).toInt() / 10f) } }
            }
        }
        item(level = SettingLevel.ADVANCED) {
            // A lift, not a colour: the shadow is drawn by the platform from
            // the key's own outline. Shapes that cannot cast one stay flat
            // however far this is pushed, and so does a see-through key.
            SliderRow(
                R.string.theme_key_elevation_title,
                value = look.watch { it.keyElevationDp },
                range = 0f..MAX_ELEVATION_DP,
                display = { "%.1f dp".format(it) },
                info = stringResource(R.string.theme_key_elevation_body),
            ) { update { t -> t.copy(keyElevationDp = (it * 10).toInt() / 10f) } }
        }
        item(visible = hasKeyShadow, level = SettingLevel.ADVANCED) {
            // Unset is the platform's own black. Alpha counts: a soft coloured
            // glow is most of what the themes that set one are after.
            NullableColorRow(
                R.string.theme_key_shadow_color_title,
                look.watch { it.keyShadowColor }, fallback = 0xFF000000,
                supportsAlpha = true,
                info = stringResource(R.string.theme_key_shadow_color_body),
                onChange = { update { t -> t.copy(keyShadowColor = it) } },
            )
        }
    }

    var texturePickerSlot by remember(lookId) { mutableStateOf<KeyTextureSlot?>(null) }
    val texturePicker = rememberLauncherForActivityResult(
        PickPicture()
    ) { uri ->
        val slot = texturePickerSlot
        texturePickerSlot = null
        if (uri != null && slot != null) {
            val (family, theme) = look.now() ?: return@rememberLauncherForActivityResult
            scope.launch(Dispatchers.IO) {
                runCancellable {
                    val path = importKeyTexture(context, theme.id, slot, uri)
                    if (path != null) {
                        repository.upsertCustomTheme(
                            family.replacingMember(theme.id) { slot.withPath(theme, path) },
                        )
                    }
                }
            }
        }
    }
    ThemeGlassGroup(look, edits)

    SettingsGroup(
        stringResource(R.string.theme_texture_section_title),
        foldKey = "theme/texture",
        info = stringResource(R.string.theme_texture_section_body),
        level = SettingLevel.ADVANCED,
    ) {
        // The popup slot paints the preview bubble and nothing else, so it
        // drops out of the list while key popups are off.
        val slots = KeyTextureSlot.entries.filter {
            it != KeyTextureSlot.POPUP || popupsOn
        }
        for (slot in slots) {
            item {
                val path = look.watch { slot.pathIn(it) }
                WmRow(
                    title = stringResource(slot.titleRes),
                    subtitle = stringResource(
                        if (path != null) {
                            R.string.theme_texture_set_label
                        } else {
                            R.string.theme_texture_unset_label
                        },
                    ),
                    leading = { ImageThumb(path) },
                    swipeActions = if (path != null) {
                        listOf(
                            deleteSwipeAction(stringResource(CommonR.string.common_remove)) {
                                update { t ->
                                    slot.withPath(t, null)
                                }
                            },
                        )
                    } else {
                        emptyList()
                    },
                    trailing = {
                        if (path != null) {
                            IconButton(
                                onClick = {
                                    update { t ->
                                        slot.withPath(t, null)
                                    }
                                },
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription =
                                        stringResource(CommonR.string.common_remove),
                                )
                            }
                        }
                    },
                    onClick = {
                        texturePickerSlot = slot
                        texturePicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    },
                )
            }
        }
        if (slots.any { it in texturedSlots }) {
            item {
                ChoiceControl(
                    options = KeyTextureScale.entries.map { mode ->
                        mode to stringResource(
                            when (mode) {
                                KeyTextureScale.CROP -> R.string.theme_texture_scale_crop_label
                                KeyTextureScale.STRETCH ->
                                    R.string.theme_texture_scale_stretch_label
                                KeyTextureScale.TILE -> R.string.theme_texture_scale_tile_label
                            },
                        )
                    },
                    selected = look.watch { keyTextureScaleOrDefault(it.keyTextureScale) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    label = stringResource(R.string.theme_texture_scale_label),
                    detail = { mode ->
                        ChoiceDetail(stringResource(textureScaleDescRes(mode)))
                    },
                ) { mode -> update { t -> t.copy(keyTextureScale = mode.name) } }
            }
            item {
                SliderRow(
                    R.string.theme_texture_opacity_title,
                    value = look.watch { it.keyTextureOpacity },
                    range = 0.1f..1f,
                    display = { "${(it * 100).toInt()}%" },
                ) { update { t -> t.copy(keyTextureOpacity = (it * 100).toInt() / 100f) } }
            }
        }
    }

    var addOverrideOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    SettingsGroup(
        stringResource(R.string.theme_key_override_section_title),
        foldKey = "theme/key_override",
        info = stringResource(R.string.theme_key_override_section_body),
        level = SettingLevel.ADVANCED,
    ) {
        for (id in overrideIds) {
            item(key = id) {
                WmRow(
                    title = keyOverrideDisplayName(id),
                    swipeActions = listOf(
                        SwipeAction(Icons.Outlined.Edit, stringResource(CommonR.string.common_edit)) {
                            overrideEditorTitle = null
                            overrideEditorId = id
                        },
                        deleteSwipeAction(stringResource(CommonR.string.common_remove)) {
                            update { t -> t.copy(keyOverrides = t.keyOverrides - id) }
                        },
                    ),
                    trailing = {
                        IconButton(
                            onClick = {
                                update { t -> t.copy(keyOverrides = t.keyOverrides - id) }
                            },
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(CommonR.string.common_remove),
                            )
                        }
                    },
                    onClick = {
                        overrideEditorTitle = null
                        overrideEditorId = id
                    },
                )
            }
        }
        item {
            // Pressing the key itself is the usual way in (#265); typing its
            // letter stays for the key a layout the preview is not showing has.
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { picking = true }) {
                    Text(stringResource(R.string.theme_key_override_pick_action))
                }
                OutlinedButton(onClick = { addOverrideOpen = true }) {
                    Text(stringResource(R.string.theme_key_override_add_action))
                }
            }
        }
        item {
            // Many keys at once, by code, output or kind, as text (gap list 53).
            val rules = look.watch { it.ruleSheet?.takeIf { sheet -> !isEmptySheet(sheet) } != null }
            NavRow(
                R.string.theme_rule_sheet_title,
                subtitle = stringResource(
                    if (rules) R.string.theme_rule_sheet_subtitle_on else R.string.theme_rule_sheet_subtitle_off,
                ),
            ) { onNavigate(themeRulesRoute(look.id)) }
        }
    }
    if (addOverrideOpen) {
        AddKeyOverrideDialog(
            onAdd = { id ->
                addOverrideOpen = false
                update { t ->
                    t.copy(keyOverrides = t.keyOverrides + (id to (t.keyOverrides[id] ?: KeyOverride())))
                }
                overrideEditorTitle = null
                overrideEditorId = id
            },
            onDismiss = { addOverrideOpen = false },
        )
    }

    var decalEditorId by rememberSaveable(lookId) { mutableStateOf<String?>(null) }
    val decalPicker = rememberLauncherForActivityResult(
        PickPicture()
    ) { uri ->
        if (uri != null) {
            val (family, theme) = look.now() ?: return@rememberLauncherForActivityResult
            scope.launch(Dispatchers.IO) {
                runCancellable {
                    val decalId = "d${System.currentTimeMillis()}"
                    val path = importDecalImage(context, theme.id, decalId, uri)
                    if (path != null) {
                        repository.upsertCustomTheme(
                            family.replacingMember(theme.id) {
                                theme.copy(
                                    decals = theme.decals + DecalSpec(id = decalId, image = path),
                                )
                            },
                        )
                        decalEditorId = decalId
                    }
                }
            }
        }
    }
    SettingsGroup(
        stringResource(R.string.theme_decal_section_title),
        foldKey = "theme/decal",
        info = stringResource(R.string.theme_decal_section_body),
        level = SettingLevel.STANDARD,
    ) {
        decals.forEachIndexed { index, decal ->
            item(key = decal.id) {
                WmRow(
                    title = stringResource(R.string.theme_decal_item_label, index + 1),
                    leading = { Icon(Icons.Outlined.Image, contentDescription = null) },
                    swipeActions = listOf(
                        SwipeAction(Icons.Outlined.Edit, stringResource(CommonR.string.common_edit)) {
                            decalEditorId = decal.id
                        },
                        deleteSwipeAction(stringResource(CommonR.string.common_remove)) {
                            update { t ->
                                t.copy(decals = t.decals.filterNot { it.id == decal.id })
                            }
                        },
                    ),
                    trailing = {
                        IconButton(
                            onClick = {
                                update { t ->
                                    t.copy(decals = t.decals.filterNot { it.id == decal.id })
                                }
                            },
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = stringResource(CommonR.string.common_remove),
                            )
                        }
                    },
                    onClick = { decalEditorId = decal.id },
                )
            }
        }
        item(visible = decals.size < MAX_DECALS, waitsOnSetting = false) {
            OutlinedButton(
                onClick = {
                    decalPicker.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) { Text(stringResource(R.string.theme_decal_add_action)) }
        }
    }
    decalEditorId?.let { id ->
        DecalDialog(
            look = look,
            decalId = id,
            onChange = { changed ->
                update { t ->
                    t.copy(decals = t.decals.map { if (it.id == id) changed else it })
                }
            },
            onDismiss = { decalEditorId = null },
        )
    }

    SettingsGroup(stringResource(R.string.theme_accent_section_title), foldKey = "theme/accent") {
        item {
            ColorRow(
                R.string.theme_accent_title,
                look.watch { it.accent },
                info = stringResource(R.string.theme_accent_body),
            ) {
                update { t -> t.copy(accent = it) }
            }
        }
        item(level = SettingLevel.STANDARD) {
            NullableColorRow(
                R.string.theme_gesture_trail_title,
                look.watch { it.gestureTrailColor }, fallback = look.watch { it.accent },
                supportsAlpha = true,
                onChange = { update { t -> t.copy(gestureTrailColor = it) } },
            )
        }
    }

    // The toolbar, the strip and the popups are styled in sections of their
    // own (#265, #769), opened from these rows or by pressing the part on the
    // preview, so the page carries one short group for them instead of three
    // long ones.
    // Folds like the sections around it (#1318), rather than sitting open
    // among them.
    SettingsGroup(
        stringResource(R.string.theme_parts_section_title),
        info = stringResource(R.string.theme_parts_section_body),
        foldKey = "theme/parts",
    ) {
        item {
            WmRow(
                title = stringResource(R.string.theme_toolbar_section_title),
                icon = SettingsRowIcons[R.string.theme_toolbar_section_title],
                subtitle = stringResource(R.string.theme_parts_toolbar_subtitle),
                onClick = {
                    overrideEditorId = null
                    partSheet = ThemePart.TOOLBAR
                },
            )
        }
        item {
            WmRow(
                title = stringResource(R.string.theme_strip_sheet_title),
                icon = SettingsRowIcons[R.string.theme_strip_sheet_title],
                subtitle = stringResource(R.string.theme_parts_strip_subtitle),
                onClick = {
                    overrideEditorId = null
                    partSheet = ThemePart.STRIP
                },
            )
        }
        item {
            WmRow(
                title = stringResource(R.string.theme_popup_part_title),
                icon = SettingsRowIcons[R.string.theme_popup_background_title],
                subtitle = stringResource(R.string.theme_parts_popup_subtitle),
                onClick = {
                    overrideEditorId = null
                    partSheet = ThemePart.POPUP
                },
            )
        }
        item {
            WmRow(
                title = stringResource(R.string.theme_pick_start_title),
                icon = SettingsRowIcons[R.string.theme_pick_start_title],
                subtitle = stringResource(R.string.theme_pick_start_subtitle),
                onClick = { picking = true },
            )
        }
    }

    SettingsGroup(stringResource(R.string.theme_panels_section_title), foldKey = "theme/panels") {
        item(level = SettingLevel.STANDARD) {
            NullableColorRow(
                R.string.theme_cards_title,
                look.watch { it.chipBackground }, fallback = look.watch { it.modifierKeyBackground },
                supportsAlpha = true,
                onChange = { update { t -> t.copy(chipBackground = it) } },
            )
        }
        item(level = SettingLevel.STANDARD) {
            // The quieter line beside the main one, and the hairlines between
            // panel parts. Both used to be the suggestion colour at a fixed
            // alpha, which no theme could overrule.
            NullableColorRow(
                R.string.theme_secondary_text_title,
                look.watch { it.secondaryText },
                fallback = look.watch { it.suggestionText ?: it.keyText },
                supportsAlpha = true,
                info = stringResource(R.string.theme_secondary_text_body),
                onChange = { update { t -> t.copy(secondaryText = it) } },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_divider_title,
                look.watch { it.dividerColor },
                fallback = look.watch { it.suggestionText ?: it.keyText },
                supportsAlpha = true,
                info = stringResource(R.string.theme_divider_body),
                onChange = { update { t -> t.copy(dividerColor = it) } },
            )
        }
        // Gap list item 28: the emoji search bar and the recently-copied chip
        // can leave the shared card colour. Unset, each draws as it always did.
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_emoji_search_background_title,
                look.watch { it.emojiSearchBackground },
                fallback = look.watch { it.chipBackground ?: it.modifierKeyBackground },
                supportsAlpha = true,
                info = stringResource(R.string.theme_emoji_search_background_body),
                onChange = { update { t -> t.copy(emojiSearchBackground = it) } },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_emoji_search_text_title,
                look.watch { it.emojiSearchText },
                fallback = look.watch { it.suggestionText ?: it.keyText },
                onChange = { update { t -> t.copy(emojiSearchText = it) } },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_clip_chip_background_title,
                look.watch { it.clipboardChipBackground },
                fallback = look.watch { it.accent },
                supportsAlpha = true,
                info = stringResource(R.string.theme_clip_chip_background_body),
                onChange = { update { t -> t.copy(clipboardChipBackground = it) } },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_clip_chip_text_title,
                look.watch { it.clipboardChipText },
                fallback = look.watch { it.suggestionText ?: it.keyText },
                onChange = { update { t -> t.copy(clipboardChipText = it) } },
            )
        }
        // The pin and delete circles on a clip's card (Telegram 17037).
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_card_button_title,
                look.watch { it.cardButtonBackground },
                fallback = look.watch { it.keyBackground },
                supportsAlpha = true,
                info = stringResource(R.string.theme_card_button_body),
                onChange = { update { t -> t.copy(cardButtonBackground = it) } },
            )
        }
        item(level = SettingLevel.ADVANCED) {
            NullableColorRow(
                R.string.theme_card_button_icon_title,
                look.watch { it.cardButtonIcon },
                fallback = look.watch { it.secondaryText ?: it.suggestionText ?: it.keyText },
                onChange = { update { t -> t.copy(cardButtonIcon = it) } },
            )
        }
    }

    SettingsGroup(
        stringResource(R.string.theme_chips_section_title),
        foldKey = "theme/chips",
        info = stringResource(R.string.theme_chips_section_body),
        level = SettingLevel.ADVANCED,
    ) {
        item {
            NullableColorRow(
                R.string.theme_chip_text_title,
                look.watch { it.chipText }, fallback = look.watch { it.modifierKeyText ?: it.keyText },
                onChange = { update { t -> t.copy(chipText = it) } },
            )
        }
        item {
            NullableColorRow(
                R.string.theme_chip_active_title,
                look.watch { it.chipActiveBackground },
                fallback = look.watch { it.toolCircleActiveBackground ?: it.effectivePressed() },
                supportsAlpha = true,
                onChange = { update { t -> t.copy(chipActiveBackground = it) } },
            )
        }
        item {
            NullableColorRow(
                R.string.theme_chip_active_text_title,
                look.watch { it.chipActiveText }, fallback = look.watch { it.accent },
                onChange = { update { t -> t.copy(chipActiveText = it) } },
            )
        }
        item {
            NullableColorRow(
                R.string.theme_chip_border_title,
                look.watch { it.chipBorderColor }, fallback = look.watch { it.accent },
                onChange = { update { t -> t.copy(chipBorderColor = it) } },
            )
        }
        if (hasChipBorder) {
            item {
                SliderRow(
                    R.string.theme_border_width_title,
                    value = look.watch { it.chipBorderWidthDp },
                    range = 0f..3f,
                    display = { "%.1f dp".format(it) },
                ) { update { t -> t.copy(chipBorderWidthDp = (it * 10).toInt() / 10f) } }
            }
        }
        item {
            SliderRow(
                R.string.theme_card_elevation_title,
                value = look.watch { it.cardElevationDp },
                range = 0f..MAX_ELEVATION_DP,
                display = { "%.1f dp".format(it) },
            ) { update { t -> t.copy(cardElevationDp = (it * 10).toInt() / 10f) } }
        }
        item {
            val chipShape = look.watch { keyShapeKindOrNull(it.chipShape) ?: KeyShapeKind.ROUNDED }
            WmRow(
                title = stringResource(R.string.theme_chip_shape_title),
                icon = SettingsRowIcons[R.string.theme_chip_shape_title],
                subtitle = keyShapeName(chipShape),
                trailing = {
                    KeyShapeSwatch(
                        kind = chipShape,
                        radiusDp = look.watch { it.chipCornerRadiusDp ?: DefaultChipRadiusDp },
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                onClick = { chipShapePickerOpen = true },
            )
        }
        if (chipRadiusShown) {
            item {
                SliderRow(
                    R.string.theme_chip_radius_title,
                    value = look.watch { it.chipCornerRadiusDp ?: DefaultChipRadiusDp }.toFloat(),
                    range = 0f..24f,
                    display = { "${it.toInt()} dp" },
                ) { update { t -> t.copy(chipCornerRadiusDp = it.toInt()) } }
            }
        }
        item {
            // The panel cards and search bars, under the same safety rule as
            // the menu shape: derived from the chip shape unless named.
            val cardShape = look.watch { keyShapeKindOrNull(it.cardShape) }
            val effective = cardShape ?: safeContainerKind(
                look.watch { keyShapeKindOrNull(it.chipShape) ?: KeyShapeKind.ROUNDED },
            )
            WmRow(
                title = stringResource(R.string.theme_card_shape_title),
                icon = SettingsRowIcons[R.string.theme_card_shape_title],
                subtitle = if (cardShape == null) {
                    stringResource(
                        R.string.theme_shape_auto_safe_value,
                        keyShapeName(effective),
                    )
                } else {
                    keyShapeName(cardShape)
                },
                trailing = {
                    KeyShapeSwatch(
                        kind = effective,
                        radiusDp = look.watch { it.chipCornerRadiusDp ?: DefaultChipRadiusDp },
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                onClick = { cardShapePickerOpen = true },
            )
        }
    }

    // Decides which rows the group holds; each row reads its own radius.
    val hasCustomRadii = look.watch { it.keyCornerRadiusDp != null }
    val sameAsLettersLabel = stringResource(R.string.theme_radius_same_as_letters)
    SettingsGroup(stringResource(R.string.theme_corners_section_title), foldKey = "theme/corners") {
        item(level = SettingLevel.STANDARD) {
            ToggleSetting(
                R.string.theme_custom_radii_title,
                stringResource(R.string.theme_custom_radii_subtitle),
                checked = hasCustomRadii,
                info = stringResource(R.string.theme_custom_radii_info),
            ) { enable ->
                val current = settings.value
                update { t ->
                    // Radii only. The popup and tool shapes live with their own
                    // colours now, and a theme that has picked one keeps it
                    // whether or not it also carries its own radii.
                    if (enable) {
                        t.copy(
                            keyCornerRadiusDp = current.keyCornerRadiusDp,
                            popupCornerRadiusDp = current.popup.cornerRadiusDp,
                            toolCircleRadiusDp = current.toolCircleRadiusDp,
                        )
                    } else {
                        t.copy(
                            keyCornerRadiusDp = null,
                            modifierKeyCornerRadiusDp = null,
                            actionKeyCornerRadiusDp = null,
                            popupCornerRadiusDp = null,
                            toolCircleRadiusDp = null,
                        )
                    }
                }
            }
        }
        item(visible = hasCustomRadii, level = SettingLevel.ADVANCED) {
            SliderRow(
                R.string.theme_key_radius_title,
                value = look.watch { it.keyCornerRadiusDp ?: 8 }.toFloat(),
                range = 0f..28f,
                display = { "${it.toInt()} dp" },
            ) { update { t -> t.copy(keyCornerRadiusDp = it.toInt()) } }
        }
        // Gap list item 29: function and action keys may round apart from the
        // letters. The slider's bottom stop is "same as the letters" (null).
        item(visible = hasCustomRadii, level = SettingLevel.ADVANCED) {
            SliderRow(
                R.string.theme_modifier_key_radius_title,
                value = look.watch { it.modifierKeyCornerRadiusDp ?: -1 }.toFloat(),
                range = -1f..28f,
                display = { if (it < 0f) sameAsLettersLabel else "${it.toInt()} dp" },
            ) { update { t -> t.copy(modifierKeyCornerRadiusDp = it.toInt().takeIf { r -> r >= 0 }) } }
        }
        item(visible = hasCustomRadii, level = SettingLevel.ADVANCED) {
            SliderRow(
                R.string.theme_action_key_radius_title,
                value = look.watch { it.actionKeyCornerRadiusDp ?: -1 }.toFloat(),
                range = -1f..28f,
                display = { if (it < 0f) sameAsLettersLabel else "${it.toInt()} dp" },
            ) { update { t -> t.copy(actionKeyCornerRadiusDp = it.toInt().takeIf { r -> r >= 0 }) } }
        }
        item(visible = hasCustomRadii, level = SettingLevel.ADVANCED) {
            SliderRow(
                R.string.theme_popup_radius_title,
                value = look.watchWith { s, t -> t.popupCornerRadiusDp ?: s.popup.cornerRadiusDp }.toFloat(),
                range = 0f..40f,
                display = { "${it.toInt()} dp" },
            ) { update { t -> t.copy(popupCornerRadiusDp = it.toInt()) } }
        }
        item(visible = hasCustomRadii, level = SettingLevel.ADVANCED) {
            SliderRow(
                R.string.theme_tool_circle_radius_title,
                value = look.watch { it.toolCircleRadiusDp ?: 20 }.toFloat(),
                range = 0f..20f,
                display = { if (it.toInt() == 0) offLabel else "${it.toInt()} dp" },
            ) { update { t -> t.copy(toolCircleRadiusDp = it.toInt()) } }
        }
    }

    // The toolbar-height field doubles as the group's on/off sentinel: the
    // switch always seeds or clears all ten fields together, so any one of
    // them being set means the group is on.
    val hasLayoutOverrides = look.watch { it.toolbarHeightDp != null }
    SettingsGroup(
        stringResource(R.string.theme_layout_section_title),
        foldKey = "theme/layout",
        info = stringResource(R.string.theme_layout_section_body),
        level = SettingLevel.ADVANCED,
    ) {
        item {
            ToggleSetting(
                R.string.theme_custom_layout_title,
                stringResource(R.string.theme_custom_layout_subtitle),
                checked = hasLayoutOverrides,
                info = stringResource(R.string.theme_custom_layout_info),
            ) { enable ->
                val current = settings.value
                update { t ->
                    if (enable) {
                        t.copy(
                            toolWidthDp = current.toolbarBehavior.toolWidthDp,
                            toolbarHeightDp = current.toolbarHeightDp,
                            // Both styles' heights, not the one the setting is
                            // in: a single seed handed the floating height to
                            // the on-key bubble the moment the style flipped
                            // (#87).
                            popupHeightDp = current.popup.onKeyHeightDp,
                            popupFloatingHeightDp = current.popup.floatingHeightDp,
                            keyHeightDp = current.keyHeightDp,
                            numberRowHeightDp = if (current.layoutBehavior.numberRowFollowsKeys) {
                                0
                            } else {
                                current.numberRowHeightDp
                            },
                            keyGapScale = current.keyGapScale,
                            sidePadScale = current.layoutBehavior.sidePadLeftScale
                                .takeIf { it == current.layoutBehavior.sidePadRightScale },
                            sidePadLeftScale = current.layoutBehavior.sidePadLeftScale,
                            sidePadRightScale = current.layoutBehavior.sidePadRightScale,
                            fontScale = current.fontScale,
                            boldKeyLabels = current.accessibility.boldLabels,
                            hintFontScale = current.layoutBehavior.hintFontScale,
                            gestureTrailWidthDp = current.gesture.trailWidthDp,
                            gestureTrailOpacity = current.gesture.trailOpacity,
                        )
                    } else {
                        t.copy(
                            toolWidthDp = null,
                            toolbarHeightDp = null,
                            popupHeightDp = null,
                            popupFloatingHeightDp = null,
                            keyHeightDp = null,
                            numberRowHeightDp = null,
                            keyGapScale = null,
                            sidePadScale = null,
                            sidePadLeftScale = null,
                            sidePadRightScale = null,
                            fontScale = null,
                            boldKeyLabels = null,
                            hintFontScale = null,
                            gestureTrailWidthDp = null,
                            gestureTrailOpacity = null,
                        )
                    }
                }
            }
        }
        if (hasLayoutOverrides) {
            item {
                SliderRow(
                    R.string.theme_tool_width_title,
                    value = look.watch { it.toolWidthDp ?: 38 }.toFloat(),
                    range = 38f..64f,
                    display = { "${it.toInt()} dp" },
                ) { update { t -> t.copy(toolWidthDp = it.toInt()) } }
            }
            item {
                SliderRow(
                    R.string.theme_toolbar_height_title,
                    value = look.watch { it.toolbarHeightDp ?: 44 }.toFloat(),
                    range = 24f..80f,
                    display = { "${it.toInt()} dp" },
                ) { update { t -> t.copy(toolbarHeightDp = it.toInt()) } }
            }
            if (popupsOn) item {
                // The height of the style in force for this theme — its own
                // placement, else the global one — the way the global slider
                // shows one style's value at a time. Each style keeps its own
                // field, so a height dialled in while the bubble floated is
                // never what the on-key bubble is drawn at (#87).
                val onKey = look.watchWith { s, t -> popupOnKeyOrNull(t.popupPlacement) ?: s.popup.onKey }
                val height = look.watchWith { s, t ->
                    (if (onKey) t.popupHeightDp else t.popupFloatingHeightDp) ?: s.popup.heightFor(onKey)
                }
                SliderRow(
                    R.string.theme_popup_height_title,
                    value = height.toFloat(),
                    range = 32f..160f,
                    display = { "${it.toInt()} dp" },
                ) { value ->
                    update { t ->
                        if (onKey) {
                            t.copy(popupHeightDp = value.toInt())
                        } else {
                            t.copy(popupFloatingHeightDp = value.toInt())
                        }
                    }
                }
            }
            item {
                SliderRow(
                    R.string.theme_key_height_title,
                    value = look.watch { it.keyHeightDp ?: 48 }.toFloat(),
                    range = SettingsRepository.KEY_HEIGHT_MIN_DP.toFloat()..SettingsRepository.KEY_HEIGHT_MAX_DP.toFloat(),
                    display = { "${it.toInt()} dp" },
                ) { update { t -> t.copy(keyHeightDp = it.toInt()) } }
            }
            item {
                // The number row's own height for this theme (#1376), with
                // "Same as keys" at the leftmost stop as in Size and position.
                val sameAsKeys = stringResource(R.string.layout_number_row_follow_keys_label)
                val followStop = (SettingsRepository.KEY_HEIGHT_MIN_DP - 1).toFloat()
                SliderRow(
                    R.string.theme_number_row_height_title,
                    value = look.watchWith { s, t ->
                        when (val own = t.numberRowHeightDp) {
                            0 -> followStop
                            null -> if (s.layoutBehavior.numberRowFollowsKeys) followStop else s.numberRowHeightDp.toFloat()
                            else -> own.toFloat()
                        }
                    },
                    range = followStop..SettingsRepository.KEY_HEIGHT_MAX_DP.toFloat(),
                    display = { if (it < SettingsRepository.KEY_HEIGHT_MIN_DP) sameAsKeys else "${it.toInt()} dp" },
                ) { value ->
                    update { t ->
                        t.copy(numberRowHeightDp = if (value < SettingsRepository.KEY_HEIGHT_MIN_DP) 0 else value.toInt())
                    }
                }
            }
            item {
                SliderRow(
                    R.string.theme_key_gap_title,
                    value = look.watch { it.keyGapScale ?: 1f },
                    range = 0f..2f,
                    display = { "%.2f×".format(it) },
                ) { update { t -> t.copy(keyGapScale = (it * 20).toInt() / 20f) } }
            }
            item {
                SliderRow(
                    R.string.theme_side_padding_left_title,
                    value = look.watch { it.sidePadLeftScale ?: it.sidePadScale ?: 0f },
                    range = SidePadScaleRange,
                    display = { "${(it * 100).toInt()} %" },
                ) { update { t -> t.withSidePad(left = (it * 100).toInt() / 100f) } }
            }
            item {
                SliderRow(
                    R.string.theme_side_padding_right_title,
                    value = look.watch { it.sidePadRightScale ?: it.sidePadScale ?: 0f },
                    range = SidePadScaleRange,
                    display = { "${(it * 100).toInt()} %" },
                ) { update { t -> t.withSidePad(right = (it * 100).toInt() / 100f) } }
            }
            item {
                SliderRow(
                    R.string.theme_font_scale_title,
                    value = look.watch { it.fontScale ?: 1f },
                    range = 0.7f..1.5f,
                    display = { "%.2f×".format(it) },
                ) { update { t -> t.copy(fontScale = (it * 100).roundToInt() / 100f) } }
            }
            item {
                ToggleSetting(
                    R.string.theme_bold_labels_title,
                    subtitle = null,
                    checked = look.watch { it.boldKeyLabels ?: false },
                    info = stringResource(R.string.theme_bold_labels_info),
                ) { bold -> update { t -> t.copy(boldKeyLabels = bold) } }
            }
            item {
                SliderRow(
                    R.string.theme_hint_scale_title,
                    value = look.watch { it.hintFontScale ?: 1f },
                    // The same ×3 ceiling as the Appearance slider (#970).
                    range = 0.5f..3f,
                    display = { "%.2f×".format(it) },
                ) { update { t -> t.copy(hintFontScale = (it * 100).roundToInt() / 100f) } }
            }
            item {
                SliderRow(
                    R.string.theme_trail_width_title,
                    value = look.watch { it.gestureTrailWidthDp ?: 10f },
                    range = 2f..24f,
                    display = { "${it.toInt()} dp" },
                ) { update { t -> t.copy(gestureTrailWidthDp = it.toInt().toFloat()) } }
            }
            item {
                SliderRow(
                    R.string.theme_trail_opacity_title,
                    value = look.watch { it.gestureTrailOpacity ?: 0.55f },
                    range = 0.1f..1f,
                    display = { "${(it * 100).toInt()} %" },
                ) { update { t -> t.copy(gestureTrailOpacity = (it * 100).toInt() / 100f) } }
            }
        }
    }

    // Reduce motion zeroes the animation phase and the burst count outright,
    // so neither section can change anything the board draws.
    SettingsGroup(
        stringResource(R.string.theme_animation_section_title),
        foldKey = "theme/animation",
        info = stringResource(R.string.theme_animation_section_body),
    ) {
        dependsOn(!reduceMotion) {
            item {
                ChoiceControl(
                    options = ThemeAnimation.entries.map { anim ->
                        anim to when (anim) {
                            ThemeAnimation.NONE -> stringResource(CommonR.string.common_none)
                            ThemeAnimation.FLOW -> stringResource(R.string.theme_animation_flow_label)
                            ThemeAnimation.HUE_CYCLE ->
                                stringResource(R.string.theme_animation_hue_cycle_label)
                        }
                    },
                    selected = look.watch { it.animation },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    detail = { anim -> ChoiceDetail(stringResource(themeAnimationDescRes(anim))) },
                ) { anim -> update { t -> t.copy(animation = anim) } }
            }
            item(visible = themeAnimates, level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_animation_speed_title,
                    value = look.watch { it.animationSpeed },
                    range = 0.25f..3f,
                    display = { "%.2f×".format(it) },
                ) { update { t -> t.copy(animationSpeed = (it * 20).toInt() / 20f) } }
            }
        }
    }

    val effectImagePicker = rememberLauncherForActivityResult(
        PickPicture()
    ) { uri ->
        if (uri != null) {
            val (family, theme) = look.now() ?: return@rememberLauncherForActivityResult
            scope.launch(Dispatchers.IO) {
                runCancellable {
                    val path = importEffectImage(context, theme.id, uri)
                    if (path != null) {
                        repository.upsertCustomTheme(
                            family.replacingMember(theme.id) {
                                theme.copy(
                                    keyEffectImages =
                                        (theme.keyEffectImages + path).take(MAX_EFFECT_IMAGES),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
    val effectImagesNote = stringResource(R.string.theme_effect_images_body)
        .takeIf { effectKind == KeyEffectKind.CUSTOM_IMAGE }
    SettingsGroup(
        stringResource(R.string.theme_effect_section_title),
        foldKey = "theme/effect",
        info = listOfNotNull(stringResource(R.string.theme_effect_section_body), effectImagesNote)
            .joinToString("\n\n"),
    ) {
        dependsOn(!reduceMotion) {
            item {
                val current = effectKind
                ChoiceControl(
                    options = listOf<KeyEffectKind?>(null).plus(KeyEffectKind.entries).map { kind ->
                        kind to when (kind) {
                            null -> stringResource(CommonR.string.common_none)
                            KeyEffectKind.STARS -> stringResource(R.string.theme_effect_stars_label)
                            KeyEffectKind.HEARTS -> stringResource(R.string.theme_effect_hearts_label)
                            KeyEffectKind.SPARKLE ->
                                stringResource(R.string.theme_effect_sparkle_label)
                            KeyEffectKind.CONFETTI ->
                                stringResource(R.string.theme_effect_confetti_label)
                            KeyEffectKind.EMOJI -> stringResource(R.string.theme_effect_emoji_label)
                            KeyEffectKind.CUSTOM_IMAGE ->
                                stringResource(R.string.theme_effect_images_label)
                        }
                    },
                    selected = current,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) { kind -> update { t -> t.copy(keyEffect = kind?.name) } }
            }
            item(visible = effectKind == KeyEffectKind.EMOJI) {
                // Local state is the source of truth while typing: a field
                // bound straight to the async theme write scrambles input when
                // the DataStore emission echoes back mid-edit.
                val storedParam = look.watch { it.keyEffectParam }
                var emojiParam by remember(lookId, history.restores) {
                    mutableStateOf(storedParam.orEmpty())
                }
                OutlinedTextField(
                    value = emojiParam,
                    onValueChange = { text ->
                        val clipped = text.take(16)
                        emojiParam = clipped
                        update { t -> t.copy(keyEffectParam = clipped) }
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.theme_effect_emoji_field_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (effectKind == KeyEffectKind.CUSTOM_IMAGE) {
                effectImages.forEachIndexed { index, path ->
                    item(key = path) {
                        WmRow(
                            title = stringResource(
                                R.string.theme_effect_image_item_label,
                                index + 1,
                            ),
                            leading = { ImageThumb(path) },
                            swipeActions = listOf(
                                deleteSwipeAction(stringResource(CommonR.string.common_remove)) {
                                    update { t ->
                                        t.copy(keyEffectImages = t.keyEffectImages.filterIndexed { i, _ -> i != index })
                                    }
                                },
                            ),
                            trailing = {
                                IconButton(
                                    onClick = {
                                        update { t ->
                                            t.copy(
                                                keyEffectImages =
                                                    t.keyEffectImages.filterIndexed { i, _ ->
                                                        i != index
                                                    },
                                            )
                                        }
                                    },
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription =
                                            stringResource(CommonR.string.common_remove),
                                    )
                                }
                            },
                        )
                    }
                }
                item(visible = effectImages.size < MAX_EFFECT_IMAGES, waitsOnSetting = false) {
                    OutlinedButton(
                        onClick = {
                            effectImagePicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                                ),
                            )
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { Text(stringResource(R.string.theme_effect_image_add_action)) }
                }
            }
            if (effectKind != null) {
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_effect_intensity_title,
                        value = look.watch { it.keyEffectIntensity },
                        range = 0.4f..2.4f,
                        display = { "%.1f×".format(it) },
                    ) { update { t -> t.copy(keyEffectIntensity = (it * 10).toInt() / 10f) } }
                }
                item(level = SettingLevel.STANDARD) {
                    val mode = look.watch { keyEffectColorMode(it.keyEffectColor) }
                    val keyText = look.watch { it.keyText }
                    val accent = look.watch { it.accent }
                    val trail = look.watch { it.gestureTrailColor ?: it.accent }
                    val customColour = look.watch { it.keyEffectCustomColor ?: it.accent }
                    // A swatch per option, since every one of these is a colour and
                    // the words for them ("Trail", "Accent") name where the colour
                    // comes from rather than what it looks like on this theme.
                    val colourDetail = mapOf(
                        KeyEffectColorMode.NATURAL to
                            ChoiceDetail(stringResource(R.string.theme_effect_color_natural_desc)),
                        KeyEffectColorMode.KEY_TEXT to
                            ChoiceDetail(stringResource(R.string.theme_effect_color_key_text_desc)) {
                                Swatch(keyText)
                            },
                        KeyEffectColorMode.ACCENT to
                            ChoiceDetail(stringResource(R.string.theme_effect_color_accent_desc)) {
                                Swatch(accent)
                            },
                        KeyEffectColorMode.GESTURE_TRAIL to
                            ChoiceDetail(stringResource(R.string.theme_effect_color_trail_desc)) {
                                Swatch(trail)
                            },
                        KeyEffectColorMode.CUSTOM to
                            ChoiceDetail(stringResource(R.string.theme_effect_color_custom_desc)) {
                                Swatch(customColour)
                            },
                        KeyEffectColorMode.RANDOM to
                            ChoiceDetail(stringResource(R.string.theme_effect_color_random_desc)),
                    )
                    ChoiceSetting(
                        title = R.string.theme_effect_color_title,
                        info = stringResource(R.string.theme_effect_color_body),
                        detail = { colourDetail[it] },
                        options = KeyEffectColorMode.entries.map { option ->
                            option to when (option) {
                                KeyEffectColorMode.NATURAL ->
                                    stringResource(R.string.theme_effect_color_natural_label)
                                KeyEffectColorMode.KEY_TEXT ->
                                    stringResource(R.string.theme_effect_color_key_text_label)
                                KeyEffectColorMode.ACCENT ->
                                    stringResource(R.string.theme_effect_color_accent_label)
                                KeyEffectColorMode.GESTURE_TRAIL ->
                                    stringResource(R.string.theme_effect_color_trail_label)
                                KeyEffectColorMode.CUSTOM ->
                                    stringResource(R.string.theme_effect_color_custom_label)
                                KeyEffectColorMode.RANDOM ->
                                    stringResource(R.string.theme_effect_color_random_label)
                            }
                        },
                        selected = mode,
                    ) { picked -> update { t -> t.copy(keyEffectColor = picked.name) } }
                }
                item(visible = effectColourCustom, level = SettingLevel.ADVANCED) {
                    NullableColorRow(
                        R.string.theme_effect_color_custom_label,
                        look.watch { it.keyEffectCustomColor }, fallback = look.watch { it.accent },
                        onChange = { update { t -> t.copy(keyEffectCustomColor = it) } },
                    )
                }
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_effect_size_title,
                        value = look.watch { it.keyEffectSize },
                        range = EFFECT_SIZE_RANGE,
                        display = { "%.1f×".format(it) },
                    ) { update { t -> t.copy(keyEffectSize = (it * 10).toInt() / 10f) } }
                }
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_effect_speed_title,
                        value = look.watch { it.keyEffectSpeed },
                        range = EFFECT_SPEED_RANGE,
                        display = { "%.1f×".format(it) },
                    ) { update { t -> t.copy(keyEffectSpeed = (it * 10).toInt() / 10f) } }
                }
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_effect_spread_title,
                        value = look.watch { it.keyEffectSpread },
                        range = EFFECT_SPREAD_RANGE,
                        display = { "%d%%".format((it * 100).roundToInt()) },
                    ) { update { t -> t.copy(keyEffectSpread = (it * 20).toInt() / 20f) } }
                }
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_effect_gravity_title,
                        value = look.watch { it.keyEffectGravity },
                        range = EFFECT_GRAVITY_RANGE,
                        display = { "%.1f×".format(it) },
                        info = stringResource(R.string.theme_effect_gravity_body),
                    ) { update { t -> t.copy(keyEffectGravity = (it * 10).toInt() / 10f) } }
                }
                item(level = SettingLevel.ADVANCED) {
                    SliderRow(
                        R.string.theme_effect_duration_title,
                        value = look.watch { it.keyEffectDurationMs }.toFloat(),
                        range = EFFECT_DURATION_RANGE.first.toFloat()..
                            EFFECT_DURATION_RANGE.last.toFloat(),
                        display = { "%d ms".format(it.roundToInt()) },
                    ) { ms ->
                        update { t -> t.copy(keyEffectDurationMs = (ms / 50).roundToInt() * 50) }
                    }
                }
            }
        }
    }

    // ---- what the keys are made of, what moves behind them, how they light ----
    val materialSpec = look.watch { it.keyMaterial }
    val material = materialSpec?.let(::resolveMaterial)
    fun updateMaterial(change: (KeyMaterialSpec) -> KeyMaterialSpec) =
        update { t -> t.copy(keyMaterial = change(t.keyMaterial ?: KeyMaterialSpec())) }
    SettingsGroup(
        stringResource(R.string.theme_material_section_title),
        foldKey = "theme/material",
        info = stringResource(R.string.theme_material_section_body),
    ) {
        item {
            ChoiceSetting(
                title = R.string.theme_material_title,
                options = listOf<KeyMaterialKind?>(null).plus(KeyMaterialKind.entries).map { kind ->
                    kind to if (kind == null) stringResource(CommonR.string.common_none) else stringResource(materialKindLabel(kind))
                },
                selected = materialSpec?.kind?.let(::keyMaterialKindOrNull),
                info = stringResource(R.string.theme_material_info),
            ) { kind ->
                // A new preset starts clean: the fine-tuning belonged to the old one.
                update { t -> t.copy(keyMaterial = kind?.let { KeyMaterialSpec(kind = it.name) }) }
            }
        }
        if (material != null) {
            item {
                SliderRow(
                    R.string.theme_material_bevel_title,
                    value = material.bevelDp,
                    range = MATERIAL_BEVEL_RANGE,
                    display = { "%.1f dp".format(it) },
                ) { v -> updateMaterial { it.copy(bevelDp = (v * 2).roundToInt() / 2f) } }
            }
            item(level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_material_inset_title,
                    value = material.topInsetDp,
                    range = MATERIAL_INSET_RANGE,
                    display = { "%.1f dp".format(it) },
                ) { v -> updateMaterial { it.copy(topInsetDp = (v * 2).roundToInt() / 2f) } }
            }
            item(level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_material_skirt_title,
                    value = material.skirtShade,
                    range = MATERIAL_SKIRT_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateMaterial { it.copy(skirtShade = (v * 20).roundToInt() / 20f) } }
            }
            item {
                SliderRow(
                    R.string.theme_material_gloss_title,
                    value = material.gloss,
                    range = MATERIAL_GLOSS_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateMaterial { it.copy(gloss = (v * 20).roundToInt() / 20f) } }
            }
            item(level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_material_light_title,
                    value = material.lightAngleDeg,
                    range = MATERIAL_LIGHT_RANGE,
                    display = { "%d°".format(it.roundToInt()) },
                ) { v -> updateMaterial { it.copy(lightAngleDeg = (v / 5).roundToInt() * 5f) } }
            }
            item {
                ChoiceSetting(
                    title = R.string.theme_material_texture_title,
                    options = MaterialTexture.entries.map { it to stringResource(materialTextureLabel(it)) },
                    selected = material.texture,
                    info = stringResource(R.string.theme_material_texture_info),
                ) { picked -> updateMaterial { it.copy(texture = picked.name) } }
            }
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_material_texture_opacity_title,
                    value = material.textureOpacity,
                    range = MATERIAL_TEXTURE_OPACITY_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateMaterial { it.copy(textureOpacity = (v * 20).roundToInt() / 20f) } }
            }
            item {
                ChoiceSetting(
                    title = R.string.theme_material_edge_title,
                    options = MaterialEdge.entries.map { it to stringResource(materialEdgeLabel(it)) },
                    selected = material.edge,
                    info = stringResource(R.string.theme_material_edge_info),
                ) { picked -> updateMaterial { it.copy(edge = picked.name) } }
            }
            item(level = SettingLevel.STANDARD) {
                NullableColorRow(
                    R.string.theme_material_edge_color_title,
                    materialSpec?.edgeColor, fallback = look.watch { it.accent },
                    supportsAlpha = true,
                    onChange = { c -> updateMaterial { it.copy(edgeColor = c) } },
                )
            }
            item(level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_material_edge_width_title,
                    value = material.edgeWidthDp,
                    range = MATERIAL_EDGE_WIDTH_RANGE,
                    display = { "%.1f dp".format(it) },
                ) { v -> updateMaterial { it.copy(edgeWidthDp = (v * 10).roundToInt() / 10f) } }
            }
            item {
                ChoiceSetting(
                    title = R.string.theme_material_label_title,
                    options = MaterialLabel.entries.map { it to stringResource(materialLabelLabel(it)) },
                    selected = material.label,
                    info = stringResource(R.string.theme_material_label_info),
                ) { picked -> updateMaterial { it.copy(label = picked.name) } }
            }
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_material_iridescence_title,
                    value = material.iridescence,
                    range = MATERIAL_IRIDESCENCE_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateMaterial { it.copy(iridescence = (v * 20).roundToInt() / 20f) } }
            }
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_material_soft_shadow_title,
                    value = material.softShadow,
                    range = MATERIAL_SOFT_SHADOW_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateMaterial { it.copy(softShadow = (v * 20).roundToInt() / 20f) } }
            }
        }
    }

    // Reduce motion stills the moving background and switches key lighting
    // and touch bloom off, which reads as "these settings do nothing" unless
    // the editor says so where they are (#1129). The phone's own Remove
    // animations does the same on the keyboard, though not in this preview.
    // Either way the theme's effects can be let through it, which is the
    // second way out the note offers; once they are, it has nothing to say.
    val anyMotion = look.watch {
        it.boardEffect != null || it.keyLighting != null || it.touchBloom != null || it.fontMotions.isNotEmpty() ||
            it.glideTrail?.let { g -> g.sparkles != null || g.liftBurst || g.ring != null || g.flow > 0f } == true
    }
    val motionHeld = settings.watch { it.reduceMotion }
    val effectsLetThrough = settings.watch { it.accessibility.themeEffectsWithReduceMotion }
    val systemStill = remember { SystemMotion.animationsOff(context) }
    if (anyMotion && (motionHeld || systemStill) && !effectsLetThrough) {
        MotionHeldNote(
            bySystem = !motionHeld,
            onTurnOff = { scope.launch { repository.setReduceMotion(false) } },
            onPlayAnyway = { scope.launch { repository.setThemeEffectsWithReduceMotion(true) } },
        )
    }
    // The background picture cut across the keys (#1396): a look of its own,
    // beside the key material, rather than a row under the background image
    // where nobody styling their keys went looking. Its own composable, so
    // this one's frame stays inside its dex budget.
    KeyCapsArtGroup(look, settings, pictures, edits)

    // The picker tiles play each effect in the theme's own colours, and hold
    // still while motion is held, as the keyboard would.
    val swatchColors = look.watch { SwatchColors(it.boardBackground, it.keyBackground, it.keyText, it.accent) }
    val swatchesMove = !motionHeld && !systemStill

    val boardEffect = look.watch { it.boardEffect }
    fun updateBoardEffect(change: (BoardEffectSpec) -> BoardEffectSpec) =
        update { t -> t.boardEffect?.let { t.copy(boardEffect = change(it)) } ?: t }
    SettingsGroup(
        stringResource(R.string.theme_board_effect_section_title),
        foldKey = "theme/board_effect",
        info = stringResource(R.string.theme_board_effect_section_body),
    ) {
        item {
            ChoiceSetting(
                title = R.string.theme_board_effect_title,
                options = listOf<BoardEffectKind?>(null).plus(BoardEffectKind.entries).map { kind ->
                    kind to if (kind == null) stringResource(CommonR.string.common_none) else stringResource(boardEffectLabel(kind))
                },
                selected = boardEffect?.kind?.let(::boardEffectKindOrNull),
                info = stringResource(R.string.theme_board_effect_kind_body),
                detail = { kind ->
                    kind?.let {
                        ChoiceDetail(leading = { BoardEffectPickerTile(it, boardEffect, swatchColors, swatchesMove) })
                    }
                },
            ) { kind ->
                update { t ->
                    t.copy(
                        boardEffect = kind?.let {
                            // Keeps the colours and the feel when only the kind changes.
                            t.boardEffect?.copy(kind = it.name) ?: BoardEffectSpec(kind = it.name)
                        },
                    )
                }
            }
        }
        if (boardEffect != null) {
            item {
                SliderRow(
                    R.string.theme_board_effect_density_title,
                    value = boardEffect.density,
                    range = BOARD_EFFECT_DENSITY_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateBoardEffect { it.copy(density = (v * 20).roundToInt() / 20f) } }
            }
            item {
                SliderRow(
                    R.string.theme_board_effect_speed_title,
                    value = boardEffect.speed,
                    range = BOARD_EFFECT_SPEED_RANGE,
                    display = { "%.1f×".format(it) },
                ) { v -> updateBoardEffect { it.copy(speed = (v * 10).roundToInt() / 10f) } }
            }
            item {
                SliderRow(
                    R.string.theme_board_effect_intensity_title,
                    value = boardEffect.intensity,
                    range = BOARD_EFFECT_INTENSITY_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateBoardEffect { it.copy(intensity = (v * 20).roundToInt() / 20f) } }
            }
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_board_effect_scale_title,
                    value = boardEffect.scale,
                    range = BOARD_EFFECT_SCALE_RANGE,
                    display = { "%.1f×".format(it) },
                ) { v -> updateBoardEffect { it.copy(scale = (v * 10).roundToInt() / 10f) } }
            }
            // A splash already answers every press; there is nothing for typing to speed up.
            val effectKind = boardEffectKindOrNull(boardEffect.kind)
            if (effectKind?.onPress != true) item {
                SliderRow(
                    R.string.theme_board_effect_reactive_title,
                    value = boardEffect.reactive,
                    range = BOARD_EFFECT_REACTIVE_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                    info = stringResource(R.string.theme_board_effect_reactive_body),
                ) { v -> updateBoardEffect { it.copy(reactive = (v * 20).roundToInt() / 20f) } }
            }
            if (effectKind?.onPress == true) {
                pressEffectRows(boardEffect, effectKind, swatchColors, swatchesMove) { updateBoardEffect(it) }
            }
            // Two colours always; a third and a fourth once the one before is set.
            for (slot in 0 until MAX_BOARD_EFFECT_COLORS) {
                if (slot >= 2 && slot > boardEffect.colors.size) continue
                item(level = SettingLevel.STANDARD) {
                    NullableColorRow(
                        BOARD_EFFECT_COLOR_TITLES[slot],
                        boardEffect.colors.getOrNull(slot),
                        fallback = look.watch { if (slot == 1) it.keyText else it.accent },
                        supportsAlpha = true,
                        onChange = { c ->
                            updateBoardEffect { spec ->
                                val colors = spec.colors.toMutableList()
                                if (c == null) {
                                    if (slot < colors.size) colors.removeAt(slot)
                                } else if (slot < colors.size) {
                                    colors[slot] = c
                                } else {
                                    colors += c
                                }
                                spec.copy(colors = colors.take(MAX_BOARD_EFFECT_COLORS))
                            }
                        },
                    )
                }
            }
            if (boardEffectKindOrNull(boardEffect.kind) == BoardEffectKind.ORBS) {
                item(level = SettingLevel.STANDARD) {
                    ToggleSetting(
                        title = R.string.theme_board_effect_orb_spots_title,
                        subtitle = null,
                        checked = boardEffect.orbSpots.isNotEmpty(),
                        info = stringResource(R.string.theme_board_effect_orb_spots_body),
                    ) { on ->
                        updateBoardEffect {
                            it.copy(orbSpots = if (on) defaultOrbSpots(maxOf(it.colors.size, 2)) else emptyList())
                        }
                    }
                }
                boardEffect.orbSpots.forEachIndexed { index, spot ->
                    fun setSpot(change: (OrbSpot) -> OrbSpot) = updateBoardEffect { spec ->
                        spec.copy(orbSpots = spec.orbSpots.mapIndexed { i, s -> if (i == index) change(s) else s })
                    }
                    item(level = SettingLevel.STANDARD) {
                        SliderRow(
                            stringResource(R.string.theme_board_effect_orb_x_title, index + 1),
                            value = spot.x,
                            range = ORB_SPOT_POSITION_RANGE,
                            display = { "%d%%".format((it * 100).roundToInt()) },
                        ) { v -> setSpot { it.copy(x = (v * 50).roundToInt() / 50f) } }
                    }
                    item(level = SettingLevel.STANDARD) {
                        SliderRow(
                            stringResource(R.string.theme_board_effect_orb_y_title, index + 1),
                            value = spot.y,
                            range = ORB_SPOT_POSITION_RANGE,
                            display = { "%d%%".format((it * 100).roundToInt()) },
                        ) { v -> setSpot { it.copy(y = (v * 50).roundToInt() / 50f) } }
                    }
                    item(level = SettingLevel.STANDARD) {
                        SliderRow(
                            stringResource(R.string.theme_board_effect_orb_size_title, index + 1),
                            value = spot.radius,
                            range = ORB_SPOT_RADIUS_RANGE,
                            display = { "%d%%".format((it * 100).roundToInt()) },
                        ) { v -> setSpot { it.copy(radius = (v * 50).roundToInt() / 50f) } }
                    }
                }
            }
        }
    }

    val lighting = look.watch { it.keyLighting }
    fun updateLighting(change: (KeyLightingSpec) -> KeyLightingSpec) =
        update { t -> t.keyLighting?.let { t.copy(keyLighting = change(it)) } ?: t }
    SettingsGroup(
        stringResource(R.string.theme_lighting_section_title),
        foldKey = "theme/lighting",
        info = stringResource(R.string.theme_lighting_section_body),
    ) {
        item {
            ChoiceSetting(
                title = R.string.theme_lighting_title,
                options = listOf<KeyLightingPattern?>(null).plus(KeyLightingPattern.entries).map { p ->
                    p to if (p == null) stringResource(CommonR.string.common_none) else stringResource(lightingPatternLabel(p))
                },
                selected = lighting?.pattern?.let(::keyLightingPatternOrNull),
                info = stringResource(R.string.theme_lighting_info),
            ) { p ->
                update { t ->
                    t.copy(keyLighting = p?.let { t.keyLighting?.copy(pattern = it.name) ?: KeyLightingSpec(pattern = it.name) })
                }
            }
        }
        if (lighting != null) {
            val pattern = keyLightingPatternOrNull(lighting.pattern)
            item {
                ChoiceSetting(
                    title = R.string.theme_lighting_target_title,
                    options = KeyLightingTarget.entries.map { it to stringResource(lightingTargetLabel(it)) },
                    selected = keyLightingTargetOrNull(lighting.target) ?: KeyLightingTarget.GLOW,
                    detail = { target ->
                        ChoiceDetail(
                            leading = { KeyLightPickerTile(lighting.copy(target = target.name), swatchColors, swatchesMove) },
                        )
                    },
                    info = stringResource(R.string.theme_lighting_target_info),
                ) { picked -> updateLighting { it.copy(target = picked.name) } }
            }
            val colorMode = keyLightingColorModeOrNull(lighting.colorMode) ?: KeyLightingColorMode.FIXED
            item {
                // The modes, then the ready palettes (#1930), then the user's own
                // set, which is only a choice to show while it is what the theme
                // has: it is made by changing a palette's colours below.
                val palette = LightingPalette.matching(lighting.palette)
                val selected = when {
                    colorMode != KeyLightingColorMode.PALETTE -> colorMode.name
                    palette != null -> LIGHTING_PALETTE_PREFIX + palette.name
                    else -> LIGHTING_OWN_COLOURS
                }
                val keys = KeyLightingColorMode.entries.filter { it != KeyLightingColorMode.PALETTE }.map { it.name } +
                    LightingPalette.entries.map { LIGHTING_PALETTE_PREFIX + it.name } +
                    listOfNotNull(LIGHTING_OWN_COLOURS.takeIf { selected == LIGHTING_OWN_COLOURS })
                ChoiceSetting(
                    title = R.string.theme_lighting_color_mode_title,
                    info = stringResource(R.string.theme_lighting_color_mode_body),
                    options = keys.map { key -> key to stringResource(lightingColorKeyLabel(key)) },
                    selected = selected,
                    detail = { key ->
                        ChoiceDetail(
                            leading = { KeyLightPickerTile(lightingForColorKey(lighting, key), swatchColors, swatchesMove) },
                        )
                    },
                ) { key ->
                    if (key != LIGHTING_OWN_COLOURS) updateLighting { lightingForColorKey(it, key) }
                }
            }
            // The palette's colours one by one (#1930): changing one makes the
            // set the user's own, clearing one takes it out.
            if (colorMode == KeyLightingColorMode.PALETTE) {
                lighting.palette.take(MAX_LIGHTING_COLORS).forEachIndexed { slot, colour ->
                    item {
                        NullableColorRow(
                            stringResource(R.string.theme_lighting_palette_color_title, slot + 1),
                            colour,
                            fallback = lighting.color ?: look.watch { it.accent },
                            onChange = { c ->
                                updateLighting { spec ->
                                    val colors = spec.palette.toMutableList()
                                    if (slot < colors.size) {
                                        if (c == null) colors.removeAt(slot) else colors[slot] = c
                                    }
                                    spec.copy(palette = colors)
                                }
                            },
                        )
                    }
                }
                item(visible = lighting.palette.size < MAX_LIGHTING_COLORS, waitsOnSetting = false) {
                    val accent = look.watch { it.accent }
                    OutlinedButton(
                        onClick = {
                            updateLighting { spec ->
                                spec.copy(palette = spec.palette + (spec.palette.lastOrNull() ?: spec.color ?: accent))
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { Text(stringResource(R.string.theme_lighting_add_color_action)) }
                }
            }
            item {
                NullableColorRow(
                    R.string.theme_lighting_color_title,
                    lighting.color, fallback = look.watch { it.accent },
                    onChange = { c -> updateLighting { it.copy(color = c) } },
                )
            }
            item {
                SliderRow(
                    R.string.theme_lighting_intensity_title,
                    value = lighting.intensity,
                    range = LIGHTING_INTENSITY_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateLighting { it.copy(intensity = (v * 20).roundToInt() / 20f) } }
            }
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_lighting_size_title,
                    value = lighting.sizeDp,
                    range = LIGHTING_SIZE_RANGE,
                    display = { "%d dp".format(it.roundToInt()) },
                ) { v -> updateLighting { it.copy(sizeDp = v.roundToInt().toFloat()) } }
            }
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_lighting_speed_title,
                    value = lighting.speed,
                    range = LIGHTING_SPEED_RANGE,
                    display = { "%.2f×".format(it) },
                ) { v -> updateLighting { it.copy(speed = (v * 20).roundToInt() / 20f) } }
            }
            item {
                SliderRow(
                    R.string.theme_lighting_hue_span_title,
                    value = lighting.hueSpanDeg,
                    range = LIGHTING_HUE_SPAN_RANGE,
                    display = { "%d°".format(it.roundToInt()) },
                    info = stringResource(R.string.theme_lighting_hue_span_body),
                ) { v -> updateLighting { it.copy(hueSpanDeg = (v / 15).roundToInt() * 15f) } }
            }
            if (pattern?.reactive == true) {
                item(level = SettingLevel.STANDARD) {
                    SliderRow(
                        R.string.theme_lighting_decay_title,
                        value = lighting.decayMs.toFloat(),
                        range = LIGHTING_DECAY_RANGE.first.toFloat()..LIGHTING_DECAY_RANGE.last.toFloat(),
                        display = { "%d ms".format(it.roundToInt()) },
                    ) { v -> updateLighting { it.copy(decayMs = (v / 20).roundToInt() * 20) } }
                }
            }
        }
    }

    ThemeGlideLookGroups(look, edits, swatchColors, swatchesMove)

    ThemeSkinFontSoundGroups(repository, settings, look, edits, scope, onNavigate)
    ThemeKeyIconsSection(
        themeId = lookId,
        keyIcons = look.watch { it.keyIcons },
        keyIconPack = look.watch { it.keyIconPack },
        onSet = { slot, path ->
            update { t ->
                t.copy(keyIcons = if (path == null) t.keyIcons - slot else t.keyIcons + (slot to path))
            }
        },
        onPack = { pack -> update { t -> t.copy(keyIconPack = pack) } },
    )
    Spacer(Modifier.height(24.dp))
}

// The groups below are [ThemeEditorContent]'s, each in a function of its own
// so that screen's frame stays inside its budget in app/dex-method-budget.txt:
// every local of a group held a register there for the whole screen. Each
// reads and writes the look itself, as [KeyCapsArtGroup] does, so its call
// builds no lambda.

/** Frosted glass: the board as a pane over the app or the wallpaper. */
@Composable
private fun ThemeGlassGroup(look: OpenLook, edits: ThemeEdits) {
    val context = LocalContext.current
    fun update(transform: (ThemeSpec) -> ThemeSpec) =
        edits.add { family -> family.replacingMember(look.id, transform) }
    val hasImage = look.watch { it.backgroundImage != null }
    val offLabel = stringResource(CommonR.string.common_off)
    val frostSpec = look.watch { it.frost }
    val frostOn = frostSpec?.enabled == true
    val frost = frostSpec ?: FrostSpec()
    val lookDark = look.watch { it.dark }
    // The accent-board switch only means something to a theme that follows
    // the wallpaper by role, as Frost does.
    val followsByRole = look.watch { it.followWallpaper && it.wallpaperRoles.isNotEmpty() }
    fun updateFrost(transform: (FrostSpec) -> FrostSpec) =
        update { t -> t.copy(frost = transform(t.frost ?: FrostSpec())) }
    // What the glass would stand on in the editor's own preview, which has no
    // window to blur: the image, or the wallpaper, or nothing.
    val usesWallpaper = when (frost.backdropSource) {
        FrostBackdropSource.WALLPAPER -> true
        FrostBackdropSource.AUTO -> !hasImage
        FrostBackdropSource.IMAGE, FrostBackdropSource.NONE -> false
    }
    val hasBackdrop = usesWallpaper || (hasImage && frost.backdropSource != FrostBackdropSource.NONE)
    val wallpaperPixelsPossible = Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2
    var wallpaperReadable by remember { mutableStateOf(WallpaperBackdrop.canReadPixels(context)) }
    val wallpaperPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { wallpaperReadable = WallpaperBackdrop.canReadPixels(context) }
    // Read here, not in the list builder below, which is not composable.
    val blursWindows = phoneBlursWindows()
    SettingsGroup(
        stringResource(R.string.theme_glass_section_title),
        foldKey = "theme/glass",
        info = stringResource(R.string.theme_glass_section_body),
    ) {
        item {
            ToggleSetting(
                R.string.theme_glass_title,
                stringResource(R.string.theme_glass_subtitle),
                checked = frostOn,
                info = stringResource(R.string.theme_glass_info),
            ) { on -> updateFrost { it.copy(enabled = on) } }
        }
        // Listed while the glass is off, not left out: a link or a search
        // naming one of these rows then still finds it, greyed in (#1538).
        dependsOn(frostOn) {
            item {
                // A preset writes ordinary fields: the glass sliders and, where a
                // fill is still opaque, its opacity. Nothing remembers the pick.
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(
                        stringResource(R.string.theme_glass_preset_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FrostPreset.entries.forEach { preset ->
                            AssistChip(
                                onClick = { update { t -> t.dressedForGlass(preset) } },
                                label = { Text(stringResource(frostPresetLabelRes(preset))) },
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.theme_glass_preset_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            item(level = SettingLevel.STANDARD) {
                ChoiceControl(
                    options = FrostStyle.entries.map { it to stringResource(frostStyleLabelRes(it)) },
                    selected = frost.glassStyle,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    label = stringResource(R.string.theme_glass_style_label),
                    detail = { style -> ChoiceDetail(stringResource(frostStyleDescRes(style))) },
                ) { style -> updateFrost { f -> f.copy(style = style.name) } }
            }
            item(visible = frost.glassStyle == FrostStyle.LIQUID, level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_glass_refraction_title,
                    value = frost.refraction,
                    range = FROST_REFRACTION_RANGE,
                    display = { if (it < 0.005f) offLabel else "${(it * 100).roundToInt()}%" },
                    info = stringResource(R.string.theme_glass_refraction_body),
                ) { updateFrost { f -> f.copy(refraction = (it * 100).roundToInt() / 100f) } }
            }
            item(visible = frost.glassStyle == FrostStyle.LIQUID, level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_glass_dispersion_title,
                    value = frost.dispersion,
                    range = FROST_DISPERSION_RANGE,
                    display = { if (it < 0.005f) offLabel else "${(it * 100).roundToInt()}%" },
                    info = stringResource(R.string.theme_glass_dispersion_body),
                ) { updateFrost { f -> f.copy(dispersion = (it * 100).roundToInt() / 100f) } }
            }
            // Standard, not advanced: this is the switch that decides whether the
            // app shows through the keyboard at all, and with it hidden a user
            // who wanted a solid board could reach the blur's strength but not
            // its off switch (#1222).
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.theme_glass_window_blur_title,
                    stringResource(R.string.theme_glass_window_blur_subtitle),
                    checked = frost.windowBlur,
                    info = stringResource(R.string.theme_glass_window_blur_info),
                ) { on -> updateFrost { it.copy(windowBlur = on) } }
            }
            // A phone with its blur off, or none to offer (some skins dropped the
            // switch), never blurs the app: the glass shows the wallpaper instead,
            // which does not change from app to app. Said here, where the switch
            // that cannot work is (Telegram group).
            item(visible = frost.windowBlur && !blursWindows, level = SettingLevel.ADVANCED, waitsOnSetting = false) {
                Text(
                    stringResource(R.string.theme_glass_window_blur_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            item(visible = frost.windowBlur, level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_glass_blur_strength_title,
                    value = frost.windowBlurRadiusDp.toFloat(),
                    range = WINDOW_BLUR_RADIUS_RANGE.first.toFloat()..WINDOW_BLUR_RADIUS_RANGE.last.toFloat(),
                    display = { "${it.roundToInt()} dp" },
                    info = stringResource(R.string.theme_glass_blur_strength_body),
                ) { updateFrost { f -> f.copy(windowBlurRadiusDp = it.roundToInt()) } }
            }
            // #1855: the popup over sharp keys, for someone who reads the key
            // row while sliding over the alternates.
            item(level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.theme_glass_popup_blur_title,
                    stringResource(R.string.theme_glass_popup_blur_subtitle),
                    checked = frost.blurBehindPopups,
                    info = stringResource(R.string.theme_glass_popup_blur_info),
                ) { on -> updateFrost { it.copy(blurBehindPopups = on) } }
            }
            item(visible = frost.windowBlur || !frost.blurBehindPopups, level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_glass_fallback_title,
                    value = frost.fallbackOpacity,
                    range = FROST_FALLBACK_OPACITY_RANGE,
                    display = { "${(it * 100).roundToInt()}%" },
                    info = stringResource(R.string.theme_glass_fallback_body),
                ) { updateFrost { f -> f.copy(fallbackOpacity = (it * 100).roundToInt() / 100f) } }
            }
            item(level = SettingLevel.ADVANCED) {
                val selected = frost.surfaceSet
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(
                        stringResource(R.string.theme_glass_surfaces_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FrostSurface.entries.forEach { surface ->
                            val on = surface in selected
                            FilterChip(
                                selected = on,
                                onClick = {
                                    updateFrost { f ->
                                        val next = if (on) f.surfaceSet - surface else f.surfaceSet + surface
                                        f.copy(surfaces = next.sortedBy { it.ordinal }.map { it.name })
                                    }
                                },
                                label = { Text(stringResource(frostSurfaceLabelRes(surface))) },
                            )
                        }
                    }
                }
            }
            item(level = SettingLevel.STANDARD) {
                ChoiceControl(
                    options = FrostBackdropSource.entries.map { it to stringResource(frostBackdropLabelRes(it)) },
                    selected = frost.backdropSource,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    label = stringResource(R.string.theme_glass_backdrop_label),
                    detail = { source -> ChoiceDetail(stringResource(frostBackdropDescRes(source))) },
                ) { source -> updateFrost { f -> f.copy(backdrop = source.name) } }
            }
            item(visible = usesWallpaper, level = SettingLevel.ADVANCED) {
                ChoiceControl(
                    options = WallpaperBand.entries.map { it to stringResource(wallpaperBandLabelRes(it)) },
                    selected = frost.band,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    label = stringResource(R.string.theme_glass_wallpaper_band_label),
                ) { band -> updateFrost { f -> f.copy(wallpaperBand = band.name) } }
            }
            item(visible = usesWallpaper && wallpaperPixelsPossible && !wallpaperReadable, waitsOnSetting = false) {
                // Android 12 and below read the wallpaper's pixels with the
                // storage permission; without it the glass paints the
                // wallpaper's colours instead, which is also all Android 13 allows.
                NavRow(
                    R.string.theme_glass_wallpaper_permission_title,
                    subtitle = stringResource(R.string.theme_glass_wallpaper_permission_subtitle),
                ) { wallpaperPermission.launch(Manifest.permission.READ_EXTERNAL_STORAGE) }
            }
            item(visible = usesWallpaper && !wallpaperPixelsPossible, waitsOnSetting = false) {
                Text(
                    stringResource(R.string.theme_glass_wallpaper_colours_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            item(visible = followsByRole, level = SettingLevel.STANDARD) {
                ToggleSetting(
                    R.string.theme_glass_accent_board_title,
                    stringResource(R.string.theme_glass_accent_board_subtitle),
                    checked = frost.accentBoard,
                    info = stringResource(R.string.theme_glass_accent_board_info),
                ) { on -> updateFrost { it.copy(accentBoard = on) } }
            }
            item(visible = hasImage && frost.backdropSource != FrostBackdropSource.WALLPAPER &&
                frost.backdropSource != FrostBackdropSource.NONE
            ) {
                ToggleSetting(
                    R.string.theme_glass_blur_board_title,
                    stringResource(R.string.theme_glass_blur_board_subtitle),
                    checked = frost.blurBoard,
                    info = stringResource(R.string.theme_glass_blur_board_info),
                ) { on -> updateFrost { it.copy(blurBoard = on) } }
            }
            item(visible = !hasBackdrop, waitsOnSetting = false) {
                Text(
                    stringResource(R.string.theme_glass_no_image_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            item(visible = hasBackdrop, level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_glass_backdrop_blur_title,
                    value = frost.backdropBlur,
                    range = FROST_BACKDROP_BLUR_RANGE,
                    display = { if (it < 0.5f) offLabel else it.toInt().toString() },
                    info = stringResource(R.string.theme_glass_backdrop_blur_body),
                ) { updateFrost { f -> f.copy(backdropBlur = it.roundToInt().toFloat()) } }
            }
            item(visible = hasBackdrop, level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_glass_saturation_title,
                    value = frost.saturation,
                    range = FROST_SATURATION_RANGE,
                    display = { "%.2f×".format(it) },
                ) { updateFrost { f -> f.copy(saturation = (it * 20).roundToInt() / 20f) } }
            }
            item(visible = hasBackdrop, level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_glass_brightness_title,
                    value = frost.brightness,
                    range = FROST_BRIGHTNESS_RANGE,
                    display = { "%+d%%".format((it * 100).roundToInt()) },
                ) { updateFrost { f -> f.copy(brightness = (it * 100).roundToInt() / 100f) } }
            }
            item(level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_glass_rim_title,
                    value = frost.rim,
                    range = FROST_RIM_RANGE,
                    display = { if (it < 0.005f) offLabel else "${(it * 100).roundToInt()}%" },
                    info = stringResource(R.string.theme_glass_rim_body),
                ) { updateFrost { f -> f.copy(rim = (it * 100).roundToInt() / 100f) } }
            }
            item(visible = frost.rim > 0f, level = SettingLevel.ADVANCED) {
                NullableColorRow(
                    R.string.theme_glass_rim_color_title,
                    frost.rimColor,
                    fallback = if (lookDark) 0xB3FFFFFF else 0xE6FFFFFF,
                    supportsAlpha = true,
                    onChange = { updateFrost { f -> f.copy(rimColor = it) } },
                )
            }
            item(level = SettingLevel.ADVANCED) {
                SliderRow(
                    R.string.theme_glass_grain_title,
                    value = frost.grain,
                    range = FROST_GRAIN_RANGE,
                    display = { if (it < 0.005f) offLabel else "${(it * 100).roundToInt()}%" },
                ) { updateFrost { f -> f.copy(grain = (it * 100).roundToInt() / 100f) } }
            }
        }
    }
}

/** Touch bloom and the glide trail: what a touch and a glide look like. */
@Composable
private fun ThemeGlideLookGroups(look: OpenLook, edits: ThemeEdits, swatchColors: SwatchColors, swatchesMove: Boolean) {
    fun update(transform: (ThemeSpec) -> ThemeSpec) =
        edits.add { family -> family.replacingMember(look.id, transform) }
    val bloom = look.watch { it.touchBloom }
    fun updateBloom(change: (TouchBloomSpec) -> TouchBloomSpec) =
        update { t -> t.touchBloom?.let { t.copy(touchBloom = change(it)) } ?: t }
    SettingsGroup(
        stringResource(R.string.theme_touch_bloom_section_title),
        foldKey = "theme/touch_bloom",
        info = stringResource(R.string.theme_touch_bloom_section_body),
    ) {
        item {
            ToggleSetting(
                R.string.theme_touch_bloom_title,
                stringResource(R.string.theme_touch_bloom_subtitle),
                checked = bloom != null,
                info = stringResource(R.string.theme_touch_bloom_info),
            ) { on -> update { t -> t.copy(touchBloom = if (on) t.touchBloom ?: TouchBloomSpec() else null) } }
        }
        if (bloom != null) {
            item {
                ChoiceSetting(
                    title = R.string.theme_touch_bloom_motion_title,
                    info = stringResource(R.string.theme_touch_bloom_motion_body),
                    options = KeyPressMotion.entries.map { it to stringResource(keyPressMotionLabel(it)) },
                    selected = keyPressMotionOrNull(bloom.motion) ?: KeyPressMotion.SINK,
                    detail = { motion ->
                        ChoiceDetail(
                            leading = { KeyMotionPickerTile(motion, bloom.dip, bloom.wobble, swatchColors, swatchesMove) },
                        )
                    },
                ) { picked ->
                    updateBloom { it.copy(motion = picked.name.takeUnless { picked == KeyPressMotion.SINK }) }
                }
            }
            item {
                NullableColorRow(
                    R.string.theme_touch_bloom_color_title,
                    bloom.color, fallback = look.watch { it.accent },
                    supportsAlpha = true,
                    onChange = { c -> updateBloom { it.copy(color = c) } },
                )
            }
            item {
                SliderRow(
                    R.string.theme_touch_bloom_light_title,
                    value = bloom.light,
                    range = TOUCH_BLOOM_LIGHT_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                ) { v -> updateBloom { it.copy(light = (v * 20).roundToInt() / 20f) } }
            }
            item {
                SliderRow(
                    R.string.theme_touch_bloom_radius_title,
                    value = bloom.radiusDp,
                    range = TOUCH_BLOOM_RADIUS_RANGE,
                    display = { "%d dp".format(it.roundToInt()) },
                    info = stringResource(R.string.theme_touch_bloom_radius_body),
                ) { v -> updateBloom { it.copy(radiusDp = (v / 4).roundToInt() * 4f) } }
            }
            item {
                SliderRow(
                    R.string.theme_touch_bloom_dip_title,
                    value = bloom.dip,
                    range = TOUCH_BLOOM_DIP_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                    info = stringResource(R.string.theme_touch_bloom_dip_body),
                ) { v -> updateBloom { it.copy(dip = (v * 20).roundToInt() / 20f) } }
            }
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_touch_bloom_wobble_title,
                    value = bloom.wobble,
                    range = TOUCH_BLOOM_WOBBLE_RANGE,
                    display = { "%d%%".format((it * 100).roundToInt()) },
                    info = stringResource(R.string.theme_touch_bloom_wobble_body),
                ) { v -> updateBloom { it.copy(wobble = (v * 20).roundToInt() / 20f) } }
            }
        }
    }

    // The glide trail's look: its colours, glow and sparkles, the rings round a
    // touch, and whether a glide lights the keys it crosses. One group for all
    // of it, since every row answers the same question: what a glide looks like.
    val glideTrail = look.watch { it.glideTrail } ?: GlideTrailSpec()
    val trailSolid = look.watch { it.gestureTrailColor ?: it.accent }
    val trailAccent = look.watch { it.accent }
    // A look put back to every default is dropped, so the theme reads as the
    // plain one it was rather than carrying an empty block.
    fun updateTrail(change: (GlideTrailSpec) -> GlideTrailSpec) = update { t ->
        t.copy(glideTrail = change(t.glideTrail ?: GlideTrailSpec()).takeUnless { it == GlideTrailSpec() })
    }
    SettingsGroup(
        stringResource(R.string.theme_glide_trail_section_title),
        foldKey = "theme/glide_trail",
        info = stringResource(R.string.theme_glide_trail_section_body),
    ) {
        item {
            // One colour, a ready palette, or the user's own run, which is only
            // a choice to show while it is what the theme has: it is made by
            // editing a palette's colours below, not picked here.
            val palette = TrailPalette.matching(glideTrail.colors)
            val selected = when {
                glideTrail.colors.isEmpty() -> TRAIL_ONE_COLOUR
                palette != null -> palette.name
                else -> TRAIL_OWN_COLOURS
            }
            val keys = listOf(TRAIL_ONE_COLOUR) + TrailPalette.entries.map { it.name } +
                listOfNotNull(TRAIL_OWN_COLOURS.takeIf { selected == TRAIL_OWN_COLOURS })
            ChoiceSetting(
                title = R.string.theme_glide_trail_colors_title,
                info = stringResource(R.string.theme_glide_trail_colors_body),
                options = keys.map { key ->
                    key to when (key) {
                        TRAIL_ONE_COLOUR -> stringResource(R.string.theme_glide_trail_colors_one_label)
                        TRAIL_OWN_COLOURS -> stringResource(R.string.theme_glide_trail_colors_own_label)
                        else -> stringResource(trailPaletteLabel(TrailPalette.valueOf(key)))
                    }
                },
                selected = selected,
                detail = { key ->
                    val tileColors = when (key) {
                        TRAIL_ONE_COLOUR -> emptyList()
                        TRAIL_OWN_COLOURS -> glideTrail.colors
                        else -> TrailPalette.valueOf(key).colors
                    }
                    ChoiceDetail(
                        leading = {
                            TrailPickerTile(
                                tileColors, trailSolid, glideTrail.glow, glideTrail.flow,
                                trailSparkleKindOrNull(glideTrail.sparkles), swatchColors, swatchesMove,
                            )
                        },
                    )
                },
            ) { key ->
                when (key) {
                    TRAIL_ONE_COLOUR -> updateTrail { it.copy(colors = emptyList()) }
                    TRAIL_OWN_COLOURS -> Unit
                    else -> updateTrail { it.copy(colors = TrailPalette.valueOf(key).colors) }
                }
            }
        }
        glideTrail.colors.forEachIndexed { slot, colour ->
            item(level = SettingLevel.STANDARD) {
                NullableColorRow(
                    stringResource(R.string.theme_glide_trail_color_title, slot + 1),
                    colour,
                    fallback = trailSolid,
                    // Clearing a colour takes it out of the run.
                    onChange = { c ->
                        updateTrail { spec ->
                            val colors = spec.colors.toMutableList()
                            if (slot < colors.size) {
                                if (c == null) colors.removeAt(slot) else colors[slot] = c
                            }
                            spec.copy(colors = colors)
                        }
                    },
                )
            }
        }
        item(level = SettingLevel.STANDARD, visible = glideTrail.colors.size < MAX_TRAIL_COLORS, waitsOnSetting = false) {
            OutlinedButton(
                onClick = {
                    updateTrail { spec ->
                        // From one colour, the trail colour and the accent; after
                        // that, the last colour again, ready to be changed.
                        val colors = spec.colors.ifEmpty { listOf(trailSolid) }
                        spec.copy(colors = colors + (if (spec.colors.isEmpty()) trailAccent else colors.last()))
                    }
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) { Text(stringResource(R.string.theme_glide_trail_add_color_action)) }
        }
        if (glideTrail.colors.size > 1) {
            item {
                SliderRow(
                    R.string.theme_glide_trail_flow_title,
                    value = glideTrail.flow,
                    range = TRAIL_FLOW_RANGE,
                    display = { "%.2f/s".format(it) },
                    info = stringResource(R.string.theme_glide_trail_flow_body),
                ) { v -> updateTrail { it.copy(flow = (v * 20).roundToInt() / 20f) } }
            }
        }
        item {
            SliderRow(
                R.string.theme_glide_trail_glow_title,
                value = glideTrail.glow,
                range = TRAIL_GLOW_RANGE,
                display = { "%d%%".format((it * 100).roundToInt()) },
                info = stringResource(R.string.theme_glide_trail_glow_body),
            ) { v -> updateTrail { it.copy(glow = (v * 20).roundToInt() / 20f) } }
        }
        item {
            ChoiceSetting(
                title = R.string.theme_glide_trail_sparkles_title,
                info = stringResource(R.string.theme_glide_trail_sparkles_body),
                options = listOf<TrailSparkleKind?>(null).plus(TrailSparkleKind.entries).map { kind ->
                    kind to if (kind == null) stringResource(CommonR.string.common_none) else stringResource(trailSparkleLabel(kind))
                },
                selected = trailSparkleKindOrNull(glideTrail.sparkles),
                detail = { kind ->
                    kind?.let {
                        ChoiceDetail(
                            leading = {
                                TrailPickerTile(
                                    glideTrail.colors, trailSolid, glideTrail.glow, glideTrail.flow,
                                    it, swatchColors, swatchesMove,
                                )
                            },
                        )
                    }
                },
            ) { kind -> updateTrail { it.copy(sparkles = kind?.name) } }
        }
        item {
            ToggleSetting(
                R.string.theme_glide_trail_lift_burst_title,
                stringResource(R.string.theme_glide_trail_lift_burst_subtitle),
                checked = glideTrail.liftBurst,
            ) { on -> updateTrail { it.copy(liftBurst = on) } }
        }
        if (glideTrail.sparkles != null || glideTrail.liftBurst) {
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_glide_trail_sparkle_amount_title,
                    value = glideTrail.sparkleAmount,
                    range = TRAIL_SPARKLE_AMOUNT_RANGE,
                    display = { "%.2f×".format(it) },
                ) { v -> updateTrail { it.copy(sparkleAmount = (v * 20).roundToInt() / 20f) } }
            }
        }
        item {
            ChoiceSetting(
                title = R.string.theme_glide_trail_ring_title,
                info = stringResource(R.string.theme_glide_trail_ring_body),
                options = listOf<TouchRingMode?>(null).plus(TouchRingMode.entries).map { mode ->
                    mode to if (mode == null) stringResource(CommonR.string.common_none) else stringResource(touchRingLabel(mode))
                },
                selected = touchRingModeOrNull(glideTrail.ring),
            ) { mode -> updateTrail { it.copy(ring = mode?.name) } }
        }
        if (glideTrail.ring != null) {
            item(level = SettingLevel.STANDARD) {
                SliderRow(
                    R.string.theme_glide_trail_ring_size_title,
                    value = glideTrail.ringSizeDp,
                    range = TRAIL_RING_SIZE_RANGE,
                    display = { "%d dp".format(it.roundToInt()) },
                ) { v -> updateTrail { it.copy(ringSizeDp = (v / 4).roundToInt() * 4f) } }
            }
        }
        item {
            ToggleSetting(
                R.string.theme_glide_trail_lights_keys_title,
                stringResource(R.string.theme_glide_trail_lights_keys_subtitle),
                checked = glideTrail.lightsKeys,
                info = stringResource(R.string.theme_glide_trail_lights_keys_info),
            ) { on -> updateTrail { it.copy(lightsKeys = on) } }
        }
    }
}

/** A key skin file, the theme's fonts and its key sound, with their pickers. */
@Composable
private fun ThemeSkinFontSoundGroups(
    repository: SettingsRepository,
    settings: LiveSettings,
    look: OpenLook,
    edits: ThemeEdits,
    scope: CoroutineScope,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val lookId = look.id
    fun update(transform: (ThemeSpec) -> ThemeSpec) =
        edits.add { family -> family.replacingMember(look.id, transform) }
    val soundOn = settings.watch { it.sound.enabled }
    val scriptFontIds = look.watch { it.scriptFontIds }
    val settingsKeyFontId = settings.watch { it.keyFontId }

    val hasSkin = look.watch { it.keySkin != null }
    val skinLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val skin = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.readBytes().takeIf { it.size <= MAX_SKIN_FILE_BYTES }?.decodeToString()
                        }?.let(::readKeySkin)
                    }.getOrNull()
                }
                if (skin == null) {
                    Toast.makeText(context, R.string.theme_skin_unreadable, Toast.LENGTH_LONG).show()
                } else {
                    update { t -> t.copy(keySkin = skin) }
                }
            }
        }
    }
    SettingsGroup(
        stringResource(R.string.theme_skin_section_title),
        foldKey = "theme/skin",
        info = stringResource(R.string.theme_skin_section_body),
        level = SettingLevel.STANDARD,
    ) {
        item {
            NavRow(
                R.string.theme_skin_load_title,
                value = if (hasSkin) stringResource(R.string.theme_skin_loaded_label) else null,
            ) { skinLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        }
        item(visible = hasSkin, waitsOnSetting = false) {
            OutlinedButton(
                onClick = { update { t -> t.copy(keySkin = null) } },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) { Text(stringResource(R.string.theme_skin_remove_action)) }
        }
    }

    var fontPickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var soundPickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    var scriptPickerOpen by rememberSaveable(lookId) { mutableStateOf(false) }
    /** `ScriptId.name` of the per-script font row being edited, if any. */
    var scriptFontPicker by rememberSaveable(lookId) { mutableStateOf<String?>(null) }
    SettingsGroup(
        stringResource(R.string.theme_font_sound_section_title),
        foldKey = "theme/font_sound",
        info = stringResource(R.string.theme_font_sound_section_body),
    ) {
        item {
            // The keyboard font setting beats a theme's font (#561: a theme
            // that shipped with a face hid the user's own pick). So a pick made
            // here sets that setting back to Default, and the row says so --
            // or, where the setting already hides this theme's font, says that.
            val themeFont = look.watch { it.fontId }
            val hidden = themeFont != null && settingsKeyFontId != KeyboardFonts.DEFAULT_ID
            NavRow(
                R.string.theme_font_title,
                subtitle = stringResource(
                    if (hidden) R.string.theme_font_hidden_body else R.string.theme_font_overrides_body,
                ),
                value = themeFont?.let { KeyboardFonts.displayName(context, it, "") }
                    ?: stringResource(R.string.theme_follow_settings_label),
            ) { fontPickerOpen = true }
        }
        // A theme's own font loses to every non-Latin script's automatic face,
        // so a display theme needs a matching face named per script or it simply
        // stops applying the moment the board switches to Bengali. Only the
        // scripts the theme has an answer for are listed; the rest keep Noto.
        for (script in KeyboardFonts.scriptFontChoices) {
            val key = script.script.name
            val fontId = scriptFontIds[key] ?: continue
            item(level = SettingLevel.STANDARD) {
                // The `String` form, because the row is named after a script
                // rather than after a resource of its own. The glyph and the
                // highlight key are handed over by name instead.
                NavRow(
                    title = stringResource(
                        R.string.theme_script_font_title,
                        stringResource(script.labelRes),
                    ),
                    value = KeyboardFonts.displayName(context, fontId, ""),
                    icon = SettingsRowIcons[R.string.theme_script_font_title],
                    highlightKey = R.string.theme_script_font_title,
                ) { scriptFontPicker = key }
            }
        }
        item(level = SettingLevel.ADVANCED) {
            NavRow(
                R.string.theme_script_font_add_title,
                subtitle = stringResource(R.string.theme_script_font_add_body),
            ) { scriptPickerOpen = true }
        }
        // Only with a variable font in play: the theme's own, or one in the
        // library the theme could switch to. Otherwise greyed, saying why.
        item(level = SettingLevel.STANDARD) {
            val fontsReady = look.watch { t -> themeFontsAvailable(context, t) }
            WmRow(
                title = stringResource(R.string.theme_fonts_title),
                subtitle = stringResource(R.string.theme_fonts_row_body),
                icon = SettingsRowIcons[R.string.theme_fonts_title],
                flightTo = "theme_fonts",
                enabled = fontsReady,
                disabledReason = DisabledReason(stringResource(R.string.theme_fonts_unavailable_reason)),
                highlightKey = R.string.theme_fonts_title,
                onClick = { onNavigate(themeFontsRoute(lookId)) },
            )
        }
        // A theme's sound is resolved past the key-sound gate, so with key
        // sounds off there is nothing for it to replace.
        if (soundOn) item(level = SettingLevel.STANDARD) {
            NavRow(
                R.string.theme_sound_title,
                value = themeSoundLabel(look.watch { it.soundStyle }, look.watch { it.soundCustomId }),
            ) { soundPickerOpen = true }
        }
    }
    if (fontPickerOpen) {
        ThemeFontPickerDialog(
            current = look.watch { it.fontId },
            onPick = { id ->
                fontPickerOpen = false
                update { t -> t.copy(fontId = id) }
                // Last pick wins: the keyboard font setting would otherwise go
                // on hiding the face just picked. Picking a font there later
                // wins again, as #561 asked.
                if (id != null && settingsKeyFontId != KeyboardFonts.DEFAULT_ID) {
                    scope.launch { repository.setKeyFontId(KeyboardFonts.DEFAULT_ID) }
                }
            },
            onDismiss = { fontPickerOpen = false },
        )
    }
    if (scriptPickerOpen) {
        ThemeScriptPickerDialog(
            taken = scriptFontIds.keys,
            onPick = { script ->
                scriptPickerOpen = false
                scriptFontPicker = script
            },
            onDismiss = { scriptPickerOpen = false },
        )
    }
    scriptFontPicker?.let { script ->
        val choices = KeyboardFonts.scriptFontChoices.firstOrNull { it.script.name == script }
        val label = choices?.let { stringResource(it.labelRes) }.orEmpty()
        ThemeFontPickerDialog(
            script = choices?.script,
            title = stringResource(R.string.theme_script_font_title, label),
            // Clearing this entry is what "follow the script's own font" means:
            // an absent key is the script keeping its automatic Noto face, which
            // is also what an uninstalled font id degrades to.
            defaultLabel = stringResource(R.string.theme_script_font_default_label),
            current = scriptFontIds[script],
            onPick = { id ->
                scriptFontPicker = null
                update { t ->
                    val next = t.scriptFontIds.toMutableMap()
                    if (id == null) next.remove(script) else next[script] = id
                    t.copy(scriptFontIds = next.toMap())
                }
                // Same rule as the key font: the user's own font for this
                // script would hide the one just picked.
                if (id != null && script in settings.value.scriptFontIds) {
                    scope.launch { repository.setScriptFontId(script, KeyboardFonts.DEFAULT_ID) }
                }
            },
            onDismiss = { scriptFontPicker = null },
        )
    }
    if (soundPickerOpen) {
        ThemeSoundPickerDialog(
            currentStyle = look.watch { it.soundStyle },
            currentCustomId = look.watch { it.soundCustomId },
            onPick = { style, customId ->
                soundPickerOpen = false
                update { t -> t.copy(soundStyle = style, soundCustomId = customId) }
            },
            onDismiss = { soundPickerOpen = false },
        )
    }
}

/**
 * The glyphs this theme draws on the keyboard's own keys (delete, shift,
 * enter…), picked from Your icons. A picture is copied into the theme, the
 * way a background photo is, so it travels in the theme's export and survives
 * being deleted from the library.
 *
 * By default a theme's icon is the weakest layer: an icon pack or an icon
 * picked on the Icons screen wins over it (see `IconSettings`). A row whose
 * slot is taken that way says so, rather than leaving a pick that seems to do
 * nothing — the same complaint the key font had.
 *
 * The Icon set row (#1488) turns that round for this theme: with a set picked,
 * the theme's pictures come first on the keys, then that set, and the Icons
 * screen no longer reaches them while the theme is on.
 */
@Composable
private fun ThemeKeyIconsSection(
    themeId: String,
    keyIcons: Map<String, String>,
    keyIconPack: String?,
    onSet: (slot: String, path: String?) -> Unit,
    onPack: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { SettingsRepository(context.applicationContext) }
    val stored by repository.settings.collectAsState(initial = null)
    val icons = stored?.icons
    val store = remember(context) { IconPackStore.get(context) }
    val revision by store.revision.collectAsState()
    val packSlots = remember(icons?.activePackId, revision) {
        icons?.activePackId?.takeIf { it.isNotEmpty() }
            ?.let { store.pack(it)?.slots?.toSet() }
            .orEmpty()
    }
    // The installed pack the theme's set resolves to, matched the way the
    // keyboard matches it (IconResolver): by id, then by name.
    val themePack = remember(keyIconPack, revision) {
        keyIconPack?.takeIf { it.isNotEmpty() }?.let { wanted ->
            store.pack(wanted) ?: store.packs().firstOrNull { it.name.equals(wanted, ignoreCase = true) }
        }
    }
    // Whether the theme decides its keys: the built-in set, or a pack this
    // phone has. A pack it lacks leaves the keys to the Icons screen.
    val ownsKeys = keyIconPack != null && (keyIconPack.isEmpty() || themePack != null)
    var picking by remember { mutableStateOf<IconSlot?>(null) }
    var pickingSet by remember { mutableStateOf(false) }
    SettingsGroup(
        stringResource(R.string.theme_key_icons_section_title),
        foldKey = "theme/key_icons",
        info = stringResource(R.string.theme_key_icons_section_body),
        level = SettingLevel.STANDARD,
    ) {
        item(key = "icon_set") {
            WmRow(
                title = stringResource(R.string.theme_key_icon_set_title),
                icon = SettingsRowIcons[R.string.theme_key_icon_set_title],
                subtitle = when {
                    keyIconPack == null -> stringResource(R.string.theme_follow_settings_label)
                    keyIconPack.isEmpty() -> stringResource(R.string.theme_key_icon_set_builtin_label)
                    themePack != null -> themePack.name
                    else -> stringResource(R.string.theme_key_icon_set_missing_label, keyIconPack)
                },
                onClick = { pickingSet = true },
            )
        }
        // The keys, then whatever else a shared setup's theme carries: a tool
        // icon that came in the file has to be removable here too.
        for (slot in IconSlots.all.filter { it.group == IconSlotGroup.KEY || it.id in keyIcons }) {
            item(key = slot.id) {
                val path = keyIcons[slot.id]
                val hidden = path != null && !ownsKeys &&
                    (icons?.overrides?.containsKey(slot.id) == true || slot.id in packSlots)
                val themed = rememberIconFile(path)
                // What the theme's own set draws here, when it has a set and no
                // picture for this key: the row shows the key as the theme has
                // it, not as the Icons screen would.
                val fromSet by produceState<ResolvedIcon?>(null, ownsKeys, themePack?.id, slot.id, revision) {
                    val packId = themePack?.id
                    value = if (ownsKeys && packId != null) {
                        withContext(Dispatchers.IO) { resolvePackIcon(store, packId, slot.id) }
                    } else {
                        null
                    }
                }
                WmRow(
                    title = slotLabel(context, slot),
                    subtitle = stringResource(
                        when {
                            hidden -> R.string.theme_key_icons_hidden_label
                            path != null -> R.string.theme_key_icons_from_theme_label
                            ownsKeys -> R.string.theme_key_icons_from_set_label
                            else -> R.string.theme_follow_settings_label
                        },
                    ),
                    leading = {
                        val shown = themed ?: fromSet
                        val builtin = if (ownsKeys && themePack == null) IconDefaults.forSlot(slot.id) else null
                        when {
                            shown != null -> TintedResolvedIcon(
                                shown,
                                tint = LocalContentColor.current,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                            builtin != null -> Icon(builtin, contentDescription = null, modifier = Modifier.size(24.dp))
                            else -> SlotIcon(slot.id, contentDescription = null, modifier = Modifier.size(24.dp))
                        }
                    },
                    onClick = { picking = slot },
                )
            }
        }
    }
    if (pickingSet) {
        val packs = remember(revision) { store.packs() }
        // Follow settings, the app's own icons, then each installed pack.
        val choices: List<Pair<String?, String>> = listOf(
            null to stringResource(R.string.theme_follow_settings_label),
            "" to stringResource(R.string.theme_key_icon_set_builtin_label),
        ) + packs.map { it.id to it.name }
        val current = if (keyIconPack.isNullOrEmpty()) keyIconPack else themePack?.id ?: keyIconPack
        AlertDialog(
            onDismissRequest = { pickingSet = false },
            title = { Text(stringResource(R.string.theme_key_icon_set_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    for ((value, label) in choices) {
                        val chosen = value == current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = chosen, role = Role.RadioButton, onClick = {
                                    pickingSet = false
                                    onPack(value)
                                })
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = chosen, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingSet = false }) { Text(stringResource(CommonR.string.common_cancel)) }
            },
        )
    }
    picking?.let { slot ->
        val current = keyIcons[slot.id]
        fun put(picture: LibraryIcon) {
            picking = null
            scope.launch {
                val copied = withContext(Dispatchers.IO) {
                    runCatching {
                        val library = IconLibrary.get(context)
                        library.touch(picture.id)
                        val source = library.fileFor(picture.id) ?: return@runCatching null
                        val target = File(
                            themeImagesDir(context),
                            "${themeId}_icon_${slot.id}_${System.currentTimeMillis()}.${picture.extension}",
                        )
                        source.copyTo(target, overwrite = true)
                        target.absolutePath
                    }.getOrNull()
                }
                if (copied != null) onSet(slot.id, copied)
            }
        }
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text(slotLabel(context, slot)) },
            text = {
                LibraryIconPickerGrid(
                    selectedId = null,
                    onPick = ::put,
                    onAdded = { added -> added.firstOrNull()?.let(::put) },
                )
            },
            confirmButton = {
                if (current != null) {
                    TextButton(onClick = {
                        picking = null
                        onSet(slot.id, null)
                    }) { Text(stringResource(R.string.theme_key_icons_remove_action)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { picking = null }) { Text(stringResource(CommonR.string.common_cancel)) }
            },
        )
    }
}

/** The sound row's current-value line: a style's name, or "follow settings". */
@Composable
private fun themeSoundLabel(soundStyle: String?, soundCustomId: String?): String {
    val context = LocalContext.current
    val style = soundStyle?.let { name ->
        KeySoundStyle.entries.firstOrNull { it.name == name }
    } ?: return stringResource(R.string.theme_follow_settings_label)
    // A theme names its sound in one field whichever kind it picked, so both
    // styles resolve the same id against their own store — by store id first
    // and then by display name, exactly as the player resolves it at play time.
    // A theme that arrived as an addon can only carry the name: the id is
    // minted per device at install time, so matching on it alone left every
    // distributed theme reading "Custom" here.
    if (style == KeySoundStyle.CUSTOM) {
        val name = remember(soundCustomId) {
            val wanted = soundCustomId.orEmpty()
            SoundStore.get(context).sounds()
                .firstOrNull { it.id == wanted || it.name.equals(wanted, ignoreCase = true) }
                ?.name
        }
        if (name != null) return name
    }
    if (style == KeySoundStyle.PACK) {
        val name = remember(soundCustomId) {
            val wanted = soundCustomId.orEmpty()
            SoundPackStore.get(context).packs()
                .firstOrNull { it.id == wanted || it.name.equals(wanted, ignoreCase = true) }
                ?.name
        }
        if (name != null) return name
    }
    // Custom and Pack are a pointer to an installed sound rather than a sound:
    // with nothing behind the pointer the theme has no sound of its own, which
    // is what it does at play time too ([ThemeSpec.keySound]).
    if (style == KeySoundStyle.CUSTOM || style == KeySoundStyle.PACK) {
        return stringResource(R.string.theme_follow_settings_label)
    }
    return stringResource(keySoundStyleLabelRes(style))
}

@StringRes
private fun keySoundStyleLabelRes(style: KeySoundStyle): Int = when (style) {
    KeySoundStyle.CLICK -> R.string.hardware_sound_style_click_label
    KeySoundStyle.STANDARD -> R.string.hardware_sound_style_standard_label
    KeySoundStyle.POP -> R.string.hardware_sound_style_pop_label
    KeySoundStyle.THOCK -> R.string.hardware_sound_style_thock_label
    KeySoundStyle.CHIME -> R.string.hardware_sound_style_chime_label
    KeySoundStyle.CUSTOM -> CommonR.string.common_custom
    KeySoundStyle.PACK -> R.string.hardware_sound_pack_style_label
}

/**
 * Picks a key font: follow the global setting, a Google face, or a font from the
 * installed library. Every row draws in its own face — the row is the preview,
 * the same trick the Fonts screen uses.
 *
 * Shared with the layout editor, which picks a font for one layout out of the
 * same three sources and against the same font ids, so the two screens offer the
 * same list and cannot drift apart. Which is why this is `internal` rather than
 * private to this file.
 */
@Composable
internal fun ThemeFontPickerDialog(
    current: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.theme_font_title),
    defaultLabel: String = stringResource(R.string.theme_follow_settings_label),
    /**
     * The script this font is being picked for, when it is a per-script row.
     * Narrows both lists to faces that carry the script's glyphs — the whole
     * point of the row is a font that draws it, and the Latin display faces are
     * exactly what it is being picked to escape.
     */
    script: ScriptId? = null,
) {
    val context = LocalContext.current
    // A font that declares no languages makes no claim and stays offered, the
    // same rule the Fonts screen's pickers use.
    val installed = remember(script) {
        FontStore.get(context).textFonts().filter { font ->
            script == null || font.langIds.isEmpty() ||
                font.langIds.any { LanguageRegistry.byId(it).script == script }
        }
    }
    val googleNames = when {
        !PlayServices.hasFontProvider(context) -> emptyList()
        script == null -> KeyboardFonts.googleFonts
        else -> KeyboardFonts.scriptFontChoices(script)?.fonts.orEmpty()
    }
    // Fonts from files, without leaving the editor for the Fonts screen
    // (#1328): into the shared library, then the last one picked here at once.
    // Several files at a time (#1582), in one coroutine so they go in one
    // after another (an import stages into one fixed file) and the pick waits
    // for the last of them. Only the first failure is said, so ten bad files
    // are one message, not ten.
    val scope = rememberCoroutineScope()
    val importFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var picked: String? = null
            var failure: FontImportResult? = null
            var already: String? = null
            for (uri in uris) {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.requireInputStream(uri).use {
                            FontFile.import(it, FontStore.get(context), name = fontFileLabel(context, uri), reuseSame = true)
                        }
                    }.getOrElse { FontImportResult.Failed(ContentR.string.core_content_font_error_read) }
                }
                if (result is FontImportResult.Imported) {
                    picked = FontStore.fontIdFor(result.font.id)
                    if (result.alreadyInstalled) already = result.font.name
                } else if (failure == null) {
                    failure = result
                }
                // The library is full: the files after this one would only say so again.
                if (result == FontImportResult.TooManyFonts) break
            }
            // The same file again is the font already listed (#1677).
            if (failure == null && already != null) {
                Toast.makeText(context, context.safeString(R.string.fonts_import_already_message, already), Toast.LENGTH_LONG).show()
            }
            when (val result = failure) {
                null, is FontImportResult.Imported -> Unit
                is FontImportResult.NotAFont -> Toast.makeText(context, result.messageRes, Toast.LENGTH_LONG).show()
                FontImportResult.TooManyFonts -> Toast.makeText(
                    context,
                    context.resources.safeQuantityString(R.plurals.fonts_import_limit_message, FontStore.MAX_FONTS, FontStore.MAX_FONTS),
                    Toast.LENGTH_LONG,
                ).show()
                is FontImportResult.Failed -> Toast.makeText(
                    context,
                    context.safeString(result.messageRes, *result.messageArgs.toTypedArray()),
                    Toast.LENGTH_LONG,
                ).show()
            }
            picked?.let(onPick)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        // Import sits by the title, not at the top of the list (#1582): the
        // list opens scrolled to the font that is on, which is usually far
        // down, and adding one more meant scrolling all the way back up.
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f))
                IconButton(onClick = { importFont.launch(FONT_MIME_TYPES) }) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.fonts_import_files_action),
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ThemeFontChoiceRow(
                    label = defaultLabel,
                    family = null,
                    selected = current == null,
                ) { onPick(null) }
                for (font in installed) {
                    val id = FontStore.fontIdFor(font.id)
                    ThemeFontChoiceRow(
                        label = font.name,
                        family = remember(id) { KeyboardFonts.family(context, id) },
                        selected = current == id,
                    ) { onPick(id) }
                }
                for (name in googleNames) {
                    val id = KeyboardFonts.googleId(name)
                    ThemeFontChoiceRow(
                        label = name,
                        family = remember(id) { KeyboardFonts.family(context, id) },
                        selected = current == id,
                    ) { onPick(id) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * Picks which script the next per-script font row is for. Offers the scripts the
 * font system has a curated picker for — the ones with a name to show and more
 * than one face to choose between — minus the ones this theme has already
 * answered, since editing those is what their own row is for.
 */
@Composable
private fun ThemeScriptPickerDialog(
    taken: Set<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val available = KeyboardFonts.scriptFontChoices.filter { it.script.name !in taken }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme_script_font_add_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (available.isEmpty()) {
                    Text(stringResource(R.string.theme_script_font_all_set_body))
                }
                for (choices in available) {
                    ThemeFontChoiceRow(
                        label = stringResource(choices.labelRes),
                        family = null,
                        selected = false,
                    ) { onPick(choices.script.name) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

@Composable
private fun ThemeFontChoiceRow(
    label: String,
    family: FontFamily?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // Both lists this row builds — every installed and Google face, every sound
    // style plus every imported clip — are longer than the dialog, so the row
    // that is on brings the dialog to it.
    ScrollAnchor(selected) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp),
        ) {
            Text(
                label,
                fontFamily = family,
                fontSize = 17.sp,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * Whether a theme's `soundCustomId` names this installed sound or pack.
 *
 * By store id or by display name, the same pair the player accepts: a theme
 * written on this device carries the id, while one that arrived as an addon can
 * only carry the name, because the id is minted per device at install time.
 */
private fun namesSound(themeId: String?, storeId: String, name: String): Boolean {
    val wanted = themeId.orEmpty()
    return wanted == storeId || wanted.equals(name, ignoreCase = true)
}

/**
 * Picks the theme's key sound. Tapping a row previews it right away — a sound
 * has to be heard to be chosen. Installed sounds and packs each get their own
 * row (they are the CUSTOM and PACK styles plus an id under the hood).
 */
@Composable
private fun ThemeSoundPickerDialog(
    currentStyle: String?,
    currentCustomId: String?,
    onPick: (style: String?, customId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val installed = remember { SoundStore.get(context).sounds() }
    val installedPacks = remember { SoundPackStore.get(context).packs() }
    // Custom and Pack are left out of the style rows and offered below as the
    // sounds and packs themselves. Neither is a sound on its own — both are a
    // pointer to something installed — so a row that set the style and named
    // nothing saved a theme that could only ever play the system click, and
    // did it in preference to whatever the user had picked in Settings.
    val styles = KeySoundStyle.entries.filter {
        it != KeySoundStyle.CUSTOM && it != KeySoundStyle.PACK
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme_sound_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ThemeFontChoiceRow(
                    label = stringResource(R.string.theme_follow_settings_label),
                    family = null,
                    selected = currentStyle == null,
                ) { onPick(null, null) }
                for (style in styles) {
                    ThemeFontChoiceRow(
                        label = stringResource(keySoundStyleLabelRes(style)),
                        family = null,
                        selected = currentStyle == style.name && currentCustomId == null,
                    ) {
                        KeySoundPlayer.preview(context, style, PREVIEW_SOUND_VOLUME)
                        onPick(style.name, null)
                    }
                }
                for (sound in installed) {
                    ThemeFontChoiceRow(
                        label = sound.name,
                        family = null,
                        selected = currentStyle == KeySoundStyle.CUSTOM.name &&
                            namesSound(currentCustomId, sound.id, sound.name),
                    ) {
                        KeySoundPlayer.preview(
                            context, KeySoundStyle.CUSTOM, PREVIEW_SOUND_VOLUME, sound.id,
                        )
                        onPick(KeySoundStyle.CUSTOM.name, sound.id)
                    }
                }
                // Packs sit beside the sounds rather than behind a "Sound pack"
                // style, for the reason above: the pack *is* the choice. The
                // whole keystroke previews, since a pack that recorded the key
                // coming back up is only half itself on the way down.
                for (pack in installedPacks) {
                    ThemeFontChoiceRow(
                        label = pack.name,
                        family = null,
                        selected = currentStyle == KeySoundStyle.PACK.name &&
                            namesSound(currentCustomId, pack.id, pack.name),
                    ) {
                        KeySoundPlayer.previewStroke(
                            context, KeySoundStyle.PACK, PREVIEW_SOUND_VOLUME, pack.id,
                        )
                        onPick(KeySoundStyle.PACK.name, pack.id)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/** Loud enough to judge by, without reading the user's live volume setting. */
private const val PREVIEW_SOUND_VOLUME = 0.6f

/**
 * The five texture slots of the editor's key-texture section, each knowing
 * which [ThemeSpec] field it reads and writes.
 */
private enum class KeyTextureSlot(@StringRes val titleRes: Int, val fileTag: String) {
    NORMAL(R.string.theme_texture_normal_title, "tex"),
    MODIFIER(R.string.theme_texture_modifier_title, "tex_mod"),
    ENTER(R.string.theme_texture_enter_title, "tex_enter"),
    SPACE(R.string.theme_texture_space_title, "tex_space"),
    PRESSED(R.string.theme_texture_pressed_title, "tex_press"),
    POPUP(R.string.theme_texture_popup_title, "tex_popup"),
    ;

    fun pathIn(theme: ThemeSpec): String? = when (this) {
        NORMAL -> theme.keyTexture
        MODIFIER -> theme.keyTextureModifier
        ENTER -> theme.keyTextureEnter
        SPACE -> theme.keyTextureSpace
        PRESSED -> theme.keyTexturePressed
        POPUP -> theme.popupTexture
    }

    fun withPath(theme: ThemeSpec, path: String?): ThemeSpec = when (this) {
        NORMAL -> theme.copy(keyTexture = path)
        MODIFIER -> theme.copy(keyTextureModifier = path)
        ENTER -> theme.copy(keyTextureEnter = path)
        SPACE -> theme.copy(keyTextureSpace = path)
        PRESSED -> theme.copy(keyTexturePressed = path)
        POPUP -> theme.copy(popupTexture = path)
    }
}

/** The parts of the keyboard with a section of their own in the theme editor (#265, #769). */
private enum class ThemePart { TOOLBAR, STRIP, POPUP }

/**
 * One part of the keyboard's style, on the page under the pinned preview.
 *
 * It was a sheet that opened half-way (#265), on the reasoning that half-way
 * left the preview showing. It did until the sheet was dragged up to reach
 * its lower rows, and then covered the very keyboard it was styling, with a
 * scrim over the rest (#769). On the page the preview is pinned above it at
 * every scroll position; the section scrolls itself into view as it opens, so
 * pressing a key on the preview still lands on that key's rows.
 */
@Composable
private fun ThemePartSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    key(title) {
        ScrollAnchor(active = true) {
            Row(
                modifier = Modifier.padding(start = 32.dp, end = 8.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_close))
                }
            }
            // Out of the screen's staged entrance: that ledger hands places to
            // the groups the page composed as it opened, and a group arriving
            // long after would queue behind a wave that has already passed.
            CompositionLocalProvider(LocalScreenReveal provides null) {
                Column(modifier = Modifier.padding(bottom = 16.dp)) { content() }
            }
        }
    }
}

/**
 * The two popups a key raises, drawn in the theme under edit (#769): the
 * bubble a press puts over the key, and the alternates a hold opens, with one
 * entry lit the way the finger lights it. Static, on a patch of the board's
 * own fill, so the popup colours, shape, border and shadow can be judged
 * without holding a key on the miniature. The bubble is left out while key
 * popups are switched off, since the keyboard never draws one then.
 */
@Composable
private fun PopupStylePreview(settings: KeyboardSettings, themeId: String, bubbleShown: Boolean) {
    val previewSettings = remember(settings, themeId) {
        settings.copy(
            keyboardThemeId = themeId,
            autoTheme = settings.autoTheme.copy(enabled = false),
        )
    }
    KeyboardThemeProvider(previewSettings) {
        val kb = LocalKbTheme.current
        val shape = kb.popupShape()
        val highlight = LocalPopupHighlight.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(kb.board)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (bubbleShown) {
                Surface(
                    shape = shape,
                    color = kb.popup,
                    border = kb.popupSurfaceBorder(),
                    shadowElevation = kb.popupElevation,
                ) {
                    Text(
                        PopupPreviewBubble,
                        color = kb.popupText,
                        fontSize = 26.sp,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
            }
            Surface(
                shape = shape,
                color = kb.popup,
                border = kb.popupSurfaceBorder(),
                shadowElevation = kb.popupElevation,
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    PopupPreviewAlternates.forEachIndexed { index, text ->
                        val lit = index == PopupPreviewLit
                        Box(
                            modifier = Modifier
                                .then(if (lit) Modifier.popupHighlightBehind(highlight, shape, kb.popupSelected) else Modifier)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text,
                                color = if (lit && highlight != PopupHighlight.BORDER) kb.popupSelectedText else kb.popupText,
                                fontSize = 20.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The key the preview's bubble stands for, and the accents its hold would offer. */
private const val PopupPreviewBubble = "e"
private val PopupPreviewAlternates = listOf("é", "è", "ê", "ë", "ē")

/** The alternate the preview draws lit, as the finger would leave it. */
private const val PopupPreviewLit = 1

/**
 * The strip over the preview while the editor is picking (#265): which grid
 * the keyboard shows, since every key on it now picks rather than switches,
 * and the toolbar and the strip as parts to pick in their own right.
 *
 * The typing layers are the ones the keyboard can reach from the letters; the
 * panels are every panel that is a grid of keys, the same set the layout
 * editor lists, named the way it names them.
 */
/** [PickBar]'s several-keys mode: whether it is on, the keys picked so far, and its two actions. */
@Immutable
private class SeveralKeys(
    val on: Boolean,
    val ids: List<String>,
    val onToggle: (Boolean) -> Unit,
    val onStyle: () -> Unit,
)

@Composable
private fun PickBar(
    settings: LiveSettings,
    sandbox: MutableState<ThemePreviewSandbox>,
    onPart: (ThemePart) -> Unit,
    onDone: () -> Unit,
    several: SeveralKeys,
) {
    val box = sandbox.value
    val activeLayoutId = settings.watch { it.activeLayoutId }
    val customs = settings.watch { it.customLayouts }
    val layoutId = box.layoutId ?: activeLayoutId
    val hasFn = remember(customs, layoutId) { resolveLayout(customs, layoutId).layer(LayoutLayer.FN) != null }
    val layers = remember(hasFn) {
        listOfNotNull(
            LayoutLayer.LETTERS to LayoutMode.LETTERS,
            LayoutLayer.SYMBOLS to LayoutMode.SYMBOLS,
            LayoutLayer.SYMBOLS_SHIFTED to LayoutMode.SYMBOLS_SHIFTED,
            (LayoutLayer.FN to LayoutMode.FN).takeIf { hasFn },
        )
    }
    val panels = remember {
        PanelKind.entries.filter { it.shipped }.mapNotNull { kind ->
            PanelMode.entries.firstOrNull { it.layoutKind == kind }?.let { kind to it }
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // With several keys on, the line says which ones are gathered, as
            // the preview does not mark them.
            val names = several.ids.map { keyOverrideDisplayName(it) }
            Text(
                when {
                    !several.on -> stringResource(R.string.theme_pick_hint)
                    names.isEmpty() -> stringResource(R.string.theme_pick_several_hint)
                    else -> names.joinToString(", ")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (several.on && several.ids.isNotEmpty()) {
                TextButton(onClick = several.onStyle) { Text(stringResource(R.string.theme_pick_several_style)) }
            } else {
                TextButton(onClick = onDone) { Text(stringResource(CommonR.string.common_done)) }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                FilterChip(
                    selected = several.on,
                    onClick = { several.onToggle(!several.on) },
                    label = { Text(stringResource(R.string.theme_pick_several_chip), maxLines = 1) },
                )
            }
            items(layers) { (layer, mode) ->
                FilterChip(
                    selected = box.panel == PanelMode.NONE && box.layoutMode == mode,
                    onClick = { sandbox.value = sandbox.value.showingLayer(mode) },
                    label = { Text(stringResource(layerTitleRes(layer)), maxLines = 1) },
                )
            }
            items(panels) { (kind, mode) ->
                FilterChip(
                    selected = box.panel == mode,
                    onClick = { sandbox.value = sandbox.value.showingPanel(mode) },
                    label = { Text(stringResource(panelTitleRes(kind)), maxLines = 1) },
                )
            }
            // The two parts that are not keys, as chips with the pencil the
            // issue asked for: pressing them on the preview works too, but the
            // strip is not on screen until there is something on it.
            item {
                PartChip(stringResource(R.string.theme_toolbar_section_title)) { onPart(ThemePart.TOOLBAR) }
            }
            item {
                PartChip(stringResource(R.string.theme_strip_sheet_title)) { onPart(ThemePart.STRIP) }
            }
            item {
                PartChip(stringResource(R.string.theme_popup_part_title)) { onPart(ThemePart.POPUP) }
            }
        }
    }
}

@Composable
private fun PartChip(title: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(title, maxLines = 1) },
        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
    )
}

/**
 * The special keys the per-key style editor offers, with the id convention the
 * keyboard resolves (`keyOverrideId`): the action's name in uppercase.
 */
private val specialOverrideKeys = listOf(
    "ENTER", "SPACE", "SHIFT", "DELETE", "SYMBOLS", "EMOJI", "LANGUAGESWITCH",
)

/**
 * How an override id reads in the editor list: `A` for a letter, `Enter` for a
 * special, and the operation or tool's own name for a key that carries one
 * (`EDIT_LEFT` as "Left", `TOOL_CLIPBOARD` as "Clipboard", #265).
 */
@Composable
private fun keyOverrideDisplayName(id: String): String {
    if (id.length <= 2 && id.none { it.isUpperCase() }) return id.uppercase()
    val param = id.substringAfter('_', missingDelimiterValue = "")
    val named = when (id.substringBefore('_')) {
        "EDIT" -> TextEditAction.entries.firstOrNull { it.name == param }
            ?.let { stringResource(textEditActionTitle(it)) }
        "TOOL" -> ToolbarTool.entries.firstOrNull { it.name == param }
            ?.let { stringResource(toolTitle(it)) }
        else -> null
    }
    return named ?: humanisedOverrideId(id)
}

/** Picks which key gets its own style: type a letter, or choose a special key. */
@Composable
private fun AddKeyOverrideDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme_key_override_add_action)) },
        text = {
            Column {
                Text(stringResource(R.string.theme_key_override_add_body))
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(2) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.theme_key_override_letter_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                for (special in specialOverrideKeys) {
                    Text(
                        keyOverrideDisplayName(special),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAdd(special) }
                            .padding(vertical = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(text.trim().lowercase()) },
                enabled = text.isNotBlank(),
            ) { Text(stringResource(CommonR.string.common_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * One key's own style: its colours, its texture, the burst it throws and how
 * its label is drawn (issue #107).
 *
 * Every row is nullable and reads "Automatic" until it is set, because the
 * whole point of the sheet is that a key says what it does *differently* — a
 * dialog of filled-in values would be a second theme editor, and a key that
 * silently pinned the theme's current colour would stop following it.
 */
@Composable
private fun KeyOverrideDialog(
    id: String,
    /** The picked key's own name, when it was picked on the preview; null names it by [id]. */
    title: String?,
    look: OpenLook,
    /** Off while key popups are, which is what hides the two popup colours. */
    popupsShown: Boolean,
    /** Off under reduce motion, which is what hides the press effect. */
    effectsShown: Boolean,
    onChange: (KeyOverride) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val override = look.watch { it.keyOverrides[id] ?: KeyOverride() }
    val theme = look.watch { it }
    var shapePickerOpen by rememberSaveable(id) { mutableStateOf(false) }
    val texturePicker = rememberLauncherForActivityResult(
        PickPicture()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCancellable {
                    val path = importKeyOverrideTexture(context, theme.id, id, uri)
                    if (path != null) {
                        onChange(override.copy(texture = path))
                    }
                }
            }
        }
    }
    if (shapePickerOpen) {
        // Drawn at the radius this key will have: its own where it has one,
        // else the board's. The shapes that need their own (circle, pill)
        // read no radius at all.
        KeyShapePickerDialog(
            selected = keyShapeKindOrNull(override.shape),
            radiusDp = override.cornerRadiusDp ?: theme.keyCornerRadiusDp ?: 8,
            title = R.string.theme_key_override_shape_title,
            onAuto = {
                onChange(override.copy(shape = null))
                shapePickerOpen = false
            },
            onPick = {
                onChange(override.copy(shape = it.name))
                shapePickerOpen = false
            },
            onDismiss = { shapePickerOpen = false },
            offerNone = true,
        )
    }
    // A sheet rather than a dialog (#265): it leaves the pinned preview in
    // sight above it, so the key changes under the user's eyes as they pick.
    ThemePartSheet(
        title = title ?: keyOverrideDisplayName(id),
        onDismiss = onDismiss,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            NullableColorRow(
                R.string.theme_key_background_title,
                override.background, fallback = theme.keyBackground,
                supportsAlpha = true,
                onChange = { onChange(override.copy(background = it)) },
            )
            NullableColorRow(
                R.string.theme_key_text_title,
                override.text, fallback = theme.keyText,
                onChange = { onChange(override.copy(text = it)) },
            )
            NullableColorRow(
                R.string.theme_key_override_pressed_text_title,
                override.pressedText, fallback = override.text ?: theme.pressedKeyText ?: theme.keyText,
                onChange = { onChange(override.copy(pressedText = it)) },
            )
            NullableColorRow(
                R.string.theme_hint_text_title,
                override.hint, fallback = theme.hintText ?: theme.keyText,
                onChange = { onChange(override.copy(hint = it)) },
            )
            NullableColorRow(
                R.string.theme_key_border_title,
                override.border, fallback = theme.keyBorderColor ?: theme.keyText,
                onChange = { onChange(override.copy(border = it)) },
            )
            // The face as a gradient: a red-to-crimson enter key, a space bar
            // that fades. Turned on, it starts from the colour the key has
            // now and shades it darker, so the first look is a gentle one.
            val faceStart = override.background ?: theme.keyBackground
            ToggleSetting(
                title = R.string.theme_key_override_gradient_title,
                subtitle = null,
                checked = override.gradient != null,
                info = stringResource(R.string.theme_key_override_gradient_info),
            ) { on ->
                onChange(
                    override.copy(
                        gradient = if (on) {
                            GradientSpec(listOf(faceStart, faceStart.shaded(0.7f)), GradientType.LINEAR, 90f)
                        } else {
                            null
                        },
                    ),
                )
            }
            override.gradient?.let { gradient ->
                ColorRow(
                    R.string.theme_key_override_gradient_start_title,
                    gradient.colors.firstOrNull() ?: faceStart,
                    supportsAlpha = true,
                ) { c ->
                    onChange(override.copy(gradient = gradient.copy(colors = listOf(c) + gradient.colors.drop(1).ifEmpty { listOf(c) })))
                }
                ColorRow(
                    R.string.theme_key_override_gradient_end_title,
                    gradient.colors.lastOrNull() ?: faceStart,
                    supportsAlpha = true,
                ) { c ->
                    onChange(override.copy(gradient = gradient.copy(colors = gradient.colors.dropLast(1).ifEmpty { listOf(c) } + c)))
                }
                SliderRow(
                    R.string.theme_key_override_gradient_angle_title,
                    value = gradient.angleDeg.mod(360f).coerceIn(0f, 345f),
                    range = 0f..345f,
                    display = { "${it.roundToInt()}°" },
                ) { v -> onChange(override.copy(gradient = gradient.copy(angleDeg = (v / 15f).roundToInt() * 15f))) }
            }
            NullableColorRow(
                R.string.theme_key_override_glow_title,
                override.glow, fallback = theme.accent,
                supportsAlpha = true,
                onChange = { glow -> onChange(override.copy(glow = glow, glowDp = if (glow == null) null else override.glowDp)) },
            )
            if (override.glow != null) {
                SliderRow(
                    R.string.theme_key_override_glow_size_title,
                    value = override.glowDp ?: DEFAULT_KEY_GLOW_DP,
                    range = KEY_GLOW_RANGE,
                    display = { "${it.roundToInt()} dp" },
                ) { v -> onChange(override.copy(glowDp = v.roundToInt().toFloat())) }
            }
            NullableColorRow(
                R.string.theme_key_override_pressed_glow_title,
                override.pressedGlow, fallback = override.glow ?: theme.accent,
                supportsAlpha = true,
                onChange = { onChange(override.copy(pressedGlow = it)) },
            )
            // The two that need a glow to work on: at rest, held, or both.
            if (override.glow != null || override.pressedGlow != null) {
                SliderRow(
                    R.string.theme_key_override_pressed_glow_strength_title,
                    value = override.pressedGlowStrength ?: 1f,
                    range = KEY_PRESSED_GLOW_STRENGTH_RANGE,
                    display = { "${(it * 100).roundToInt()}%" },
                    info = stringResource(R.string.theme_key_override_pressed_glow_strength_info),
                ) { v ->
                    val snapped = (v * 20f).roundToInt() / 20f
                    onChange(override.copy(pressedGlowStrength = snapped.takeIf { it != 1f }))
                }
                SliderRow(
                    R.string.theme_key_override_glow_spill_title,
                    value = override.glowSpill ?: 0f,
                    range = 0f..1f,
                    display = { "${(it * 100).roundToInt()}%" },
                    info = stringResource(R.string.theme_key_override_glow_spill_info),
                ) { v ->
                    val snapped = (v * 20f).roundToInt() / 20f
                    onChange(override.copy(glowSpill = snapped.takeIf { it > 0f }))
                }
            }
            if (popupsShown) {
                NullableColorRow(
                    R.string.theme_popup_background_title,
                    override.popupBackground,
                    fallback = theme.popupBackground ?: theme.keyBackground,
                    onChange = { onChange(override.copy(popupBackground = it)) },
                )
                NullableColorRow(
                    R.string.theme_popup_text_title,
                    override.popupText, fallback = theme.popupText ?: theme.keyText,
                    onChange = { onChange(override.copy(popupText = it)) },
                )
            }
            WmRow(
                title = stringResource(R.string.theme_key_override_texture_title),
                subtitle = stringResource(
                    if (override.texture != null) {
                        R.string.theme_texture_set_label
                    } else {
                        R.string.theme_key_override_texture_unset
                    },
                ),
                leading = { ImageThumb(override.texture) },
                trailing = {
                    if (override.texture != null) {
                        IconButton(
                            onClick = {
                                onChange(override.copy(texture = null))
                            },
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription =
                                    stringResource(CommonR.string.common_remove),
                            )
                        }
                    }
                },
                onClick = {
                    texturePicker.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
            )
            if (effectsShown) {
                // Only the drawn kinds: a per-key image set would be a
                // transport and memory cost out of proportion to the
                // feature. See KeyOverride.effect.
                val kinds = KeyEffectKind.entries.filter { it != KeyEffectKind.CUSTOM_IMAGE }
                ChoiceControl(
                    options = listOf<KeyEffectKind?>(null).plus(kinds).map { kind ->
                        kind to when (kind) {
                            null -> stringResource(CommonR.string.common_auto)
                            KeyEffectKind.STARS ->
                                stringResource(R.string.theme_effect_stars_label)
                            KeyEffectKind.HEARTS ->
                                stringResource(R.string.theme_effect_hearts_label)
                            KeyEffectKind.SPARKLE ->
                                stringResource(R.string.theme_effect_sparkle_label)
                            KeyEffectKind.CONFETTI ->
                                stringResource(R.string.theme_effect_confetti_label)
                            else -> stringResource(R.string.theme_effect_emoji_label)
                        }
                    },
                    selected = override.effectKind,
                    modifier = Modifier.padding(vertical = 8.dp),
                    label = stringResource(R.string.theme_key_override_effect_label),
                ) { kind -> onChange(override.copy(effect = kind?.name)) }
                if (override.effectKind == KeyEffectKind.EMOJI) {
                    // Local state while typing, for the reason the theme's
                    // own emoji field keeps it: the DataStore echo would
                    // scramble the caret mid-edit.
                    var emoji by remember(id) { mutableStateOf(override.effectParam.orEmpty()) }
                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { text ->
                            val clipped = text.take(16)
                            emoji = clipped
                            onChange(override.copy(effectParam = clipped))
                        },
                        singleLine = true,
                        label = {
                            Text(stringResource(R.string.theme_effect_emoji_field_label))
                        },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
            }
            WmRow(
                title = stringResource(R.string.theme_key_override_shape_title),
                icon = SettingsRowIcons[R.string.theme_key_override_shape_title],
                subtitle = keyShapeKindOrNull(override.shape)?.let { keyShapeName(it) }
                    ?: stringResource(CommonR.string.common_auto),
                onClick = { shapePickerOpen = true },
            )
            ToggleSetting(
                title = R.string.theme_key_override_radius_title,
                subtitle = override.cornerRadiusDp?.let { "$it dp" } ?: stringResource(CommonR.string.common_auto),
                checked = override.cornerRadiusDp != null,
                info = stringResource(R.string.theme_key_override_radius_info),
            ) { on -> onChange(override.copy(cornerRadiusDp = if (on) theme.keyCornerRadiusDp ?: 8 else null)) }
            override.cornerRadiusDp?.let { radius ->
                SliderRow(
                    R.string.theme_key_override_radius_title,
                    value = radius.toFloat(),
                    range = KEY_OVERRIDE_RADIUS_RANGE.first.toFloat()..KEY_OVERRIDE_RADIUS_RANGE.last.toFloat(),
                    display = { "${it.roundToInt()} dp" },
                ) { onChange(override.copy(cornerRadiusDp = it.roundToInt())) }
            }
            ChoiceControl(
                options = listOf(
                    null to stringResource(CommonR.string.common_auto),
                    false to stringResource(CommonR.string.common_off),
                    true to stringResource(CommonR.string.common_on),
                ),
                selected = override.bold,
                modifier = Modifier.padding(vertical = 8.dp),
                label = stringResource(R.string.theme_key_override_bold_label),
            ) { bold -> onChange(override.copy(bold = bold)) }
            // Only on a glass theme: elsewhere there is no glass to opt into.
            if (theme.frost?.enabled == true) {
                ChoiceControl(
                    options = listOf(
                        null to stringResource(CommonR.string.common_auto),
                        false to stringResource(CommonR.string.common_off),
                        true to stringResource(CommonR.string.common_on),
                    ),
                    selected = override.glass,
                    modifier = Modifier.padding(vertical = 8.dp),
                    label = stringResource(R.string.theme_key_override_glass_label),
                ) { glass -> onChange(override.copy(glass = glass)) }
            }
            ToggleSetting(
                title = R.string.theme_key_override_label_size_title,
                subtitle = override.labelScale?.let { "${(it * 100).toInt()}%" }
                    ?: stringResource(CommonR.string.common_auto),
                checked = override.labelScale != null,
                info = stringResource(R.string.theme_key_override_label_size_info),
            ) { on -> onChange(override.copy(labelScale = if (on) 1f else null)) }
            override.labelScale?.let { scale ->
                SliderRow(
                    R.string.theme_key_override_label_size_title,
                    value = scale,
                    range = KEY_OVERRIDE_LABEL_SCALE_RANGE,
                    display = { "${(it * 100).toInt()}%" },
                ) { onChange(override.copy(labelScale = (it * 20).toInt() / 20f)) }
            }
            KeyOverrideFontAxes(theme, override, onChange)
        }
    }
}

/**
 * One key's own font axes, for a theme whose key font is variable: a heavier
 * Enter, a narrower space bar. A slider the key has not moved shows the
 * theme's value, and only the axes that were moved are stored, so the rest
 * keep following the theme.
 */
@Composable
private fun KeyOverrideFontAxes(theme: ThemeSpec, override: KeyOverride, onChange: (KeyOverride) -> Unit) {
    if (!fontAxesSupported) return
    val lookup = rememberFontAxes(theme.fontId ?: KeyboardFonts.DEFAULT_ID)
    val variations = (lookup as? AxesLookup.Variable)?.variations ?: return
    val own = override.fontAxes.orEmpty()
    val base = theme.fontAxes?.keys.orEmpty()
    WmRow(
        title = stringResource(R.string.theme_key_override_axes_title),
        subtitle = stringResource(R.string.theme_key_override_axes_body),
        icon = SettingsRowIcons[R.string.fonts_axes_title],
    )
    for (axis in variations.axes.filter { !it.hidden }) {
        SliderRow(
            title = axis.name.ifBlank { axis.tag },
            value = own[axis.tag] ?: base[axis.tag] ?: variations.restValue(axis.tag, 500) ?: axis.default,
            range = axis.min..axis.max,
            display = { formatAxisValue(axis, it) },
        ) { v -> onChange(override.copy(fontAxes = own + (axis.tag to axis.clamp(v)))) }
    }
    if (own.isNotEmpty()) {
        WmRow(
            title = stringResource(R.string.fonts_axes_reset_title),
            icon = SettingsRowIcons[R.string.fonts_axes_reset_title],
            onClick = { onChange(override.copy(fontAxes = null)) },
        )
    }
}

/**
 * Copies a picked image into the theme-images folder as one key's texture.
 * The same downscale the class textures get — a key is a few dozen dp either
 * way — with the override's id in the filename so two keys never collide.
 */
private fun importKeyOverrideTexture(
    context: android.content.Context,
    themeId: String,
    overrideId: String,
    uri: android.net.Uri,
): String? {
    val tag = "keytex_" + pictureFileTag(overrideId)
    return importThemeImage(context, "${themeId}_$tag", uri)
}

/**
 * One sticker's placement, adjusted over a live preview: the miniature
 * keyboard at the top draws the decal exactly where the sliders put it.
 */
@Composable
private fun DecalDialog(
    look: OpenLook,
    decalId: String,
    onChange: (DecalSpec) -> Unit,
    onDismiss: () -> Unit,
) {
    // The whole look, since the dialog draws it as its preview.
    val theme = look.watch { it }
    val decal = theme.decals.firstOrNull { it.id == decalId } ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme_decal_section_title)) },
        text = {
            // The dialog's own width, not the screen's: the slider rows put a
            // short name beside the slider only where it fits (#1324).
            RowsAtOwnWidth {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ThemePreview(theme, animatedBadge = false)
                Spacer(Modifier.height(8.dp))
                SliderRow(
                    R.string.theme_decal_x_title,
                    value = decal.x,
                    range = 0f..1f,
                    display = { "${(it * 100).toInt()}%" },
                ) { onChange(decal.copy(x = (it * 100).toInt() / 100f)) }
                SliderRow(
                    R.string.theme_decal_y_title,
                    value = decal.y,
                    range = 0f..1f,
                    display = { "${(it * 100).toInt()}%" },
                ) { onChange(decal.copy(y = (it * 100).toInt() / 100f)) }
                SliderRow(
                    R.string.theme_decal_size_title,
                    value = decal.scale,
                    range = 0.05f..0.8f,
                    display = { "${(it * 100).toInt()}%" },
                ) { onChange(decal.copy(scale = (it * 100).toInt() / 100f)) }
                SliderRow(
                    R.string.theme_decal_rotation_title,
                    value = decal.rotationDeg,
                    range = -180f..180f,
                    display = { "${it.toInt()}°" },
                ) { onChange(decal.copy(rotationDeg = it.toInt().toFloat())) }
                SliderRow(
                    R.string.theme_image_opacity_title,
                    value = decal.opacity,
                    range = 0.1f..1f,
                    display = { "${(it * 100).toInt()}%" },
                ) { onChange(decal.copy(opacity = (it * 100).toInt() / 100f)) }
            }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_done)) }
        },
    )
}

/**
 * Decodes [uri] sampled down, scales it to [maxPx] on its longest edge, and
 * writes it as PNG under [fileName] in the theme-images folder. Returns the
 * path, or null when the image cannot be read.
 *
 * The sampling is the point. Every importer here used to `decodeStream` the
 * picked picture **whole** and only then ask whether it was too big — one
 * allocation of width x height x 4 bytes, which for an ordinary 12 MP phone
 * photo is 48 MB and for a 108 MP one is over 400 MB, in the process that also
 * draws the keyboard, to end up storing 512 px (or 192 for a particle). Reading
 * the bounds first costs a second open of the stream and nothing else. The
 * sample stops while the long edge still covers [maxPx], so the scale that
 * follows loses nothing.
 */
internal fun importScaledThemeImage(
    context: android.content.Context,
    uri: android.net.Uri,
    maxPx: Int,
    fileName: String,
): String? = runCatching {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.requireInputStream(uri).use { input ->
        android.graphics.BitmapFactory.decodeStream(input, null, bounds)
    }
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) return null
    var sample = 1
    while (longest / (sample * 2) >= maxPx) sample *= 2
    val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    val source = context.contentResolver.requireInputStream(uri).use { input ->
        android.graphics.BitmapFactory.decodeStream(input, null, options)
    } ?: return null
    val decoded = maxOf(source.width, source.height)
    val scaled = if (decoded > maxPx) {
        val scale = maxPx.toFloat() / decoded
        android.graphics.Bitmap.createScaledBitmap(
            source,
            maxOf(1, (source.width * scale).toInt()),
            maxOf(1, (source.height * scale).toInt()),
            true,
        )
    } else {
        source
    }
    val file = File(themeImagesDir(context), fileName)
    file.outputStream().use { out ->
        scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
    }
    if (scaled != source) source.recycle()
    scaled.recycle()
    file.absolutePath
}.getOrNull()

/**
 * Copies a picked sticker into the theme-images folder, downscaled like a key
 * texture and kept as PNG so its transparency survives.
 */
private fun importDecalImage(
    context: android.content.Context,
    themeId: String,
    decalId: String,
    uri: android.net.Uri,
): String? = importScaledThemeImage(
    context = context,
    uri = uri,
    maxPx = KEY_TEXTURE_IMPORT_PX,
    fileName = "${themeId}_decal_$decalId.img",
)

/** Longest edge a press-effect particle image is stored at. */
private const val EFFECT_IMAGE_IMPORT_PX = 192

/**
 * Copies a picked particle image into the theme-images folder, small — a
 * particle is a few dozen dp — and as PNG so its transparency survives.
 */
private fun importEffectImage(
    context: android.content.Context,
    themeId: String,
    uri: android.net.Uri,
): String? = importScaledThemeImage(
    context = context,
    uri = uri,
    maxPx = EFFECT_IMAGE_IMPORT_PX,
    fileName = "${themeId}_fx_${System.currentTimeMillis()}.img",
)

/** Longest edge a texture is stored at. A key never draws bigger than this. */
private const val KEY_TEXTURE_IMPORT_PX = 512

/**
 * Copies a picked texture into the theme-images folder, downscaled to at most
 * [KEY_TEXTURE_IMPORT_PX] on its longest edge — a camera photo per key would
 * bloat every export for pixels no key can show. Compressed as PNG so pixel
 * art (the most likely texture) and alpha both survive. Null when the image
 * cannot be read.
 */
private fun importKeyTexture(
    context: android.content.Context,
    themeId: String,
    slot: KeyTextureSlot,
    uri: android.net.Uri,
): String? = importThemeImage(context, "${themeId}_${slot.fileTag}", uri)

/**
 * Copies a picked image into the theme-images folder, downscaled to
 * [KEY_TEXTURE_IMPORT_PX] on its longest edge and kept as PNG so transparency
 * survives. [namePrefix] names the file; the timestamp after it is what keeps
 * a replacement from being read out of the bitmap cache.
 */
private fun importThemeImage(
    context: android.content.Context,
    namePrefix: String,
    uri: android.net.Uri,
): String? = importScaledThemeImage(
    context = context,
    uri = uri,
    maxPx = KEY_TEXTURE_IMPORT_PX,
    fileName = "${namePrefix}_${System.currentTimeMillis()}.img",
)

/** Opens a credit link in the browser. Failure is not worth a message. */
private fun openLink(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, url.toUri()))
    }
}

// ---- gradient editor ----

/**
 * Toggleable gradient block: on/off switch, gradient type, angle, and 2–4
 * color stops (each with alpha). A live strip previews the result.
 */
@Composable
private fun GradientEditor(
    @StringRes title: Int,
    subtitle: String,
    gradient: GradientSpec?,
    defaultGradient: GradientSpec,
    onChange: (GradientSpec?) -> Unit,
) {
    ToggleSetting(title = title, subtitle = subtitle, checked = gradient != null) { on ->
        onChange(if (on) defaultGradient else null)
    }
    if (gradient == null) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .background(gradient.brush()),
    )
    ChoiceControl(
        options = GradientType.entries.map { type ->
            type to when (type) {
                GradientType.LINEAR -> stringResource(R.string.theme_gradient_linear_label)
                GradientType.RADIAL -> stringResource(R.string.theme_gradient_radial_label)
                GradientType.SWEEP -> stringResource(R.string.theme_gradient_sweep_label)
            }
        },
        selected = gradient.type,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        label = stringResource(R.string.theme_gradient_type_label),
        detail = { type -> ChoiceDetail(stringResource(gradientTypeDescRes(type))) },
    ) { type -> onChange(gradient.copy(type = type)) }
    if (gradient.type != GradientType.RADIAL) {
        SliderRow(
            R.string.theme_gradient_angle_title,
            value = gradient.angleDeg,
            range = 0f..360f,
            display = { "${it.toInt()}°" },
        ) { onChange(gradient.copy(angleDeg = it.toInt().toFloat())) }
    }
    gradient.colors.forEachIndexed { index, stop ->
        val stopTitle = stringResource(R.string.theme_gradient_color_title, index + 1)
        ColorRow(
            stopTitle,
            stop,
            supportsAlpha = true,
            icon = SettingsRowIcons[R.string.theme_gradient_color_title],
        ) { picked ->
            onChange(
                gradient.copy(
                    colors = gradient.colors.toMutableList().also { it[index] = picked },
                )
            )
        }
    }
    Row(modifier = Modifier.padding(horizontal = 16.dp)) {
        if (gradient.colors.size < 4) {
            TextButton(onClick = {
                onChange(gradient.copy(colors = gradient.colors + gradient.colors.last()))
            }) { Text(stringResource(R.string.theme_gradient_add_color_action)) }
        }
        if (gradient.colors.size > 2) {
            TextButton(onClick = {
                onChange(gradient.copy(colors = gradient.colors.dropLast(1)))
            }) { Text(stringResource(R.string.theme_gradient_delete_color_action)) }
        }
    }
}

// ---- image cropper ----

/** The uncropped picture a cropped background was cut from, kept beside it. */
private fun cropOriginalOf(path: String): File = File(path + CROP_ORIGINAL_SUFFIX)

/** Where the last crop's frame sat in [cropOriginalOf], kept beside it. */
private fun cropFrameOf(path: String): File = File(path + CROP_FRAME_SUFFIX)

/**
 * The last crop: the ratio option it was made with and its rectangle, as
 * fractions of the original so a different decode size does not move it.
 */
private data class CropFrame(
    val aspect: Float,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    fun encode(): String = "$aspect $left $top $width $height"

    companion object {
        fun decode(text: String): CropFrame? {
            val parts = text.trim().split(' ').mapNotNull { it.toFloatOrNull() }
            if (parts.size != 5) return null
            val (aspect, left, top, width, height) = parts
            if (width <= 0f || height <= 0f) return null
            return CropFrame(aspect, left, top, width, height)
        }
    }
}

/**
 * Pinch/drag cropper. The frame is the crop; the image pans and zooms under
 * it (cover-scaled, so the frame is always filled). Confirming maps the
 * frame back into bitmap coordinates and writes a new image file.
 *
 * It always works on the uncropped picture. The first crop copies the source
 * beside the result ([cropOriginalOf]) and every later one starts from that
 * copy, so a second crop can move to a part the first one cut away; the frame
 * it was left at ([cropFrameOf]) is where the dialog opens next time.
 */
@Composable
private fun CropImageDialog(
    path: String,
    landscape: Boolean,
    onCropped: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = remember(path) { cropOriginalOf(path).takeIf { it.isFile } ?: File(path) }
    val savedFrame = remember(path) {
        runCatching { cropFrameOf(path).takeIf { it.isFile }?.readText() }.getOrNull()
            ?.let { CropFrame.decode(it) }
    }
    // The shape the image is actually drawn into, measured by the keyboard.
    val keyboardAspect = remember(landscape) {
        KeyboardBoardShape.aspect(context, landscape) ?: FALLBACK_KEYBOARD_ASPECT
    }
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, source) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                // Downsample huge photos; a keyboard background never needs
                // more than ~2048 px on a side.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(source.path, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 2048 || bounds.outHeight / (sample * 2) >= 2048) {
                    sample *= 2
                }
                BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    var aspect by rememberSaveable(path) { mutableFloatStateOf(savedFrame?.aspect ?: KEYBOARD_CROP_ASPECT) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }
    // Applied once, at the first layout of the frame it was saved for.
    var pendingRestore by remember(path) { mutableStateOf(savedFrame) }

    fun coverScale(bmp: android.graphics.Bitmap): Float =
        if (frame == IntSize.Zero) 1f
        else max(frame.width / bmp.width.toFloat(), frame.height / bmp.height.toFloat())

    fun clampOffset(o: Offset, bmp: android.graphics.Bitmap, z: Float): Offset {
        val s = coverScale(bmp) * z
        val maxX = ((bmp.width * s - frame.width) / 2f).coerceAtLeast(0f)
        val maxY = ((bmp.height * s - frame.height) / 2f).coerceAtLeast(0f)
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    // Zoom and pan that put the frame back over the saved rectangle: the same
    // width, centred on the same point. The board may have changed shape since,
    // so the height follows the frame and the clamp keeps it on the picture.
    fun restore(saved: CropFrame, bmp: android.graphics.Bitmap) {
        val cover = coverScale(bmp)
        val s = frame.width / (saved.width * bmp.width)
        zoom = (s / cover).coerceIn(1f, 6f)
        val scaled = cover * zoom
        val centreX = (saved.left + saved.width / 2f) * bmp.width
        val centreY = (saved.top + saved.height / 2f) * bmp.height
        offset = clampOffset(
            Offset((bmp.width / 2f - centreX) * scaled, (bmp.height / 2f - centreY) * scaled),
            bmp,
            zoom,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme_crop_image_title)) },
        text = {
            Column {
                val bmp = bitmap
                // Free resolves to the source image's own ratio, so the
                // crop frame matches the picture and nothing is cut.
                val effectiveAspect = when {
                    aspect == KEYBOARD_CROP_ASPECT -> keyboardAspect
                    aspect == FREE_CROP_ASPECT && bmp != null ->
                        bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                    aspect == FREE_CROP_ASPECT -> keyboardAspect
                    else -> aspect
                }
                if (bmp == null) {
                    Text(
                        stringResource(CommonR.string.common_loading),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(effectiveAspect)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black)
                            .onGloballyPositioned {
                                if (frame != it.size) {
                                    frame = it.size
                                    val saved = pendingRestore
                                    if (saved != null) {
                                        pendingRestore = null
                                        restore(saved, bmp)
                                    } else {
                                        offset = clampOffset(offset, bmp, zoom)
                                    }
                                }
                            }
                            .pointerInput(bmp, effectiveAspect) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    zoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                                    offset = clampOffset(offset + pan, bmp, zoom)
                                }
                            },
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val s = coverScale(bmp) * zoom
                            val w = (bmp.width * s).roundToInt()
                            val h = (bmp.height * s).roundToInt()
                            drawImage(
                                image = bmp.asImageBitmap(),
                                dstOffset = IntOffset(
                                    ((size.width - w) / 2f + offset.x).roundToInt(),
                                    ((size.height - h) / 2f + offset.y).roundToInt(),
                                ),
                                dstSize = IntSize(w, h),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    ChoiceControl(
                        options = listOf(
                            KEYBOARD_CROP_ASPECT to stringResource(R.string.theme_crop_ratio_keyboard_label),
                            1.7f to stringResource(R.string.theme_crop_ratio_wide_label),
                            1f to stringResource(R.string.theme_crop_ratio_square_label),
                            // A split or a floating keyboard is none of the
                            // three, so every preset cropped away something the
                            // user wanted. Free keeps the picture's own shape.
                            FREE_CROP_ASPECT to stringResource(R.string.theme_crop_ratio_free_label),
                        ),
                        selected = aspect,
                        label = stringResource(R.string.theme_crop_ratio_label),
                        detail = { ratio ->
                            ChoiceDetail(
                                icon = when (ratio) {
                                    FREE_CROP_ASPECT -> Icons.Outlined.CropFree
                                    1f -> Icons.Outlined.CropSquare
                                    KEYBOARD_CROP_ASPECT -> Icons.Outlined.Keyboard
                                    else -> Icons.Outlined.Crop169
                                },
                            )
                        },
                    ) { value ->
                        aspect = value
                        zoom = 1f
                        offset = Offset.Zero
                        pendingRestore = null
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = bitmap != null && frame != IntSize.Zero && !saving,
                onClick = {
                    val bmp = bitmap ?: return@TextButton
                    saving = true
                    val chosenAspect = aspect
                    scope.launch(Dispatchers.IO) {
                        val saved = runCatching {
                            val s = coverScale(bmp) * zoom
                            val srcW = (frame.width / s).roundToInt().coerceIn(1, bmp.width)
                            val srcH = (frame.height / s).roundToInt().coerceIn(1, bmp.height)
                            val srcLeft = ((bmp.width - srcW) / 2f - offset.x / s)
                                .roundToInt().coerceIn(0, bmp.width - srcW)
                            val srcTop = ((bmp.height - srcH) / 2f - offset.y / s)
                                .roundToInt().coerceIn(0, bmp.height - srcH)
                            val cropped = android.graphics.Bitmap.createBitmap(bmp, srcLeft, srcTop, srcW, srcH)
                            val file = File(themeImagesDir(context), "crop_${System.currentTimeMillis()}.img")
                            file.outputStream().use { out ->
                                cropped.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                            }
                            if (cropped !== bmp) cropped.recycle()
                            // Keep the uncropped picture with the result. A
                            // copy, not a move: the theme still points at the
                            // old file until the caller's write lands.
                            source.copyTo(cropOriginalOf(file.absolutePath), overwrite = true)
                            cropFrameOf(file.absolutePath).writeText(
                                CropFrame(
                                    aspect = chosenAspect,
                                    left = srcLeft / bmp.width.toFloat(),
                                    top = srcTop / bmp.height.toFloat(),
                                    width = srcW / bmp.width.toFloat(),
                                    height = srcH / bmp.height.toFloat(),
                                ).encode(),
                            )
                            file.absolutePath
                        }.getOrNull()
                        withContext(Dispatchers.Main) {
                            saving = false
                            if (saved != null) onCropped(saved) else onDismiss()
                        }
                    }
                },
            ) {
                Text(
                    stringResource(
                        if (saving) R.string.theme_crop_saving_progress else R.string.theme_crop_action
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

// ---- small building blocks ----

/** The board effect's colour rows, in slot order. */
private val BOARD_EFFECT_COLOR_TITLES = listOf(
    R.string.theme_board_effect_color_title,
    R.string.theme_board_effect_color2_title,
    R.string.theme_board_effect_color3_title,
    R.string.theme_board_effect_color4_title,
)

/** [this] ARGB colour with its red, green and blue scaled by [factor]; alpha kept. */
private fun Long.shaded(factor: Float): Long {
    fun ch(shift: Int) = (((this ushr shift) and 0xFF) * factor).roundToInt().coerceIn(0, 255).toLong() shl shift
    return (this and 0xFF000000L) or ch(16) or ch(8) or ch(0)
}

/** Shared with the sticker editor, which needs the same throttled slider. */
@Composable
internal fun SliderRow(
    @StringRes title: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: (Float) -> String,
    info: String? = null,
    live: Boolean = true,
    onChange: (Float) -> Unit,
) = SliderRow(stringResource(title), value, range, display, info, SettingsRowIcons[title], live, onChange)

/** [SliderRow] for a title that is not one fixed resource. */
@Composable
internal fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: (Float) -> String,
    info: String? = null,
    icon: ImageVector? = null,
    /**
     * Whether to keep writing while the finger is down. On by default: most
     * of these rows sit under a preview of the theme being edited, which has
     * to follow the thumb. Off for a row whose effect the preview cannot show
     * while it is being dragged (a font motion's peak only shows under a
     * finger on the keys), where each write would be a whole theme saved and
     * redrawn for nothing.
     */
    live: Boolean = true,
    onChange: (Float) -> Unit,
) {
    // See rememberLiveSlider for what `live` costs.
    SliderSetting(
        title = title,
        value = value,
        range = range,
        display = display,
        info = info,
        icon = icon,
        live = live,
        onChange = onChange,
    )
}

/** A required color: tap the swatch to edit. */
@Composable
private fun ColorRow(
    @StringRes title: Int,
    color: Long,
    supportsAlpha: Boolean = false,
    info: String? = null,
    onChange: (Long) -> Unit,
) = ColorRow(stringResource(title), color, supportsAlpha, info, SettingsRowIcons[title], onChange)

@Composable
private fun ColorRow(
    title: String,
    color: Long,
    supportsAlpha: Boolean = false,
    info: String? = null,
    icon: ImageVector? = null,
    onChange: (Long) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    WmRow(
        title = title,
        icon = icon,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (info != null) InfoButton(title = title, detail = info)
                Swatch(color)
            }
        },
        onClick = { open = true },
    )
    if (open) {
        ColorPickerDialog(
            title = title,
            initial = color,
            supportsAlpha = supportsAlpha,
            showReset = false,
            onPick = { onChange(it); open = false },
            onReset = {},
            onDismiss = { open = false },
        )
    }
}

/** An optional color: shows the derived fallback until overridden; resettable. */
@Composable
private fun NullableColorRow(
    @StringRes title: Int,
    color: Long?,
    fallback: Long,
    supportsAlpha: Boolean = false,
    info: String? = null,
    onChange: (Long?) -> Unit,
) = NullableColorRow(stringResource(title), color, fallback, supportsAlpha, info, SettingsRowIcons[title], onChange)

@Composable
// detekt (1.23, K1 frontend) reads `color ?: fallback` in this @Composable as
// having an unreachable right-hand side. `color` is a nullable parameter with no
// preceding narrowing, and the Kotlin 2.2 compiler reports nothing here.
@Suppress("UnreachableCode")
private fun NullableColorRow(
    title: String,
    color: Long?,
    fallback: Long,
    supportsAlpha: Boolean = false,
    info: String? = null,
    icon: ImageVector? = null,
    onChange: (Long?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    WmRow(
        title = title,
        icon = icon,
        supporting = if (color == null) {
            {
                Text(
                    stringResource(CommonR.string.common_auto),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        } else {
            null
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (info != null) InfoButton(title = title, detail = info)
                Swatch(color ?: fallback)
            }
        },
        onClick = { open = true },
    )
    if (open) {
        ColorPickerDialog(
            title = title,
            initial = color ?: fallback,
            supportsAlpha = supportsAlpha,
            showReset = color != null,
            onPick = {
                // Apply on an Auto colour the user left as it opened keeps
                // Auto. The fallback only stands for what Auto looks like: a
                // bar on Auto paints nothing and lets the board through, so
                // writing the board's translucent colour over it drew a
                // lighter band that Automatic then took away again (Telegram,
                // 4554).
                if (color != null || it != fallback) onChange(it)
                open = false
            },
            onReset = { onChange(null); open = false },
            onDismiss = { open = false },
        )
    }
}

// The color picker dialog and its Swatch live in ColorPicker.kt.

/**
 * [SectionHeader] with the theme screens' own inset: their cards are not
 * inside a settings group, so the heading sits at the page margin.
 */
@Composable
fun SectionHeaderPublic(text: String, info: String? = null) {
    SectionHeader(
        text,
        info = info,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

/**
 * Which of the theme's pictures the editor is asking about, if any: Board's
 * two rows and Key caps art's all open the one [ThemePictureDialog].
 */
@Stable
private class PictureChoice {
    var slot by mutableStateOf<BackgroundSlot?>(null)
        private set

    /** Whether the one picked goes on the keys (#1396). Set on every [choose]. */
    var onKeys = false
        private set

    fun choose(slot: BackgroundSlot, onKeys: Boolean = false) {
        this.onKeys = onKeys
        this.slot = slot
    }

    fun close() {
        slot = null
    }
}

/**
 * Board's own picture. Where the keyboard shows another one than this, the
 * row says which and why (#1817): the keys have a picture of their own, or a
 * rotating background changes it.
 */
@Composable
private fun BackgroundImageRow(
    settings: LiveSettings,
    look: OpenLook,
    onDelete: () -> Unit,
    onClick: () -> Unit,
) {
    val image = look.watch { it.backgroundImage }
    val keysOwn = look.watch { it.pictureOnKeys && it.frost?.keyPicture != null }
    val photosRotate = settings.watch { it.photoBackground.rotates(look.id, it.keyboardThemeId) }
    WmRow(
        title = stringResource(R.string.theme_background_image_title),
        subtitle = stringResource(
            when {
                photosRotate -> R.string.theme_background_image_rotates
                image == null -> R.string.theme_background_image_none
                keysOwn -> R.string.theme_background_image_keys_own
                else -> R.string.theme_background_image_replace
            },
        ),
        leading = { ImageThumb(image) },
        trailing = {
            if (image != null) {
                TextButton(onClick = onDelete) { Text(stringResource(CommonR.string.common_delete)) }
            }
        },
        onClick = onClick,
    )
}

/**
 * Asks where a picture comes from while [pictures] has one to choose, and puts
 * the one picked on the open look. Always composed, dialog or not: the
 * system's picker answers here after the dialog has gone.
 */
@Composable
private fun ThemePictureDialog(
    repository: SettingsRepository,
    settings: LiveSettings,
    look: OpenLook,
    pictures: PictureChoice,
    onNavigate: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Which kind of picture the device picker was opened for (#1403): a still
    // one keeps its blur and never plays, an animated one plays straight away
    // and has no blur, since blurring a moving picture breaks it.
    var pickingAnimation by rememberSaveable { mutableStateOf(false) }
    // And whether it was opened from Key caps art (#1396). Both are set each
    // time the picker opens, so a pick that was cancelled leaves nothing.
    var pickingForKeys by rememberSaveable { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(
        PickPicture()
    ) { uri ->
        if (uri != null) {
            val (family, theme) = look.now() ?: return@rememberLauncherForActivityResult
            val keyOpacity = settings.value.photoBackground.keyOpacity
            val wantsAnimation = pickingAnimation
            val forKeys = pickingForKeys
            scope.launch(Dispatchers.IO) {
                runCancellable {
                    val file = File(themeImagesDir(context), "${theme.id}_${System.currentTimeMillis()}.img")
                    context.contentResolver.requireInputStream(uri).use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                    // Picked as an animation, a GIF or animated WebP plays at
                    // once, without the user having to find a switch, and its
                    // blur goes, since the two exclude each other. Picked as a
                    // still picture, it stays still and keeps the blur (#1403).
                    val animated = wantsAnimation && isAnimatedImageFile(file)
                    // Same treatment an online photo gets.
                    repository.upsertCustomTheme(
                        family.replacingMember(theme.id) {
                            theme.withPickedImage(
                                file.absolutePath,
                                credit = null,
                                keyOpacity = keyOpacity,
                                animated = animated,
                                onKeys = forKeys,
                            )
                        },
                    )
                    repository.showOwnThemePhoto(theme.id)
                    // A photo the user picked is worth keeping: it can then go
                    // on another theme, or into the rotation, without being
                    // hunted down in the gallery again.
                    PhotoBackgroundManager.addToCollection(context, file)
                }
            }
        }
    }
    // Separate picker for the landscape image: it only swaps that path, and
    // leaves the board alpha alone (the portrait picker already set the scrim).
    val imagePickerLandscape = rememberLauncherForActivityResult(
        PickPicture()
    ) { uri ->
        if (uri != null) {
            val (family, theme) = look.now() ?: return@rememberLauncherForActivityResult
            val wantsAnimation = pickingAnimation
            scope.launch(Dispatchers.IO) {
                runCancellable {
                    val file = File(
                        themeImagesDir(context),
                        "${theme.id}_land_${System.currentTimeMillis()}.img",
                    )
                    context.contentResolver.requireInputStream(uri).use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                    // Same as the portrait picker, except that the flag is one
                    // per theme: a landscape GIF turns it on, and a still one
                    // leaves whatever the portrait image asked for alone rather
                    // than stopping an animation the user can still see.
                    val animated = wantsAnimation && isAnimatedImageFile(file)
                    repository.upsertCustomTheme(
                        family.replacingMember(theme.id) {
                            theme.copy(
                                backgroundImageLandscape = file.absolutePath,
                                backgroundPhotoLandscape = null,
                                backgroundAnimated =
                                    theme.backgroundAnimated || animated,
                                backgroundImageBlur =
                                    if (animated) 0f else theme.backgroundImageBlur,
                            )
                        },
                    )
                    repository.showOwnThemePhoto(theme.id)
                    PhotoBackgroundManager.addToCollection(context, file)
                }
            }
        }
    }

    pictures.slot?.let { slot ->
        val landscape = slot == BackgroundSlot.LANDSCAPE
        BackgroundSourceDialog(
            hasImage = look.watch { (if (landscape) it.backgroundImageLandscape else it.backgroundImage) != null },
            onDevice = { animation ->
                pictures.close()
                pickingAnimation = animation
                pickingForKeys = pictures.onKeys
                val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                if (landscape) imagePickerLandscape.launch(request) else imagePicker.launch(request)
            },
            onOnline = {
                pictures.close()
                onNavigate(photoBrowseRoute(look.id, slot, pictures.onKeys))
            },
            onSaved = {
                pictures.close()
                onNavigate(photoLibraryRoute(look.id, slot, pictures.onKeys))
            },
            onRemove = {
                pictures.close()
                scope.launch {
                    // The same removal as the row's own Delete.
                    repository.clearThemePhoto(look.id, landscape)
                }
            },
            onDismiss = { pictures.close() },
        )
    }
}

/**
 * Key caps art's way to the theme's picture, so one can go on the keys without
 * a trip to Board first (#1396). It is the same picture: a theme has one, and
 * Board's row shows it too.
 */
@Composable
private fun KeyCapsPictureRow(path: String?, onClick: () -> Unit) {
    WmRow(
        title = stringResource(R.string.theme_key_caps_picture_title),
        subtitle = stringResource(
            if (path == null) R.string.theme_key_caps_picture_none else R.string.theme_key_caps_picture_replace,
        ),
        leading = { ImageThumb(path) },
        highlightKey = R.string.theme_key_caps_picture_title,
        onClick = onClick,
    )
}

/**
 * Where a background image comes from.
 *
 * The row used to open the device photo picker outright. Now that a photo can
 * also come from a service or from the saved library, the row asks first.
 */
@Composable
private fun BackgroundSourceDialog(
    hasImage: Boolean,
    /** True for an animation, false for a still picture (#1403). */
    onDevice: (Boolean) -> Unit,
    onOnline: () -> Unit,
    onSaved: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme_background_source_title)) },
        text = {
            Column {
                // Still or moving asked here, rather than found out from the
                // file afterwards and fixed with a switch (#1403).
                ListItem(
                    headlineContent = { Text(stringResource(R.string.photo_add_device_still_title)) },
                    supportingContent = { Text(stringResource(R.string.photo_add_device_still_subtitle)) },
                    leadingContent = { Icon(Icons.Outlined.PhotoLibrary, contentDescription = null) },
                    colors = transparentListColors(),
                    modifier = Modifier.clickable { onDevice(false) },
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.photo_add_device_animated_title)) },
                    supportingContent = { Text(stringResource(R.string.photo_add_device_animated_subtitle)) },
                    leadingContent = { Icon(Icons.Outlined.Animation, contentDescription = null) },
                    colors = transparentListColors(),
                    modifier = Modifier.clickable { onDevice(true) },
                )
                // A search of online photo sites, so not in the offline build.
                if (!OfflineBuild.isThisBuild) ListItem(
                    headlineContent = { Text(stringResource(R.string.photo_find_title)) },
                    supportingContent = { Text(stringResource(R.string.photo_find_subtitle)) },
                    leadingContent = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    colors = transparentListColors(),
                    modifier = Modifier.clickable(onClick = onOnline),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.photo_library_title)) },
                    supportingContent = { Text(stringResource(R.string.photo_library_subtitle)) },
                    leadingContent = { Icon(Icons.Outlined.Collections, contentDescription = null) },
                    colors = transparentListColors(),
                    modifier = Modifier.clickable(onClick = onSaved),
                )
                if (hasImage) {
                    ListItem(
                        headlineContent = { Text(stringResource(CommonR.string.common_remove)) },
                        leadingContent = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                        colors = transparentListColors(),
                        modifier = Modifier.clickable(onClick = onRemove),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) }
        },
    )
}

/**
 * Which half of the Auto light and dark pair is due now, worked out the way
 * the keyboard works it out: the phone's own dark mode (not this app's, which
 * can be forced either way), the schedule, or the sun at the saved place.
 */
internal fun KeyboardSettings.autoDarkSlotNow(): Boolean {
    val systemDark = (android.content.res.Resources.getSystem().configuration.uiMode and
        android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
    val minutes = java.util.Calendar.getInstance().let {
        it.get(java.util.Calendar.HOUR_OF_DAY) * 60 + it.get(java.util.Calendar.MINUTE)
    }
    val latitude = weather.latitude
    val longitude = weather.longitude
    val sun = if (autoTheme.trigger == AutoThemeTrigger.SUN && latitude != null && longitude != null) {
        com.wasimaster.wmkeyboard.core.tools.SolarCalculator.forDate(
            latitude.toDouble(), longitude.toDouble(), System.currentTimeMillis(),
        )
    } else {
        null
    }
    return autoTheme.usesDarkSlot(systemDark, minutes, sun)
}

/**
 * Makes [id] the theme, stored where the keyboard reads it: with Auto light
 * and dark on, the half that is due now, the way the keyboard's own Themes
 * panel does. Writing the manual selection under the pair changed nothing on
 * screen (Telegram group: "select a theme with Auto on and it does nothing").
 * A half that shuffles at random has no one theme to set, so the manual
 * selection it is, as before.
 */
internal suspend fun SettingsRepository.useTheme(settings: KeyboardSettings, id: String) {
    val darkSlot = settings.autoTheme.enabled && settings.autoDarkSlotNow()
    when (settings.themeSelectionTarget(darkSlot, modeOwnsTheme = false)) {
        com.wasimaster.wmkeyboard.core.settings.ThemeSelectionTarget.AUTO_DARK -> setAutoThemeDarkId(id)
        com.wasimaster.wmkeyboard.core.settings.ThemeSelectionTarget.AUTO_LIGHT -> setAutoThemeLightId(id)
        com.wasimaster.wmkeyboard.core.settings.ThemeSelectionTarget.MANUAL,
        com.wasimaster.wmkeyboard.core.settings.ThemeSelectionTarget.NONE,
        -> setKeyboardThemeId(id)
    }
}

/** The photo providers a key of the user's own makes a theme's Photo services worth showing. */
private val PHOTO_KEY_TYPES = setOf(ProviderTypes.UNSPLASH.id, ProviderTypes.PEXELS.id)

/**
 * Whether this phone blurs another window behind ours right now: Android 12 or
 * later, with the system's cross-window blur on (battery saver, Samsung's
 * Reduce transparency and blur, and some manufacturers' builds turn it off).
 * Followed live, so the warning goes as soon as the user finds the switch and
 * comes back, instead of staying until the screen is reopened.
 */
@Composable
private fun phoneBlursWindows(): Boolean {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return false
    val context = androidx.compose.ui.platform.LocalContext.current
    val windows = remember(context) { context.getSystemService(android.view.WindowManager::class.java) }
    var on by remember(windows) { mutableStateOf(windows?.isCrossWindowBlurEnabled == true) }
    androidx.compose.runtime.DisposableEffect(windows) {
        val listener = java.util.function.Consumer<Boolean> { on = it }
        runCatching { windows?.addCrossWindowBlurEnabledListener(context.mainExecutor, listener) }
        onDispose { runCatching { windows?.removeCrossWindowBlurEnabledListener(listener) } }
    }
    return on
}

// ---- labels for the material, board effect and lighting pickers ----

@StringRes
private fun materialKindLabel(value: KeyMaterialKind): Int = when (value) {
    KeyMaterialKind.CUSTOM -> R.string.theme_material_kind_custom_label
    KeyMaterialKind.CAP -> R.string.theme_material_kind_cap_label
    KeyMaterialKind.METAL -> R.string.theme_material_kind_metal_label
    KeyMaterialKind.WOOD -> R.string.theme_material_kind_wood_label
    KeyMaterialKind.STONE -> R.string.theme_material_kind_stone_label
    KeyMaterialKind.STITCHED -> R.string.theme_material_kind_stitched_label
    KeyMaterialKind.LEATHER -> R.string.theme_material_kind_leather_label
    KeyMaterialKind.CARBON -> R.string.theme_material_kind_carbon_label
    KeyMaterialKind.PAPER -> R.string.theme_material_kind_paper_label
    KeyMaterialKind.LETTERPRESS -> R.string.theme_material_kind_letterpress_label
    KeyMaterialKind.NEON -> R.string.theme_material_kind_neon_label
    KeyMaterialKind.HOLO -> R.string.theme_material_kind_holo_label
    KeyMaterialKind.TERMINAL -> R.string.theme_material_kind_terminal_label
    KeyMaterialKind.CARTOON -> R.string.theme_material_kind_cartoon_label
    KeyMaterialKind.GLASS -> R.string.theme_material_kind_glass_label
    KeyMaterialKind.CANDY -> R.string.theme_material_kind_candy_label
    KeyMaterialKind.CERAMIC -> R.string.theme_material_kind_ceramic_label
    KeyMaterialKind.RESIN -> R.string.theme_material_kind_resin_label
    KeyMaterialKind.ARCADE -> R.string.theme_material_kind_arcade_label
    KeyMaterialKind.TYPEWRITER -> R.string.theme_material_kind_typewriter_label
    KeyMaterialKind.INSTRUMENT -> R.string.theme_material_kind_instrument_label
    KeyMaterialKind.MOLTEN -> R.string.theme_material_kind_molten_label
    KeyMaterialKind.NEUMORPH -> R.string.theme_material_kind_neumorph_label
    KeyMaterialKind.PIXEL -> R.string.theme_material_kind_pixel_label
    KeyMaterialKind.DOT_MATRIX -> R.string.theme_material_kind_dot_matrix_label
}
@StringRes
private fun materialTextureLabel(value: MaterialTexture): Int = when (value) {
    MaterialTexture.NONE -> R.string.theme_material_texture_none_label
    MaterialTexture.NOISE -> R.string.theme_material_texture_noise_label
    MaterialTexture.LINEN -> R.string.theme_material_texture_linen_label
    MaterialTexture.DOTS -> R.string.theme_material_texture_dots_label
    MaterialTexture.SCANLINES -> R.string.theme_material_texture_scanlines_label
    MaterialTexture.BRUSHED -> R.string.theme_material_texture_brushed_label
    MaterialTexture.WOOD -> R.string.theme_material_texture_wood_label
    MaterialTexture.STONE -> R.string.theme_material_texture_stone_label
    MaterialTexture.PAPER -> R.string.theme_material_texture_paper_label
    MaterialTexture.CARBON -> R.string.theme_material_texture_carbon_label
    MaterialTexture.LEATHER -> R.string.theme_material_texture_leather_label
    MaterialTexture.PIXELS -> R.string.theme_material_texture_pixels_label
    MaterialTexture.PLANKS -> R.string.theme_material_texture_planks_label
}
@StringRes
private fun materialEdgeLabel(value: MaterialEdge): Int = when (value) {
    MaterialEdge.NONE -> R.string.theme_material_edge_none_label
    MaterialEdge.STITCH -> R.string.theme_material_edge_stitch_label
    MaterialEdge.GLOW -> R.string.theme_material_edge_glow_label
    MaterialEdge.INK -> R.string.theme_material_edge_ink_label
    MaterialEdge.RIM -> R.string.theme_material_edge_rim_label
    MaterialEdge.INSET -> R.string.theme_material_edge_inset_label
    MaterialEdge.DOUBLE -> R.string.theme_material_edge_double_label
    MaterialEdge.DOTTED -> R.string.theme_material_edge_dotted_label
    MaterialEdge.BEVEL -> R.string.theme_material_edge_bevel_label
}
@StringRes
private fun materialLabelLabel(value: MaterialLabel): Int = when (value) {
    MaterialLabel.NONE -> R.string.theme_material_label_none_label
    MaterialLabel.GLOW -> R.string.theme_material_label_glow_label
    MaterialLabel.DEBOSS -> R.string.theme_material_label_deboss_label
    MaterialLabel.EMBOSS -> R.string.theme_material_label_emboss_label
    MaterialLabel.SHADOW -> R.string.theme_material_label_shadow_label
    MaterialLabel.DOTS -> R.string.theme_material_label_dots_label
}
@StringRes
private fun boardEffectLabel(value: BoardEffectKind): Int = when (value) {
    BoardEffectKind.SNOW -> R.string.theme_board_effect_kind_snow_label
    BoardEffectKind.RAIN -> R.string.theme_board_effect_kind_rain_label
    BoardEffectKind.CODE_RAIN -> R.string.theme_board_effect_kind_code_rain_label
    BoardEffectKind.BOKEH -> R.string.theme_board_effect_kind_bokeh_label
    BoardEffectKind.STARFIELD -> R.string.theme_board_effect_kind_starfield_label
    BoardEffectKind.WARP -> R.string.theme_board_effect_kind_warp_label
    BoardEffectKind.FIREFLIES -> R.string.theme_board_effect_kind_fireflies_label
    BoardEffectKind.MOTES -> R.string.theme_board_effect_kind_motes_label
    BoardEffectKind.EMBERS -> R.string.theme_board_effect_kind_embers_label
    BoardEffectKind.BUBBLES -> R.string.theme_board_effect_kind_bubbles_label
    BoardEffectKind.CONFETTI -> R.string.theme_board_effect_kind_confetti_label
    BoardEffectKind.FIREWORKS -> R.string.theme_board_effect_kind_fireworks_label
    BoardEffectKind.AURORA -> R.string.theme_board_effect_kind_aurora_label
    BoardEffectKind.NEBULA -> R.string.theme_board_effect_kind_nebula_label
    BoardEffectKind.LAVA -> R.string.theme_board_effect_kind_lava_label
    BoardEffectKind.WAVES -> R.string.theme_board_effect_kind_waves_label
    BoardEffectKind.SMOKE -> R.string.theme_board_effect_kind_smoke_label
    BoardEffectKind.DOT_GRID -> R.string.theme_board_effect_kind_dot_grid_label
    BoardEffectKind.CONTOUR -> R.string.theme_board_effect_kind_contour_label
    BoardEffectKind.EQUALIZER -> R.string.theme_board_effect_kind_equalizer_label
    BoardEffectKind.SCAN -> R.string.theme_board_effect_kind_scan_label
    BoardEffectKind.SHEEN -> R.string.theme_board_effect_kind_sheen_label
    BoardEffectKind.RIPPLES -> R.string.theme_board_effect_kind_ripples_label
    BoardEffectKind.ORBS -> R.string.theme_board_effect_kind_orbs_label
    BoardEffectKind.PAINT -> R.string.theme_board_effect_kind_paint_label
    BoardEffectKind.INK -> R.string.theme_board_effect_kind_ink_label
    BoardEffectKind.LIGHT_POOL -> R.string.theme_board_effect_kind_light_pool_label
    BoardEffectKind.FLOOD -> R.string.theme_board_effect_kind_flood_label
    BoardEffectKind.PUFF -> R.string.theme_board_effect_kind_puff_label
    BoardEffectKind.GLINT -> R.string.theme_board_effect_kind_glint_label
    BoardEffectKind.POP -> R.string.theme_board_effect_kind_pop_label
    BoardEffectKind.SWOOSH -> R.string.theme_board_effect_kind_swoosh_label
    BoardEffectKind.SPECKS -> R.string.theme_board_effect_kind_specks_label
    BoardEffectKind.MELD -> R.string.theme_board_effect_kind_meld_label
    BoardEffectKind.WATERCOLOR -> R.string.theme_board_effect_kind_watercolor_label
    BoardEffectKind.WATERCOLOR_WAVE -> R.string.theme_board_effect_kind_watercolor_wave_label
}
@StringRes
internal fun lightingPatternLabel(value: KeyLightingPattern): Int = when (value) {
    KeyLightingPattern.STEADY -> R.string.theme_lighting_pattern_steady_label
    KeyLightingPattern.BREATHE -> R.string.theme_lighting_pattern_breathe_label
    KeyLightingPattern.WAVE -> R.string.theme_lighting_pattern_wave_label
    KeyLightingPattern.SWEEP -> R.string.theme_lighting_pattern_sweep_label
    KeyLightingPattern.TWINKLE -> R.string.theme_lighting_pattern_twinkle_label
    KeyLightingPattern.HEARTBEAT -> R.string.theme_lighting_pattern_heartbeat_label
    KeyLightingPattern.KEY -> R.string.theme_lighting_pattern_key_label
    KeyLightingPattern.RIPPLE -> R.string.theme_lighting_pattern_ripple_label
    KeyLightingPattern.ECHO -> R.string.theme_lighting_pattern_echo_label
    KeyLightingPattern.SPLASH -> R.string.theme_lighting_pattern_splash_label
    KeyLightingPattern.CROSS -> R.string.theme_lighting_pattern_cross_label
    KeyLightingPattern.RAIN -> R.string.theme_lighting_pattern_rain_label
}
@StringRes
private fun lightingTargetLabel(value: KeyLightingTarget): Int = when (value) {
    KeyLightingTarget.FACE -> R.string.theme_lighting_target_face_label
    KeyLightingTarget.EDGE -> R.string.theme_lighting_target_edge_label
    KeyLightingTarget.GLOW -> R.string.theme_lighting_target_glow_label
    KeyLightingTarget.FILL -> R.string.theme_lighting_target_fill_label
    KeyLightingTarget.GRADIENT -> R.string.theme_lighting_target_gradient_label
    KeyLightingTarget.GLITTER -> R.string.theme_lighting_target_glitter_label
}
@StringRes
private fun lightingColorModeLabel(value: KeyLightingColorMode): Int = when (value) {
    KeyLightingColorMode.FIXED -> R.string.theme_lighting_color_mode_fixed_label
    KeyLightingColorMode.RANDOM -> R.string.theme_lighting_color_mode_random_label
    KeyLightingColorMode.PASTEL -> R.string.theme_lighting_color_mode_pastel_label
    KeyLightingColorMode.PALETTE -> R.string.theme_lighting_color_mode_own_label
}

/** Colour choice keys (#1930): a [KeyLightingColorMode] name, a palette with this before its name, or the user's own. */
private const val LIGHTING_PALETTE_PREFIX = "palette:"
private const val LIGHTING_OWN_COLOURS = "own"
private const val BOARD_EFFECT_PALETTE_RAINBOW = "rainbow"

/**
 * The Moving background rows only a press effect has: its palette, and the
 * watercolour kinds' wash on the pressed key. Their own function, so the
 * editor's stays inside its dex budget.
 */
private fun SettingsGroupScope.pressEffectRows(
    effect: BoardEffectSpec,
    kind: BoardEffectKind,
    swatchColors: SwatchColors,
    swatchesMove: Boolean,
    update: ((BoardEffectSpec) -> BoardEffectSpec) -> Unit,
) {
    // Meld on Auto is one quiet glass tint, not a wheel of colours, so
    // Rainbow would name something it never does.
    if (kind != BoardEffectKind.MELD) item(level = SettingLevel.STANDARD) {
        // Rainbow (empty colours) or the shared four-colour sets (#1930);
        // editing any colour under this turns a set into the user's own colours.
        val palette = LightingPalette.matching(effect.colors)
        val selected = when {
            effect.colors.isEmpty() -> BOARD_EFFECT_PALETTE_RAINBOW
            palette != null -> LIGHTING_PALETTE_PREFIX + palette.name
            else -> LIGHTING_OWN_COLOURS
        }
        val keys = listOf(BOARD_EFFECT_PALETTE_RAINBOW) +
            LightingPalette.entries.map { LIGHTING_PALETTE_PREFIX + it.name } +
            listOfNotNull(LIGHTING_OWN_COLOURS.takeIf { selected == LIGHTING_OWN_COLOURS })
        ChoiceSetting(
            title = R.string.theme_board_effect_palette_title,
            info = stringResource(R.string.theme_board_effect_palette_body),
            options = keys.map { key -> key to stringResource(boardEffectPaletteKeyLabel(key)) },
            selected = selected,
            detail = { key ->
                ChoiceDetail(
                    leading = {
                        BoardEffectPickerTile(kind, boardEffectForPaletteKey(effect, key), swatchColors, swatchesMove)
                    },
                )
            },
        ) { key ->
            if (key != LIGHTING_OWN_COLOURS) update { boardEffectForPaletteKey(it, key) }
        }
    }
    if (!kind.behindKeys) return
    item(level = SettingLevel.STANDARD) {
        ToggleSetting(
            title = R.string.theme_board_effect_keycap_wash_title,
            subtitle = null,
            checked = effect.keycapWash,
            info = stringResource(R.string.theme_board_effect_keycap_wash_body),
        ) { on -> update { it.copy(keycapWash = on) } }
    }
    if (effect.keycapWash) item(level = SettingLevel.STANDARD) {
        SliderRow(
            R.string.theme_board_effect_keycap_wash_intensity_title,
            value = effect.keycapWashIntensity,
            range = BOARD_EFFECT_INTENSITY_RANGE,
            display = { "%d%%".format((it * 100).roundToInt()) },
        ) { v -> update { it.copy(keycapWashIntensity = (v * 20).roundToInt() / 20f) } }
    }
}

@StringRes
private fun boardEffectPaletteKeyLabel(key: String): Int {
    if (key == BOARD_EFFECT_PALETTE_RAINBOW) return R.string.theme_board_effect_palette_rainbow_label
    if (key == LIGHTING_OWN_COLOURS) return R.string.theme_lighting_color_mode_own_label
    val palette = key.removePrefix(LIGHTING_PALETTE_PREFIX).takeIf { key.startsWith(LIGHTING_PALETTE_PREFIX) }
        ?.let { name -> LightingPalette.entries.firstOrNull { it.name == name } }
    if (palette != null) return lightingPaletteLabel(palette)
    return R.string.theme_board_effect_palette_rainbow_label
}

private fun boardEffectForPaletteKey(spec: BoardEffectSpec, key: String): BoardEffectSpec {
    if (key == LIGHTING_OWN_COLOURS) return spec
    if (key == BOARD_EFFECT_PALETTE_RAINBOW) return spec.copy(colors = emptyList())
    if (key.startsWith(LIGHTING_PALETTE_PREFIX)) {
        val name = key.removePrefix(LIGHTING_PALETTE_PREFIX)
        val palette = LightingPalette.entries.firstOrNull { it.name == name } ?: return spec
        return spec.copy(colors = palette.colors)
    }
    return spec
}

@StringRes
private fun lightingColorKeyLabel(key: String): Int {
    if (key == LIGHTING_OWN_COLOURS) return R.string.theme_lighting_color_mode_own_label
    val palette = key.removePrefix(LIGHTING_PALETTE_PREFIX).takeIf { key.startsWith(LIGHTING_PALETTE_PREFIX) }
        ?.let { name -> LightingPalette.entries.firstOrNull { it.name == name } }
    if (palette != null) return lightingPaletteLabel(palette)
    return lightingColorModeLabel(keyLightingColorModeOrNull(key) ?: KeyLightingColorMode.FIXED)
}

@StringRes
private fun lightingPaletteLabel(value: LightingPalette): Int = when (value) {
    LightingPalette.SKY -> R.string.theme_lighting_palette_sky_label
    LightingPalette.CANDY -> R.string.theme_lighting_palette_candy_label
    LightingPalette.OCEAN -> R.string.theme_lighting_palette_ocean_label
    LightingPalette.PEACH -> R.string.theme_lighting_palette_peach_label
    LightingPalette.SPRING -> R.string.theme_lighting_palette_spring_label
    LightingPalette.FESTIVAL -> R.string.theme_lighting_palette_festival_label
    LightingPalette.DUSK -> R.string.theme_lighting_palette_dusk_label
    LightingPalette.LAGOON -> R.string.theme_lighting_palette_lagoon_label
}

/**
 * [spec] with the colour choice [key] stands for: a mode clears the palette
 * back to nothing, a ready palette writes its colours in, and the user's own
 * set is left as it is.
 */
private fun lightingForColorKey(spec: KeyLightingSpec, key: String): KeyLightingSpec {
    if (key == LIGHTING_OWN_COLOURS) return spec.copy(colorMode = KeyLightingColorMode.PALETTE.name)
    if (key.startsWith(LIGHTING_PALETTE_PREFIX)) {
        val name = key.removePrefix(LIGHTING_PALETTE_PREFIX)
        val palette = LightingPalette.entries.firstOrNull { it.name == name } ?: return spec
        return spec.copy(colorMode = KeyLightingColorMode.PALETTE.name, palette = palette.colors)
    }
    val mode = keyLightingColorModeOrNull(key) ?: KeyLightingColorMode.FIXED
    return spec.copy(colorMode = mode.name.takeUnless { mode == KeyLightingColorMode.FIXED }, palette = emptyList())
}
@StringRes
/** The trail colour choices that are not a [TrailPalette]: one colour, and the user's own run. */
private const val TRAIL_ONE_COLOUR = "one"
private const val TRAIL_OWN_COLOURS = "own"

private fun trailPaletteLabel(value: TrailPalette): Int = when (value) {
    TrailPalette.RAINBOW -> R.string.theme_glide_trail_palette_rainbow_label
    TrailPalette.NEON -> R.string.theme_glide_trail_palette_neon_label
    TrailPalette.FIRE -> R.string.theme_glide_trail_palette_fire_label
    TrailPalette.GALAXY -> R.string.theme_glide_trail_palette_galaxy_label
    TrailPalette.PASTEL -> R.string.theme_glide_trail_palette_pastel_label
    TrailPalette.OCEAN -> R.string.theme_glide_trail_palette_ocean_label
}

private fun trailSparkleLabel(value: TrailSparkleKind): Int = when (value) {
    TrailSparkleKind.SPARKLES -> R.string.theme_glide_trail_sparkles_stars_label
    TrailSparkleKind.SPARKS -> R.string.theme_glide_trail_sparkles_sparks_label
    TrailSparkleKind.CONFETTI -> R.string.theme_glide_trail_sparkles_confetti_label
    TrailSparkleKind.DUST -> R.string.theme_glide_trail_sparkles_dust_label
    TrailSparkleKind.MIXED -> R.string.theme_glide_trail_sparkles_mixed_label
}

private fun touchRingLabel(value: TouchRingMode): Int = when (value) {
    TouchRingMode.PRESS -> R.string.theme_glide_trail_ring_press_label
    TouchRingMode.LIFT -> R.string.theme_glide_trail_ring_lift_label
    TouchRingMode.BOTH -> R.string.theme_glide_trail_ring_both_label
}

internal fun keyPressMotionLabel(value: KeyPressMotion): Int = when (value) {
    KeyPressMotion.SINK -> R.string.theme_touch_bloom_motion_sink_label
    KeyPressMotion.GROW -> R.string.theme_touch_bloom_motion_grow_label
    KeyPressMotion.SHRINK -> R.string.theme_touch_bloom_motion_shrink_label
    KeyPressMotion.RISE -> R.string.theme_touch_bloom_motion_rise_label
    KeyPressMotion.TILT -> R.string.theme_touch_bloom_motion_tilt_label
    KeyPressMotion.JELLY -> R.string.theme_touch_bloom_motion_jelly_label
    KeyPressMotion.POP -> R.string.theme_touch_bloom_motion_pop_label
    KeyPressMotion.SQUISH -> R.string.theme_touch_bloom_motion_squish_label
    KeyPressMotion.FADE -> R.string.theme_touch_bloom_motion_fade_label
}

/** The largest key-art file read; a skin is paths and colours, a few hundred kilobytes at most. */
private const val MAX_SKIN_FILE_BYTES = 4 * 1024 * 1024

private val skinJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }

/**
 * A key-art file: either this keyboard's own `keySkin` object, or a skin
 * document laid out the same way (slots, an optional board) with fields of
 * its own around it, which are ignored. Null when it names no slot at all.
 */
private fun readKeySkin(text: String): KeySkinSpec? =
    runCatching { skinJson.decodeFromString(KeySkinSpec.serializer(), text.trimStart().removePrefix("\uFEFF")) }
        .getOrNull()
        ?.bounded()
        ?.takeIf { it.slots.isNotEmpty() || it.board != null }

/**
 * Why the moving background, key lighting and touch bloom hold still: Reduce
 * motion, with the switch to turn it off, or the phone's Remove animations,
 * which only the phone's own settings can change. Either way the theme's
 * effects can be let play through it (#1129), which keeps Reduce motion for
 * everything else.
 */
@Composable
private fun MotionHeldNote(bySystem: Boolean, onTurnOff: () -> Unit, onPlayAnyway: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            stringResource(if (bySystem) R.string.theme_motion_held_system_body else R.string.theme_motion_held_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row {
            TextButton(onClick = onPlayAnyway) { Text(stringResource(R.string.theme_motion_held_play_anyway)) }
            if (!bySystem) {
                TextButton(onClick = onTurnOff) { Text(stringResource(R.string.theme_motion_held_turn_off)) }
            }
        }
    }
}
