package com.caisse.vlm.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caisse.vlm.R
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.ThousandsTransformation
import com.caisse.vlm.ui.components.formatDate
import com.caisse.vlm.ui.components.movementColor
import com.caisse.vlm.ui.components.typeLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EditMovementScreen(
    nav: Nav,
    movementId: Long,
    initialType: MovementType,
    viewModel: EditMovementViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    LaunchedEffect(Unit) { viewModel.load(movementId, initialType) }
    val form by viewModel.form.collectAsStateWithLifecycle()
    val classifications by viewModel.classifications.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val pastLabels by viewModel.pastLabels.collectAsStateWithLifecycle()
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf<NewItem?>(null) }

    if (!form.loaded) return
    val typeColor = movementColor(form.type)
    val amountFocus = remember { FocusRequester() }
    // New movement: the keyboard opens on the amount, the first thing to type.
    LaunchedEffect(form.existing == null) { if (form.existing == null) amountFocus.requestFocus() }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ScreenHeader(
                stringResource(if (form.existing == null) R.string.new_movement else R.string.edit_movement),
                onBack = { nav.back() },
            )

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val types = listOf(MovementType.IN, MovementType.OUT, MovementType.OPENING)
                types.forEachIndexed { i, t ->
                    val color = movementColor(t)
                    SegmentedButton(
                        selected = form.type == t,
                        onClick = { viewModel.setType(t) },
                        shape = SegmentedButtonDefaults.itemShape(i, types.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = color.copy(alpha = 0.18f),
                            activeContentColor = color,
                        ),
                        label = { Text(stringResource(typeLabel(t)), maxLines = 1) },
                    )
                }
            }
            if (form.type == MovementType.OPENING) {
                Text(
                    stringResource(R.string.opening_help), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = form.amountText,
                onValueChange = viewModel::setAmount,
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
                label = { Text(stringResource(R.string.amount)) },
                suffix = { Text("Ar") },
                visualTransformation = ThousandsTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                isError = form.showErrors && form.amount == null,
                supportingText = if (form.showErrors && form.amount == null) {
                    { Text(stringResource(R.string.error_amount)) }
                } else null,
                textStyle = MaterialTheme.typography.headlineSmall.copy(color = typeColor, fontWeight = FontWeight.Bold),
                singleLine = true,
            )

            LabelField(
                value = form.label,
                onChange = viewModel::setLabel,
                suggestions = pastLabels,
                isError = form.showErrors && form.labelMissing,
                optional = form.type == MovementType.OPENING,
            )

            OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.CalendarMonth, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.date_value, formatDate(form.date)))
            }

            if (form.type != MovementType.OPENING) {
                Text(stringResource(R.string.classification), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = form.classificationId == null,
                        onClick = { viewModel.setClassification(null) },
                        label = { Text(stringResource(R.string.none)) },
                    )
                    classifications.filter { it.kind.accepts(form.type) || it.id == form.classificationId }.forEach { c ->
                        FilterChip(
                            selected = form.classificationId == c.id,
                            onClick = { viewModel.setClassification(c.id) },
                            label = { Text(c.name) },
                            leadingIcon = if (form.classificationId == c.id) {
                                { Icon(Icons.Outlined.Check, null, Modifier.padding(0.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = typeColor.copy(alpha = 0.18f),
                                selectedLabelColor = typeColor,
                                selectedLeadingIconColor = typeColor,
                            ),
                        )
                    }
                    AssistChip(
                        onClick = { newName = NewItem.CLASSIFICATION },
                        label = { Text(stringResource(R.string.other)) },
                        leadingIcon = { Icon(Icons.Outlined.Add, null) },
                    )
                }

                EventPicker(
                    events = events.filter { !it.closed || it.id == form.eventId },
                    selectedId = form.eventId,
                    onSelect = viewModel::setEvent,
                    onCreate = { newName = NewItem.EVENT },
                )
            }

            form.existing?.let { m ->
                if (m.updatedBy.isNotBlank()) {
                    Text(
                        // Lines imported from the old sheet carry the oldest possible time: no date to show.
                        if (m.updatedAt <= 1L) stringResource(R.string.imported_from, m.updatedBy)
                        else stringResource(R.string.last_change_by, m.updatedBy, formatDate(
                            Instant.ofEpochMilli(m.updatedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        )),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (form.existing != null) {
                OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.height(52.dp)) {
                    Icon(Icons.Outlined.Delete, stringResource(R.string.delete))
                }
            }
            Button(onClick = { viewModel.save { nav.back() } }, modifier = Modifier.weight(1f).height(52.dp)) {
                Text(stringResource(R.string.save))
            }
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = form.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        viewModel.setDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    pickDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_movement_title)) },
            text = { Text(stringResource(R.string.delete_movement_text)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.delete { nav.back() } }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    newName?.let { item ->
        NameDialog(
            title = stringResource(if (item == NewItem.CLASSIFICATION) R.string.new_classification else R.string.new_event),
            onDismiss = { newName = null },
            onConfirm = { name ->
                if (item == NewItem.CLASSIFICATION) viewModel.addClassification(name) else viewModel.addEvent(name)
                newName = null
            },
        )
    }
}

private enum class NewItem { CLASSIFICATION, EVENT }

/** Label with suggestions taken from the labels already used. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabelField(value: String, onChange: (String) -> Unit, suggestions: List<String>, isError: Boolean, optional: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val matches = remember(value, suggestions) {
        // Words starting with what was typed ("rak" finds "Rakitra…", not "Sitraka").
        val typed = value.trim()
        if (typed.length < 2) emptyList()
        else suggestions.filter { s ->
            !s.equals(typed, ignoreCase = true) &&
                (s.startsWith(typed, ignoreCase = true) ||
                    s.split(' ', '(', '/', '-').any { it.startsWith(typed, ignoreCase = true) })
        }.take(4)
    }
    ExposedDropdownMenuBox(expanded = expanded && matches.isNotEmpty(), onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it); expanded = true },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            label = { Text(stringResource(if (optional) R.string.label_optional else R.string.label)) },
            placeholder = { Text(stringResource(R.string.label_hint)) },
            isError = isError,
            supportingText = if (isError) {
                { Text(stringResource(R.string.error_label)) }
            } else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 3,
        )
        ExposedDropdownMenu(expanded = expanded && matches.isNotEmpty(), onDismissRequest = { expanded = false }) {
            matches.forEach { s ->
                DropdownMenuItem(text = { Text(s) }, onClick = { onChange(s); expanded = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventPicker(
    events: List<com.caisse.vlm.data.Event>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    onCreate: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = events.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected?.name ?: stringResource(R.string.no_event),
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            label = { Text(stringResource(R.string.event_optional)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.no_event)) }, onClick = { onSelect(null); expanded = false })
            events.forEach { e ->
                DropdownMenuItem(text = { Text(e.name) }, onClick = { onSelect(e.id); expanded = false })
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.new_event)) },
                leadingIcon = { Icon(Icons.Outlined.Add, null) },
                onClick = { expanded = false; onCreate() },
            )
        }
    }
}

/** Asks for a name (new classification or activity). */
@Composable
fun NameDialog(title: String, initial: String = "", onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    label = { Text(stringResource(R.string.name)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
