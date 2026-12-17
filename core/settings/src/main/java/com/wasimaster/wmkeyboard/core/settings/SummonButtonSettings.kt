package com.wasimaster.wmkeyboard.core.settings

/**
 * The floating button (#755): one small round button drawn over every app,
 * whose tap, double tap and press and hold each run a [FloatingAction], and
 * whose quick menu fans more of them out around it.
 *
 * It began as two buttons, the keyboard button (#374) and the AI button
 * (#697), and someone who wanted both had two bubbles on screen. Now there is
 * one, and either of those is just a choice of what its tap does.
 *
 * Grouped for the reason every family here is (see [CameraSettings]): one
 * top-level slot for the whole feature. The DataStore keys stay flat
 * (`summon_button`, `summon_button_x`, `summon_button_y`, `floating_button_*`).
 * A user who had only the AI button on comes back with the button on and its
 * tap asking the AI, at the AI button's old place, until they change the tap.
 */
data class SummonButtonSettings(
    /**
     * Draw the button. Needs Android's "Display over other apps" grant as
     * well; with the switch on and no grant, nothing is drawn and the settings
     * page says what is missing.
     */
    val enabled: Boolean = false,
    /**
     * Where the button rests, as fractions of the room the screen leaves it
     * (0 = left edge, 1 = right edge). Only ever written by dragging it, and a
     * drag always ends against one side, so in practice this is 0 or 1.
     */
    val xFraction: Float = 1f,
    /** The same for the vertical axis (0 = top, 1 = bottom). */
    val yFraction: Float = 0.6f,
    /** What a tap does. The keyboard by default, which is what the button was first for. */
    val tap: FloatingAction = FloatingAction.Keyboard,
    /**
     * What a double tap does. Off by default: while it is bound, a single tap
     * waits out the double-tap window before it runs, and that wait is felt.
     */
    val doubleTap: FloatingAction = FloatingAction.None,
    /** What a press and hold does. The quick menu, which a slide can pick from without letting go. */
    val hold: FloatingAction = FloatingAction.Menu,
    /**
     * What a tap does while the keyboard is up, or null for the same as [tap]
     * (#626). Lets one tap open the keyboard and the next leave the field,
     * without spending the double tap or the hold on it.
     */
    val tapTyping: FloatingAction? = null,
    /**
     * What a double tap does while the keyboard is up, or null for the same as
     * [doubleTap]. Bound only here, a single tap with the keyboard down runs
     * at once instead of waiting out the double-tap window.
     */
    val doubleTapTyping: FloatingAction? = null,
    /**
     * Fixed in place (#1171): a drag no longer moves the button, and a swipe
     * from it runs the action of the direction it goes ([flicks]) instead. It
     * stays where it was last put; turning this off is how to move it again.
     */
    val docked: Boolean = false,
    /**
     * What a swipe from the fixed button does, by direction (#1171). Only
     * read while [docked]; a direction with nothing here does nothing, and a
     * swipe near it goes to the nearest one bound ([flickDirectionOf]).
     */
    val flicks: Map<FlickDirection, FloatingAction> = emptyMap(),
    /**
     * How wide a fan of swipes each direction answers to, in degrees, where
     * set (#1171); the rest take [DEFAULT_FLICK_ANGLE]. See [flickDirectionOf].
     */
    val flickAngles: Map<FlickDirection, Int> = emptyMap(),
    /** How far a swipe from the fixed button goes before it counts, in dp; see [FlickDistanceDpRange]. */
    val flickDistanceDp: Int = DEFAULT_FLICK_DISTANCE_DP,
    /** The quick menu's slots, in the order they fan out; at most [MAX_FLOATING_MENU_ITEMS]. */
    val menu: List<FloatingAction> = DefaultFloatingMenu,
    /**
     * The categories the quick menu's [FloatingAction.Category] slots open
     * (#923), each a ring of its own. Only ever the ones some slot opens.
     */
    val categories: List<FloatingCategory> = emptyList(),
    /** Under each quick menu slot, its name. */
    val menuLabels: Boolean = true,
    /**
     * How far a ring's slots stand off the button's edge, in dp (#923); see
     * [FloatingMenuGapRange]. The quick menu and every category share it.
     */
    val menuGapDp: Int = 22,
    /** How a ring's slots come out of the button (#923). */
    val menuAnimation: FloatingMenuAnimation = FloatingMenuAnimation.SPRING,
    /**
     * How fast the button's motion runs (#1138), as a multiple of its own
     * pace: the rings opening and closing, the button appearing and settling
     * against its edge. 2 is twice as fast. See [FloatingAnimationSpeedRange].
     */
    val animationSpeed: Float = 1f,
    /** The button's diameter in dp; see [FloatingButtonSizeRange]. */
    val sizeDp: Int = 52,
    val style: FloatingButtonStyle = FloatingButtonStyle.AUTO,
    /** The button's outline, and its slots' (#933). */
    val shape: FloatingButtonShape = FloatingButtonShape.CIRCLE,
    /**
     * How far the corners of [shape] are rounded off (#1372), as a percentage
     * of the most they can be: 0 leaves a pentagon, a star or a square as
     * pointed as drawn, 100 rounds each corner halfway along its sides. A
     * circle, an oval, a squircle and a heart have no corners to round. See
     * [FloatingCornerRoundnessRange].
     */
    val cornerRoundness: Int = 0,
    /**
     * The quick menu's slots across, in dp (#1372), apart from [sizeDp], the
     * button's own. Every ring and the swipe guide use it. See
     * [FloatingMenuItemSizeRange].
     */
    val menuItemSizeDp: Int = 52,
    /**
     * A press and hold on a quick menu slot whose tool has a floating box
     * opens it in the box, as a swipe off the slot always does (#1401). Off
     * by default, when a hold on a slot does nothing more than a tap.
     */
    val menuHoldFloats: Boolean = false,
    /**
     * Drawn as a thin pill flat against the side it rests on (#1137), in
     * place of the disc: a few pixels of the screen's edge rather than a
     * button over the app. Its gestures and its quick menu are the button's.
     */
    val edgePill: Boolean = false,
    /** How thick the pill is drawn, in dp; see [FloatingPillThicknessRange]. */
    val pillThicknessDp: Int = 6,
    /** How tall the pill is, in dp, which is also how tall its touch area is; see [FloatingPillLengthRange]. */
    val pillLengthDp: Int = 72,
    /**
     * How far in from the edge a touch still lands on the pill, in dp; see
     * [FloatingPillTouchRange]. Never less than the pill's own thickness.
     */
    val pillTouchDp: Int = 20,
    /** How solid the button is while it is being used, 0.3 to 1. */
    val opacity: Float = 0.92f,
    /**
     * Seconds untouched before the button fades to [idleOpacity] (and tucks
     * itself into the edge with [tuck]); 0 never fades. See [FloatingButtonIdleRange].
     */
    val idleFadeSeconds: Int = 3,
    /** How solid the button is once it has faded, 0.15 to 1. */
    val idleOpacity: Float = 0.45f,
    /** A faded button slides half off the side it rests on, out of the way of the app. */
    val tuck: Boolean = false,
    /**
     * Stay on screen while the keyboard is up, lifted clear of it. Off, the
     * button goes when the keyboard comes and returns when it leaves.
     */
    val whileTyping: Boolean = true,
    /**
     * With [whileTyping], stay where it was put even over the keys (#926),
     * rather than lifted clear of the keyboard. Only the button's own disc
     * takes a touch; a key beside it gets its own.
     */
    val overKeyboard: Boolean = false,
    /** Leave landscape alone: games and videos, mostly. */
    val hideInLandscape: Boolean = false,
    /**
     * Stay on screen while another keyboard is in use, when none of this
     * keyboard runs: drawn by the system buttons service, and a press brings
     * WM Keyboard back. Needs that service and Android 11.
     */
    val stayAway: Boolean = false,
    /** A tick on a tap, a firmer one when the menu opens or a slot is picked. */
    val haptics: Boolean = true,
    /**
     * How long a drop on the cross puts the button away, or the Hide the
     * button action (Telegram 17339). Until the keyboard next opens or closes
     * by default, as it always was.
     */
    val dropHide: FloatingDropHide = FloatingDropHide.UNTIL_KEYBOARD,
    /**
     * A tap anywhere outside a tool's floating box (#1155) closes it, for a
     * box that comes up for one sum and goes. Kept here, with the button
     * whose overlay grant the box draws through, rather than a top-level
     * slot of its own. Off, the box stays until its close button.
     */
    val boxClosesOutside: Boolean = false,
    /**
     * A floating box with no buttons in its title bar (#1262): thrown up it
     * closes, thrown down it moves into the keyboard, pushed into a side it
     * tucks, and the bar along its bottom gives way to a grip in the corner.
     * Off by default, where the tuck, keyboard and close buttons are shown.
     */
    val boxGestures: Boolean = false,
    /**
     * A hold, then a drag, anywhere on a floating box moves it (#1263), even
     * over a part of the tool that scrolls or slides, which a plain drag
     * leaves to the tool. Off by default.
     */
    val boxHoldToMove: Boolean = false,
    /**
     * With [boxGestures], a floating box has no title bar at all (#1373):
     * the tool fills the card, which moves by a drag on any part of the tool
     * that does nothing with one, by two fingers, or with [boxHoldToMove] by
     * a hold. Its see-through button and the double tap that rolls it up go
     * with the bar; a screen reader still has every job in the box's actions.
     */
    val boxHideTitle: Boolean = false,
    /**
     * With [boxGestures], a floating box has no outline and no resize grip in
     * its corner (#1373): two fingers still pinch it bigger or smaller.
     */
    val boxHideFrame: Boolean = false,
)

