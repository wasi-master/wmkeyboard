package com.wasimaster.wmkeyboard.core.ui

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalResources
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString

/**
 * Compose's `stringResource`, under the same name so a call reads the same,
 * except that a translation with a broken placeholder shows its text instead
 * of ending the app. [safeString] says where such translations come from.
 */
@Composable
@ReadOnlyComposable
fun stringResource(@StringRes id: Int): String = LocalResources.current.getString(id)

/** [stringResource] with values for its placeholders. */
@Composable
@ReadOnlyComposable
fun stringResource(@StringRes id: Int, vararg formatArgs: Any): String =
    LocalResources.current.safeString(id, *formatArgs)

/** [stringResource] for a plural without placeholders. */
@Composable
@ReadOnlyComposable
fun pluralStringResource(@PluralsRes id: Int, count: Int): String =
    LocalResources.current.getQuantityString(id, count)

/** [stringResource] for a plural. */
@Composable
@ReadOnlyComposable
fun pluralStringResource(@PluralsRes id: Int, count: Int, vararg formatArgs: Any): String =
    LocalResources.current.safeQuantityString(id, count, *formatArgs)
