package org.skepsun.kototoro.core.ui.details

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.skepsun.kototoro.core.ui.text.uiString

data class CatalogSourceOption(val sourceName: String, val title: String, val summary: String, val selected: Boolean)

@Composable
fun CatalogSourceDialog(
    title: String,
    options: List<CatalogSourceOption>,
    loading: Boolean,
    hasSources: Boolean,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onCoverage: (() -> Unit)? = null,
    incomplete: Boolean = false,
    extraContent: (@Composable () -> Unit)? = null,
    onSearchAll: (() -> Unit)? = null,
    onAddSources: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (loading) {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                } else if (options.isEmpty()) {
                    Text(uiString(when {
                        incomplete -> "catalog_sources_incomplete"
                        hasSources -> "popular_catalog_sources_empty"
                        else -> "popular_catalog_no_sources"
                    }))
                    // Nothing to pick from: retrying is not the only way forward.
                    onSearchAll?.let { TextButton(onClick = it) { Text(uiString("search_everywhere")) } }
                    onAddSources?.let { TextButton(onClick = it) { Text(uiString("manage_sources")) } }
                }
                if (options.isNotEmpty() && onCoverage != null) {
                    TextButton(onClick = onCoverage) { Text(uiString("catalog_compare_editions")) }
                }
                options.forEach { option ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(option.selected, role = Role.RadioButton, onClick = { onSelect(option.sourceName) })
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option.selected, onClick = null)
                        Column {
                            Text(option.title, style = MaterialTheme.typography.bodyLarge)
                            Text(option.summary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                extraContent?.invoke()
            }
        },
        dismissButton = {
            TextButton(onClick = onRefresh, enabled = !loading) { Text(uiString("retry")) }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(uiString("close")) } },
    )
}
