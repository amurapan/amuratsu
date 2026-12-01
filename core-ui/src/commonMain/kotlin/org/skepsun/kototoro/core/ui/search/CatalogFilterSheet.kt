package org.skepsun.kototoro.core.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.skepsun.kototoro.core.ui.text.uiString

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogFilterSheet(
    statusLabels: List<String>,
    initialStatusIndex: Int,
    initialYear: Int?,
    validYears: IntRange,
    onApply: (statusIndex: Int, year: Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var statusIndex by rememberSaveable { mutableStateOf(initialStatusIndex) }
    var year by rememberSaveable { mutableStateOf(initialYear?.toString().orEmpty()) }
    val parsedYear = year.toIntOrNull()?.takeIf { it in validYears }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(uiString("filter"), style = MaterialTheme.typography.headlineSmall)
            Text(uiString("status"), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                statusLabels.forEachIndexed { index, label ->
                    FilterChip(statusIndex == index, { statusIndex = index }, label = { Text(label) })
                }
            }
            OutlinedTextField(
                value = year,
                onValueChange = { value -> year = value.filter { it in '0'..'9' }.take(4) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(uiString("year")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = year.length == 4 && parsedYear == null,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onApply(0, null) }, enabled = statusIndex != 0 || year.isNotEmpty()) {
                    Text(uiString("reset"))
                }
                Button(onClick = { onApply(statusIndex, parsedYear) }, enabled = year.isEmpty() || parsedYear != null) {
                    Text(uiString("apply"))
                }
            }
        }
    }
}
