package com.wasimaster.wmkeyboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The glass model: what travels, what an older file means, what a preset does. */
class FrostSpecTest {

    @Test
    fun `a theme from before glass existed decodes with no glass`() {
        val json = """{"id":"t","name":"T"}"""
        assertNull(ThemeCodec.decode(json)?.frost)
    }

    @Test
    fun `glass round-trips through the codec`() {
        val theme = ThemeSpec(id = "t", name = "T", frost = FrostSpec(windowBlur = true, rim = 0.7f))
        val back = ThemeCodec.decode(ThemeCodec.encode(theme))
        assertEquals(theme.frost, back?.frost)
    }

    @Test
    fun `a surface name this build does not know costs itself, not the theme`() {
        val spec = FrostSpec(surfaces = listOf("KEYS", "HOLOGRAM", "chips"))
        assertEquals(setOf(FrostSurface.KEYS, FrostSurface.CHIPS), spec.surfaceSet)
        assertTrue(spec.has(FrostSurface.KEYS))
        assertFalse(spec.has(FrostSurface.POPUPS))
    }

    @Test
    fun `a disabled frost field is glass on no surface`() {
        val spec = FrostSpec(enabled = false)
        for (surface in FrostSurface.entries) assertFalse(spec.has(surface))
    }

    @Test
    fun `the default surfaces leave the enter key solid`() {
        val spec = FrostSpec()
        assertFalse(spec.has(FrostSurface.ENTER_KEY))
        assertTrue(spec.has(FrostSurface.KEYS))
        assertTrue(spec.has(FrostSurface.POPUPS))
    }

    @Test
    fun `every preset sits inside the sliders' ranges`() {
        for (preset in FrostPreset.entries) {
            val spec = preset.spec
            assertTrue(preset.name, spec.backdropBlur in FROST_BACKDROP_BLUR_RANGE)
            assertTrue(preset.name, spec.saturation in FROST_SATURATION_RANGE)
            assertTrue(preset.name, spec.brightness in FROST_BRIGHTNESS_RANGE)
            assertTrue(preset.name, spec.rim in FROST_RIM_RANGE)
            assertTrue(preset.name, spec.grain in FROST_GRAIN_RANGE)
            assertTrue(preset.name, spec.windowBlurRadiusDp in WINDOW_BLUR_RADIUS_RANGE)
            assertTrue(preset.name, spec.fallbackOpacity in FROST_FALLBACK_OPACITY_RANGE)
            assertTrue(preset.name, spec.refraction in FROST_REFRACTION_RANGE)
            assertTrue(preset.name, spec.dispersion in FROST_DISPERSION_RANGE)
        }
    }

    @Test
    fun `the glass style travels as a name and only Liquid is a lens`() {
        assertEquals(FrostStyle.FROSTED, FrostSpec().glassStyle)
        assertEquals(FrostStyle.LIQUID, FrostSpec(style = "liquid").glassStyle)
        assertEquals(FrostStyle.FROSTED, FrostSpec(style = "PLASMA").glassStyle)
        assertEquals(FrostStyle.LIQUID, FrostPreset.LIQUID.spec.glassStyle)
        // Picking a frosted preset over a liquid theme turns the lens off.
        val back = ThemeSpec(id = "t", name = "T", frost = FrostSpec(style = "LIQUID")).dressedForGlass(FrostPreset.FROSTED)
        assertEquals(FrostStyle.FROSTED, back.frost?.glassStyle)
    }

    @Test
    fun `dressing lowers only the fills that are more opaque than the preset`() {
        val theme = ThemeSpec(
            id = "t",
            name = "T",
            keyBackground = 0xFF303338,
            modifierKeyBackground = 0x10222428,
            chipBackground = null,
            popupBackground = 0xFF111111,
        )
        val dressed = theme.dressedForGlass(FrostPreset.FROSTED)
        assertEquals(0x40303338L, dressed.keyBackground)
        // Already more see-through than the preset asks: left alone.
        assertEquals(0x10222428L, dressed.modifierKeyBackground)
        assertNull(dressed.chipBackground)
        assertEquals(0xB3111111L, dressed.popupBackground)
        assertEquals(FrostPreset.FROSTED.sheen, dressed.keyGradient)
        assertEquals(true, dressed.frost?.enabled)
    }

