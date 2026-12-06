package com.example.plantry.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.FilterAlt as OutlinedFilterAlt
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.plantry.R

/** The app bar's filter icon: opens the filter sheet; filled with a badge counting every filter that is on. */
@Composable
fun FilterButton(active: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        BadgedBox(badge = { if (active > 0) Badge { Text("$active") } }) {
            Icon(
                if (active > 0) Icons.Filled.FilterAlt else Icons.Outlined.OutlinedFilterAlt,
                contentDescription = stringResource(R.string.filter_open),
            )
        }
    }
}

/**
 * A filter sheet's page: "Filter" with the reset icon while [canReset], the [content] sections,
 * then a button saying how many are left ([showLabel]) that closes the sheet.
 */
@Composable
fun FilterSheetPage(
    canReset: Boolean,
    onReset: () -> Unit,
    showLabel: String,
    onDone: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 24.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.filter_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (canReset) {
                IconButton(onClick = onReset) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = stringResource(R.string.filter_reset))
                }
            }
        }
        content()
        Button(onClick = onDone, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(showLabel)
        }
    }
}

/** A heading and its chips, wrapping onto more lines when they don't fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterSection(title: String, chips: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

/** The filters that are on, each with an "X" that switches it off, in one row scrolling sideways; nothing while none is on. */
@Composable
fun ActiveFilterRow(labels: List<String>, onRemove: (Int) -> Unit) {
    if (labels.isEmpty()) return
    FilterRows(
        listOf<FilterRow> {
            labels.forEachIndexed { index, label ->
                RemovableChip(label, stringResource(R.string.filter_remove, label)) { onRemove(index) }
            }
        },
    )
}
