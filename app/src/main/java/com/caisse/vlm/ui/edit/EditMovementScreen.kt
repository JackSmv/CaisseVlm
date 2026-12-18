package com.caisse.vlm.ui.edit

import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import com.caisse.vlm.data.HistoryEntity
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.ui.AppViewModelProvider
import com.caisse.vlm.ui.Nav
import com.caisse.vlm.ui.components.RoundIconButton
import com.caisse.vlm.ui.components.ScreenHeader
import com.caisse.vlm.ui.components.ThousandsTransformation
import com.caisse.vlm.ui.components.formatDate
import com.caisse.vlm.ui.components.movementColor
import com.caisse.vlm.ui.components.typeLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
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
    // What to create, and the text typed in its search field (it fills in the name).
    var newName by remember { mutableStateOf<Pair<NewItem, String>?>(null) }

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
            ) {
                form.existing?.let { m ->
                    RoundIconButton(onClick = { nav.history(HistoryEntity.MOVEMENT, m.uid, m.label) }) {
                        Icon(Icons.Outlined.History, stringResource(R.string.history))
                    }
                }
            }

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
                DropdownPicker(
                    label = stringResource(R.string.classification),
                    noneLabel = stringResource(R.string.unclassified),
                    items = classifications.filter { it.kind.accepts(form.type) || it.id == form.classificationId }
                        .map { it.id to it.name },
                    selectedId = form.classificationId,
                    onSelect = viewModel::setClassification,
                    createLabel = stringResource(R.string.new_classification),
                    onCreate = { typed -> newName = NewItem.CLASSIFICATION to typed },
                )

                DropdownPicker(
                    label = stringResource(R.string.event_optional),
                    noneLabel = stringResource(R.string.no_event),
                    items = events.filter { !it.closed || it.id == form.eventId }.map { it.id to it.name },
                    selectedId = form.eventId,
                    onSelect = viewModel::setEvent,
                    createLabel = stringResource(R.string.new_event),
                    onCreate = { typed -> newName = NewItem.EVENT to typed },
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

    newName?.let { (item, typed) ->
        NameDialog(
            initial = typed,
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

/** Lower case without accents, to search "eglise" in "Église". */
private fun String.folded(): String =
    java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/**
 * Searchable dropdown (classification, activity): typing in the field filters the list; "none" first, then
 * the matching [items] (id to name). The entry creating a new one always stays at the bottom, and gets the
 * text typed so far as its name.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownPicker(
    label: String,
    noneLabel: String,
    items: List<Pair<Long, String>>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    createLabel: String,
    onCreate: (typed: String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val selectedName = items.firstOrNull { it.first == selectedId }?.second ?: noneLabel
    val matches = remember(items, query) {
        val q = query.trim().folded()
        if (q.isEmpty()) items else items.filter { it.second.folded().contains(q) }
    }
    fun close() { expanded = false; query = "" }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (it) expanded = true else close() }) {
        OutlinedTextField(
            // Closed: the current choice. Open: the search text, the current choice as a hint.
            value = if (expanded) query else selectedName,
            onValueChange = { query = it; expanded = true },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            label = { Text(label) },
            placeholder = if (expanded) {
                { Text(selectedName) }
            } else null,
            leadingIcon = if (expanded) {
                { Icon(Icons.Outlined.Search, null) }
            } else null,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = ::close) {
            // The choices scroll; the "new" entry below them is always in sight.
            Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                if (query.isBlank()) {
                    DropdownMenuItem(
                        text = { Text(noneLabel) },
                        trailingIcon = if (selectedId == null) {
                            { Icon(Icons.Outlined.Check, null) }
                        } else null,
                        onClick = { onSelect(null); close() },
                    )
                }
                matches.forEach { (id, name) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        trailingIcon = if (id == selectedId) {
                            { Icon(Icons.Outlined.Check, null) }
                        } else null,
                        onClick = { onSelect(id); close() },
                    )
                }
                if (matches.isEmpty() && query.isNotBlank()) {
                    Text(
                        stringResource(R.string.no_match), Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = {
                    Text(
                        if (query.isBlank()) createLabel else stringResource(R.string.create_named, createLabel, query.trim()),
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                    )
                },
                leadingIcon = { Icon(Icons.Outlined.Add, null, tint = MaterialTheme.colorScheme.primary) },
                onClick = {
                    val typed = query.trim()
                    close()
                    onCreate(typed)
                },
            )
        }
    }
}

/** Asks for a name (new classification or activity). */
@Composable
fun NameDialog(title: String, initial: String = "", onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    // Cursor after the pre-filled name (text typed in the search field), keyboard open.
    var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    modifier = Modifier.focusRequester(focus),
                    label = { Text(stringResource(R.string.name)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.text) }, enabled = text.text.isNotBlank()) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