    @Test
    fun `dressing keeps the window-blur choice and the surface set`() {
        val theme = ThemeSpec(
            id = "t",
            name = "T",
            frost = FrostSpec(windowBlur = true, windowBlurRadiusDp = 40, surfaces = listOf("KEYS")),
        )
        val dressed = theme.dressedForGlass(FrostPreset.MICA)
        assertEquals(true, dressed.frost?.windowBlur)
        assertEquals(40, dressed.frost?.windowBlurRadiusDp)
        assertEquals(listOf("KEYS"), dressed.frost?.surfaces)
        assertEquals(FrostPreset.MICA.spec.backdropBlur, dressed.frost?.backdropBlur)
    }

    @Test
    fun `dressing keeps a sheen the theme already has`() {
        val own = GradientSpec(listOf(0x40FF0000, 0x00FF0000))
        val dressed = ThemeSpec(id = "t", name = "T", keyGradient = own).dressedForGlass(FrostPreset.CLEAR)
        assertEquals(own, dressed.keyGradient)
    }

    @Test
    fun `reseeding keeps the glass`() {
        val theme = ThemeSpec(id = "t", name = "T", frost = FrostSpec(rim = 0.9f))
        assertEquals(0.9f, theme.reseeded(0xFF3B82C4, dark = true).frost?.rim)
    }

    @Test
    fun `the backdrop and the wallpaper band travel as names with safe defaults`() {
        assertEquals(FrostBackdropSource.AUTO, FrostSpec().backdropSource)
        assertEquals(WallpaperBand.BOTTOM, FrostSpec().band)
        assertEquals(FrostBackdropSource.WALLPAPER, FrostSpec(backdrop = "wallpaper").backdropSource)
        assertEquals(WallpaperBand.TOP, FrostSpec(wallpaperBand = "top").band)
        // A name from a later build costs the field, not the theme.
        assertEquals(FrostBackdropSource.AUTO, FrostSpec(backdrop = "HOLODECK").backdropSource)
        assertEquals(WallpaperBand.BOTTOM, FrostSpec(wallpaperBand = "left").band)
    }

    @Test
    fun `the board is frosted by default and dressing keeps the choice`() {
        assertTrue(FrostSpec().blurBoard)
        val theme = ThemeSpec(id = "t", name = "T", frost = FrostSpec(blurBoard = false))
        assertFalse(theme.dressedForGlass(FrostPreset.FROSTED).frost?.blurBoard ?: true)
    }

    @Test
    fun `an accent-free board keeps its own lightness and the keys still follow their roles`() {
        val frost = BuiltInThemes.first { it.id == "builtin_frost" }
        val palette = WallpaperPalette(
            roles = SnyggPalette.Baseline,
            tones = WallpaperTones(
                primary = List(13) { 0xFF3050A0 }, secondary = List(13) { 0xFF506080 },
                tertiary = List(13) { 0xFF805070 }, neutral = List(13) { 0xFF303034 },
                neutralVariant = List(13) { 0xFF303040 },
            ),
        )
        val accented = frost.followingWallpaper(palette)
        val quiet = frost.copy(frost = frost.frost?.copy(accentBoard = false)).followingWallpaper(palette)
        assertTrue(accented.boardBackground != quiet.boardBackground)
        assertEquals(accented.keyBackground, quiet.keyBackground)
        // Alpha is the theme's own either way.
        assertEquals(frost.boardBackground ushr 24, quiet.boardBackground ushr 24)
    }

    @Test
    fun `dressing keeps the backdrop choice`() {
        val theme = ThemeSpec(id = "t", name = "T", frost = FrostSpec(backdrop = "WALLPAPER", wallpaperBand = "CENTER"))
        val dressed = theme.dressedForGlass(FrostPreset.SMOKED)
        assertEquals("WALLPAPER", dressed.frost?.backdrop)
        assertEquals("CENTER", dressed.frost?.wallpaperBand)
    }