/** The box's title bar is gone (#1373): only while its gestures stand in for its buttons. */
val SummonButtonSettings.boxBare: Boolean get() = boxGestures && boxHideTitle

/** The box's outline and resize grip are gone (#1373), as [boxBare] is for its title bar. */
val SummonButtonSettings.boxFrameless: Boolean get() = boxGestures && boxHideFrame

/**
 * The button stays tucked half off its edge the whole time (#1370): fixed in
 * place with [SummonButtonSettings.tuck] on, so it never slides out and back
 * and is always the same target for a thumb.
 */
val SummonButtonSettings.staysTucked: Boolean get() = docked && tucks

/** What a tap does with the keyboard up or down. */
fun SummonButtonSettings.tapFor(keyboardUp: Boolean): FloatingAction =
    if (keyboardUp) tapTyping ?: tap else tap

/** What a double tap does with the keyboard up or down. */
fun SummonButtonSettings.doubleTapFor(keyboardUp: Boolean): FloatingAction =
    if (keyboardUp) doubleTapTyping ?: doubleTap else doubleTap

/** Every action a gesture is bound to, the keyboard-up ones and, while fixed in place, the swipes (#1171) included. */
fun SummonButtonSettings.gestureActions(): List<FloatingAction> =
    listOfNotNull(tap, doubleTap, hold, tapTyping, doubleTapTyping) + activeFlicks.values

