package com.wasimaster.wmkeyboard.ime.wmnotes

/**
 * What WM Notes and WM Keyboard say to each other, version 1. The same file sits in both
 * repos (`android/app/.../bridge/NotesWire.kt` in WM Notes) and one golden-string test
 * in each keeps them equal, as ChromaWire does for WM Chroma. BRIDGES.md is the contract.
 *
 * Every call is `ContentResolver.call`. A reply is a Bundle with [STATE] and [V]; a failure
 * adds [CODE]; a body travels as JSON text in [VALUES]. A provider never throws.
 */
object NotesWire {
    const val VERSION = 1

    /** Served by the keyboard, asked by WM Notes. */
    const val KEYBOARD_AUTHORITY = "com.wasimaster.wmkeyboard.notes"
    /** Served by WM Notes to suite apps. */
    const val APP_AUTHORITY = "com.wasimaster.wmnotes.keyboard"
    /** Served by WM Notes to any app, asked first. */
    const val API_AUTHORITY = "com.wasimaster.wmnotes.api"
    const val APP_PACKAGE = "com.wasimaster.wmnotes"
    const val KEYBOARD_PACKAGE = "com.wasimaster.wmkeyboard"
    /** WM Notes' FileProvider, for pictures it lends the keyboard. */
    const val FILES_AUTHORITY = "com.wasimaster.wmnotes.files"

    // Methods the keyboard serves.
    const val STATUS = "status"
    const val SNAPSHOT = "snapshot"
    const val APPLY = "apply"
    const val ATTACHMENT = "attachment"
    const val ATTACHMENT_PUT = "attachment_put"
    const val AI_CONFIG = "ai_config"
    const val READ_IMAGE = "read_image"
    const val APPEARANCE = "appearance"

    // Methods WM Notes serves.
    const val LIST = "list"
    const val SEARCH = "search"
    const val GET = "get"
    const val SAVE = "save"
    const val APPEND = "append"
    const val TASK_TOGGLE = "task_toggle"
    const val TAGS = "tags"
    const val UNDO = "undo"

    // Keys.
    const val STATE = "state"
    const val V = "v"
    const val CODE = "code"
    const val VALUES = "values"
    const val SINCE = "since"
    const val BASE = "base"
    const val UPSERTS = "upserts"
    const val REMOVES = "removes"
    const val NAME = "name"
    const val URI = "uri"
    const val ID = "id"
    const val INDEX = "index"
    const val TEXT = "text"

    // States.
    const val OK = "ok"
    const val OFF = "off"
    const val ERROR = "error"

    // Codes.
    const val UNKNOWN_CALL = "unknown_call"
    const val UNTRUSTED = "untrusted"
    const val STALE = "stale"
    const val INVALID = "invalid"
    const val TOO_LARGE = "too_large"
    const val NOT_FOUND = "not_found"
    const val NO_TEXT = "no_text"
    const val FAILED = "failed"
    const val LOCKED = "locked"
    const val ASK = "ask"

    // Share modes, as the keyboard's status reports them.
    const val SHARE_NONE = "none"
    const val SHARE_ONCE = "once"
    const val SHARE_FOLLOW = "follow"

    // The keyboard's limits on a note.
    const val MAX_BODY = 100_000
    const val MAX_TITLE = 200
    const val MAX_TAGS_PER_NOTE = 16
    const val MAX_TAG = 40
    const val MAX_TAGS = 200
    /** The most picture bytes one call or one sync file carries. */
    const val MAX_PICTURE = 12 * 1024 * 1024

    /** Every name above in order, for the golden-string test both repos run. */
    val GOLDEN: String = listOf(
        VERSION.toString(), KEYBOARD_AUTHORITY, APP_AUTHORITY, API_AUTHORITY, APP_PACKAGE, KEYBOARD_PACKAGE, FILES_AUTHORITY,
        STATUS, SNAPSHOT, APPLY, ATTACHMENT, ATTACHMENT_PUT, AI_CONFIG, READ_IMAGE, APPEARANCE,
        LIST, SEARCH, GET, SAVE, APPEND, TASK_TOGGLE, TAGS, UNDO,
        STATE, V, CODE, VALUES, SINCE, BASE, UPSERTS, REMOVES, NAME, URI, ID, INDEX, TEXT,
        OK, OFF, ERROR,
        UNKNOWN_CALL, UNTRUSTED, STALE, INVALID, TOO_LARGE, NOT_FOUND, NO_TEXT, FAILED, LOCKED, ASK,
        SHARE_NONE, SHARE_ONCE, SHARE_FOLLOW,
        MAX_BODY.toString(), MAX_TITLE.toString(), MAX_TAGS_PER_NOTE.toString(), MAX_TAG.toString(), MAX_TAGS.toString(),
        MAX_PICTURE.toString(),
    ).joinToString("|")
}