    @Test
    fun `picture on keys cuts the image sharp across the keys and back`() {
        val theme = ThemeSpec(
            id = "t", name = "T",
            boardBackground = 0x0017181CL,
            keyBackground = 0xFF303338L,
            modifierKeyBackground = 0x80222428L,
            enterKeyBackground = 0xFF4C8DF6L,
        )
        val on = theme.withPictureOnKeys(true)
        assertTrue(on.pictureOnKeys)
        val frost = on.frost!!
        assertEquals(0f, frost.backdropBlur)
        assertEquals(1f, frost.saturation)
        assertEquals(0f, frost.rim)
        assertEquals(0f, frost.grain)
        assertFalse(frost.blurBoard)
        assertEquals(FrostBackdropSource.IMAGE, frost.backdropSource)
        assertEquals(PICTURE_ON_KEYS_SURFACES.toSet(), frost.surfaces.toSet())
        // Keys see-through, the gaps opaque, Enter left findable.
        assertEquals(0x00303338L, on.keyBackground)
        assertEquals(0x00222428L, on.modifierKeyBackground)
        assertEquals(0xFF17181CL, on.boardBackground)
        assertEquals(0xFF4C8DF6L, on.enterKeyBackground)
        // Round-trips, so a shared theme keeps the look.
        assertTrue(ThemeCodec.decode(ThemeCodec.encode(on))!!.pictureOnKeys)

        // Off gives back the colours from before, the see-through board
        // included, so the picture shows on the board again (#1394, #1395).
        val off = on.withPictureOnKeys(false)
        assertFalse(off.pictureOnKeys)
        assertFalse(off.frost!!.enabled)
        assertEquals(0xFF303338L, off.keyBackground)
        assertEquals(0x80222428L, off.modifierKeyBackground)
        assertEquals(0x0017181CL, off.boardBackground)
        assertEquals(null, off.frost!!.beforeCutout)
    }

    @Test
    fun `picture on keys keeps popup glass and gives the theme's own glass back`() {
        val sheen = GradientSpec(listOf(0x14FFFFFF, 0x26000000), GradientType.LINEAR, 90f)
        val glass = FrostSpec(rim = 0.8f, grain = 0.1f, surfaces = FrostSurface.DEFAULT_NAMES)
        val theme = ThemeSpec(id = "t", name = "T", frost = glass, keyGradient = sheen)

        val on = theme.withPictureOnKeys(true)
        assertEquals(
            (PICTURE_ON_KEYS_SURFACES + FrostSurface.POPUPS.name + FrostSurface.MENUS.name).toSet(),
            on.frost!!.surfaces.toSet(),
        )
        assertEquals(null, on.keyGradient)

        // Through storage, and a second "on" in between, which must not
        // overwrite what was kept.
        val stored = ThemeCodec.decode(ThemeCodec.encode(on.withPictureOnKeys(true)))!!
        val off = stored.withPictureOnKeys(false)
        assertEquals(glass, off.frost)
        assertEquals(sheen, off.keyGradient)

        // A gradient picked while it was on is the user's, and stays.
        val other = GradientSpec(listOf(0x00000000, 0x40FFFFFF), GradientType.LINEAR, 0f)
        assertEquals(other, stored.copy(keyGradient = other).withPictureOnKeys(false).keyGradient)

        // Glass that was switched off brings no popup glass with it.
        val unlit = theme.copy(frost = glass.copy(enabled = false)).withPictureOnKeys(true)
        assertEquals(PICTURE_ON_KEYS_SURFACES, unlit.frost!!.surfaces)
    }

