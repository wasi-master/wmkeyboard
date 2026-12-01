package com.wasimaster.wmkeyboard.core.localllm

import java.io.IOException

/**
 * The prompt does not fit the model's context window, which can be smaller
 * than the one asked for: it shrinks when the phone is short of memory. A
 * type of its own so a caller that can send less tries again before it shows
 * an error; its message is the one to show.
 */
class PromptTooLongException(message: String) : IOException(message)
