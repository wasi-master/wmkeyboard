package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Close
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Search

/**
 * The head of a list of every tool (#1719): a field that narrows it by name
 * ([matchesToolSearch]) and a chip for each order it can be in. Over the App
 * list switches of Tools › Shortcuts to tools, and over the list a launcher
 * opens to add one of them.
 */
@Composable
internal fun <T> ToolListFilter(
    query: String,
    onQuery: (String) -> Unit,
    orders: List<Pair<T, String>>,
    order: T,
    onOrder: (T) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text(stringResource(R.string.tools_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(CommonR.string.common_clear))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for ((choice, label) in orders) {
                FilterChip(
                    selected = order == choice,
                    onClick = { onOrder(choice) },
                    label = { Text(label) },
                )
            }
        }
    }
}

/** Whether every word of [query] is somewhere in [name], accents and case aside. An empty query matches everything. */
internal fun matchesToolSearch(name: String, query: String): Boolean {
    val text = normalizeForSearch(name)
    return normalizeForSearch(query).split(' ').all { it in text }
}