    @Test
    fun `popups keep their own rim and grain while the picture is on the keys`() {
        val glass = FrostSpec(rim = 0.8f, grain = 0.1f, style = "LIQUID")
        val theme = ThemeSpec(id = "t", name = "T", frost = glass)
        assertNull(theme.frost!!.popupGlass)

        val on = theme.withPictureOnKeys(true)
        assertEquals(0f, on.frost!!.rim)
        assertEquals(glass, ThemeCodec.decode(ThemeCodec.encode(on))!!.frost!!.popupGlass)
        // A rim or grain the user gives the keys is the popups' too.
        assertNull(on.frost!!.copy(rim = 0.3f).popupGlass)
        assertNull(on.frost!!.copy(grain = 0.05f).popupGlass)

        // Nothing to wear: no glass, glass switched off, or a build that kept none.
        assertNull(ThemeSpec(id = "t", name = "T").withPictureOnKeys(true).frost!!.popupGlass)
        assertNull(theme.copy(frost = glass.copy(enabled = false)).withPictureOnKeys(true).frost!!.popupGlass)
        assertNull(FrostSpec(cutout = true, rim = 0f, grain = 0f).popupGlass)
    }

    @Test
    fun `popups keep the letter keys' colour while the picture is on the keys`() {
        val theme = ThemeSpec(id = "t", name = "T", keyBackground = 0x30AABBCCL, frost = FrostSpec())
        val on = theme.withPictureOnKeys(true)
        assertEquals(0x00AABBCCL, on.keyBackground)
        assertEquals(0x30AABBCCL, ThemeCodec.decode(ThemeCodec.encode(on))!!.frost!!.popupKey)
        assertFalse(on.frost!!.popupKeyUnlessBlurred)
        // A rim or grain on the keys changes the popups' edge, not their colour.
        assertEquals(0x30AABBCCL, on.frost!!.copy(rim = 0.3f, grain = 0.05f).popupKey)

        // Solid again where the image is what made the keys see-through.
        val softened = theme.copy(
            keyBackground = 0x9EAABBCCL,
            frost = FrostSpec(beforeImage = BeforeImage(boardAlpha = 0xFF, keyAlpha = 0x9E)),
        )
        assertEquals(0xFFAABBCCL, softened.withPictureOnKeys(true).frost!!.popupKey)

        // Off the keys there is nothing to stand in for.
        assertNull(theme.frost!!.popupKey)
        assertNull(on.withPictureOnKeys(false).frost!!.popupKey)
    }

    @Test
    fun `popups that were in the popup colour before the picture stay in it`() {
        fun popupKey(glass: FrostSpec?) =
            ThemeSpec(id = "t", name = "T", frost = glass).withPictureOnKeys(true).frost!!.popupKey
        assertNull(popupKey(null))
        assertNull(popupKey(FrostSpec(enabled = false)))
        assertNull(popupKey(FrostSpec(backdrop = "NONE", windowBlur = true)))
        // One an older build cut, which kept the key colour but no glass.
        assertNull(
            FrostSpec(
                cutout = true,
                beforeCutout = CutoutColors(board = 0xFF17181CL, key = 0xFF303338L, modifierKey = 0xFF222428L),
            ).popupKey,
        )

        // Over the app's live blur, where the phone can show it. A wallpaper
        // or an image covers the blur, so those were panes either way.
        fun unlessBlurred(backdrop: String) =
            ThemeSpec(id = "t", name = "T", frost = FrostSpec(windowBlur = true, backdrop = backdrop))
                .withPictureOnKeys(true).frost!!.popupKeyUnlessBlurred
        assertTrue(unlessBlurred("AUTO"))
        assertFalse(unlessBlurred("WALLPAPER"))
        assertFalse(unlessBlurred("IMAGE"))
    }

    @Test
    fun `a theme an older build dimmed is bright after the switch goes off and on`() {
        // As 0.6.7 and the first 0.6.8 beta left it: the letters' gradient is
        // over the picture, and only the keys are glass.
        val sheen = GradientSpec(listOf(0xA0102020, 0xE0102020), GradientType.LINEAR, 45f)
        val older = ThemeSpec(
            id = "t", name = "T", backgroundImage = "/x.img",
            keyBackground = 0x00303338L, modifierKeyBackground = 0x00222428L,
            keyGradient = sheen,
            frost = FrostSpec(
                surfaces = PICTURE_ON_KEYS_SURFACES, backdrop = "IMAGE", backdropBlur = 0f,
                saturation = 1f, rim = 0f, grain = 0f, blurBoard = false, cutout = true,
                beforeCutout = CutoutColors(board = 0x0017181CL, key = 0x30303338L, modifierKey = 0x30222428L),
            ),
        )
        val off = older.withPictureOnKeys(false)
        assertEquals(sheen, off.keyGradient)
        val lit = off.copy(frost = off.frost!!.copy(enabled = true))
        val on = lit.withPictureOnKeys(true)
        assertNull(on.keyGradient)
        assertTrue(on.frost!!.has(FrostSurface.POPUPS))
        assertEquals(FrostSpec(), on.frost!!.popupGlass)
        assertEquals(0x30303338L, on.frost!!.popupKey)
        assertEquals(lit, on.withPictureOnKeys(false))
    }