/** The swipes that run (#1171): the bound ones while the button is fixed in place, else none. */
val SummonButtonSettings.activeFlicks: Map<FlickDirection, FloatingAction>
    get() = if (docked) flicks else emptyMap()

/** Whether any of the button's gestures, or its quick menu, asks the AI. */
fun SummonButtonSettings.usesAskAi(): Boolean =
    FloatingAction.AskAi in gestureActions() || FloatingAction.AskAi in opensMenuItems()

/** Whether any of the button's gestures, or its quick menu, translates the screen (#1592). */
fun SummonButtonSettings.translatesScreen(): Boolean =
    FloatingAction.TranslateScreen in gestureActions() || FloatingAction.TranslateScreen in opensMenuItems()

/**
 * Whether any of the button's gestures, or its quick menu, reads the screen:
 * Ask AI, Look up (#765), or Translate the screen (#1592).
 */
fun SummonButtonSettings.readsScreen(): Boolean {
    val bound = gestureActions() + opensMenuItems()
    return FloatingAction.AskAi in bound || FloatingAction.LookUp in bound || FloatingAction.TranslateScreen in bound
}

/**
 * Whether any of the button's gestures, or its quick menu, presses a system
 * button through the system buttons service: Screenshot (#1148), or Back,
 * recent apps and the rest (#1170).
 */
