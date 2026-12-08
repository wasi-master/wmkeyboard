package com.wasimaster.wmkeyboard.ime

/**
 * What the AI panel's own controls ask of the service, beyond running an
 * action: the instruction box's Recent list (#1758). One sealed type through
 * [com.wasimaster.wmkeyboard.ime.ui.CaptureCallbacks], like the chat's
 * [AiChatAction], rather than a parameter each through the composable that
 * passes the service's callbacks down, which sits at the JVM's method ceiling.
 */
sealed interface AiPanelAction {
    /** Puts a past instruction in the box, to run as it is or to change first. */
    data class PickInstruction(val text: String) : AiPanelAction

    /** Takes one instruction off the Recent list. */
    data class ForgetInstruction(val text: String) : AiPanelAction

    /** Empties the Recent list of the action whose box is open. */
    data object ClearInstructions : AiPanelAction
}