    @Test
    fun `glass switched on again after the picture was on the keys reaches the popups`() {
        // No glass of its own, so nothing to give back, and 0.6.7 and the
        // first 0.6.8 beta kept none for any theme.
        val plain = ThemeSpec(id = "t", name = "T").withPictureOnKeys(true)
        val older = ThemeSpec(
            id = "t", name = "T",
            frost = plain.frost!!.copy(
                beforeCutout = CutoutColors(board = 0xFF17181CL, key = 0xFF303338L, modifierKey = 0xFF222428L),
                rimColor = 0xFF00FF00L,
            ),
        )
        for (theme in listOf(plain, older)) {
            val off = theme.withPictureOnKeys(false).frost!!
            assertFalse(off.enabled)
            val lit = off.copy(enabled = true)
            assertTrue(lit.has(FrostSurface.POPUPS))
            assertTrue(lit.has(FrostSurface.MENUS))
            assertEquals(FrostSpec().copy(rimColor = theme.frost!!.rimColor), lit)
        }
    }

    @Test
    fun `a theme cut by an older build gets a see-through board back`() {
        val old = ThemeSpec(
            id = "t", name = "T", backgroundImage = "/x.img",
            boardBackground = 0xFF17181CL, keyBackground = 0x00303338L,
            frost = FrostSpec(cutout = true),
        )
        val off = old.withPictureOnKeys(false)
        assertEquals(0x0017181CL, off.boardBackground)
        assertEquals(0xFF303338L, off.keyBackground)
    }

    @Test
    fun `the image blur reaches the keys while the picture is on them`() {
        val on = ThemeSpec(id = "t", name = "T", backgroundImageBlur = 6f).withPictureOnKeys(true)
        assertEquals(6f, on.frost!!.backdropBlur)
        val blurred = on.withImageBlur(12f)
        assertEquals(12f, blurred.backgroundImageBlur)
        assertEquals(12f, blurred.frost!!.backdropBlur)
        // Off the keys, the slider leaves the glass alone.
        val plain = ThemeSpec(id = "t", name = "T", frost = FrostSpec(backdropBlur = 3f)).withImageBlur(9f)
        assertEquals(3f, plain.frost!!.backdropBlur)
    }

    @Test
    fun `a glass preset drops the picture-on-keys cut`() {
        val on = ThemeSpec(id = "t", name = "T").withPictureOnKeys(true)
        assertFalse(on.dressedForGlass(FrostPreset.FROSTED).pictureOnKeys)
    }

    @Test
    fun `a glass preset dresses the theme from before the picture was on the keys`() {
        val theme = ThemeSpec(
            id = "t", name = "T", backgroundImage = "/x.img",
            boardBackground = 0x0017181CL,
            frost = FrostSpec(beforeImage = BeforeImage(boardAlpha = 0xFF)),
        )
        val dressed = theme.withPictureOnKeys(true).dressedForGlass(FrostPreset.SMOKED)
        // The board no longer covers the picture, and popups are glass.
        assertEquals(theme.dressedForGlass(FrostPreset.SMOKED), dressed)
        assertEquals(0x0017181CL, dressed.boardBackground)
        assertTrue(dressed.frost!!.has(FrostSurface.POPUPS))
        assertEquals(BeforeImage(boardAlpha = 0xFF), dressed.frost!!.beforeImage)
    }
}