fun SummonButtonSettings.pressesSystemButtons(): Boolean =
    (gestureActions() + opensMenuItems()).any {
        it is FloatingAction.System || it == FloatingAction.Tool(ToolbarTool.SCREENSHOT) ||
            (it is FloatingAction.Tool && it.tool in SystemButtonTools)
    }

/** Whether any of the button's gestures, or its quick menu, cycles the ringer (#1326), which wants Do Not Disturb access for silent. */
fun SummonButtonSettings.cyclesRinger(): Boolean =
    FloatingAction.Device(DeviceControl.RINGER).let { it in gestureActions() || it in opensMenuItems() }

/**
 * Every slot a gesture can reach: the quick menu's when some gesture opens
 * it, and the slots of each category reached from there or bound to a
 * gesture itself (#923). Else nothing.
 */
fun SummonButtonSettings.opensMenuItems(): List<FloatingAction> {
    val gestures = gestureActions()
    val top = if (FloatingAction.Menu in gestures) menu else emptyList()
    val opened = (gestures + top).filterIsInstance<FloatingAction.Category>()
        .mapNotNull { categories.categoryById(it.id) }
        .distinct()
    return top + opened.flatMap { it.items }
}

/** The category [action] opens, or null when it opens none this button still has. */
fun SummonButtonSettings.categoryOf(action: FloatingAction): FloatingCategory? =
    (action as? FloatingAction.Category)?.let { categories.categoryById(it.id) }

/** The slots of the ring [action] opens: the quick menu's, a category's, or null for an action that opens none. */
fun SummonButtonSettings.ringOf(action: FloatingAction): List<FloatingAction>? = when (action) {
    FloatingAction.Menu -> menu
    is FloatingAction.Category -> categoryOf(action)?.items
    else -> null
}

/**
 * Whether the button sits over the keys while the keyboard is up (#926), as
 * set, or because it is fixed in place: a fixed button stays exactly where it
 * was put whatever opens under it, rather than being lifted clear of the keys.
 */
val SummonButtonSettings.floatsOverKeyboard: Boolean get() = whileTyping && (overKeyboard || docked)

/** The pill's touch area across, in dp (#1137): as set, but never thinner than the pill. */
val SummonButtonSettings.pillTouchWidthDp: Int get() = maxOf(pillTouchDp, pillThicknessDp)

/** Tucking slides half the disc off the edge; a pill is already against it (#1137). */
val SummonButtonSettings.tucks: Boolean get() = tuck && !edgePill

/**
 * What a drop on the floating button's cross does ([SummonButtonSettings.dropHide]):
 * hides it until the keyboard next opens or closes, for [seconds], or turns
 * the button off.
 */
enum class FloatingDropHide(val seconds: Int) {
    UNTIL_KEYBOARD(0),
    SECONDS_15(15),
    SECONDS_30(30),
    MINUTE_1(60),
    MINUTES_5(300),
    TURN_OFF(0),
}
