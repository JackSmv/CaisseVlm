package com.caisse.vlm.ui.journal

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.caisse.vlm.R
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.ExportFormat
import com.caisse.vlm.data.ExportLabels
import com.caisse.vlm.data.ExportSelection
import com.caisse.vlm.data.Letterhead
import com.caisse.vlm.data.Period
import com.caisse.vlm.i18n.L10n
import com.caisse.vlm.ui.components.InfoHint
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Starts an export: asks where to save the file (system "save as" screen), then writes it.
 * Returns the function to call with the dialog's choice.
 */
@Composable
fun rememberJournalExporter(viewModel: JournalViewModel): (ExportRequest) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val onFile: (android.net.Uri?) -> Unit = { uri ->
        val request = viewModel.pendingExport
        viewModel.pendingExport = null
        if (uri != null && request != null) {
            scope.launch {
                val ok = runCatching {
                    val letterhead = if (request.format == ExportFormat.PDF) letterhead(context) else null
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
                        viewModel.export(out, request.format, request.years, request.selection, exportLabels(request), letterhead)
                    }
                }.isSuccess
                Toast.makeText(context, L10n.string(if (ok) R.string.export_done else R.string.export_failed),
                    Toast.LENGTH_LONG).show()
            }
        }
    }
    val saveXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.XLSX.mimeType), onFile)
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ExportFormat.PDF.mimeType), onFile)
    return remember(viewModel) {
        { request ->
            viewModel.pendingExport = request
            val years = request.years
            val range = if (years.size == 1) "${years[0]}" else "${years.first()}-${years.last()}"
            val name = L10n.string(R.string.export_file_name, range, request.format.extension)
            when (request.format) {
                ExportFormat.XLSX -> saveXlsx.launch(name)
                ExportFormat.PDF -> savePdf.launch(name)
            }
        }
    }
}

/** Letterhead of every PDF page: FLM Toby Fanantenana logo, the association's names, VLM logo. */
private fun letterhead(context: Context): Letterhead {
    fun asset(name: String) = runCatching { context.assets.open(name).use { it.readBytes() } }.getOrNull()
    return Letterhead(asset("pdf_logo_flm.jpg"), asset("pdf_logo_vlm.jpg"), LETTERHEAD_LINES)
}

/** Names on the association's papers (never translated). */
private val LETTERHEAD_LINES = listOf(
    "FIANGONANA LOTERANA MALAGASY",
    "SYNODAM-PARITANY ANTANANARIVO",
    "FILEOVANA FAHAMARINANA 67 Ha",
    "FITANDREMANA FLM Toby Fanantenana 67 Ha",
    "SAMPANA VOKOVOKOMANGA FLM Toby Fanantenana 67ha",
)

/**
 * Texts of the files, in the app language (the one chosen in Settings, not the phone's): read through
 * [L10n], like every text computed outside a screen.
 */
private fun exportLabels(request: ExportRequest): ExportLabels = ExportLabels(
    sheetName = { L10n.string(R.string.export_sheet_name, it) },
    openingLabel = { L10n.string(R.string.export_opening_label, it) },
    total = L10n.string(R.string.total),
    headers = listOf(R.string.export_col_date, R.string.export_col_label, R.string.export_col_in,
        R.string.export_col_out, R.string.export_col_balance).map { L10n.string(it) },
    title = { L10n.string(R.string.pdf_title, it) },
    note = request.note,
    broughtForward = L10n.string(R.string.pdf_brought_forward),
    carriedForward = L10n.string(R.string.pdf_carried_forward),
    footer = L10n.string(R.string.export_footer, L10n.string(R.string.brand_title),
        LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))),
    pageNumber = { p, n -> L10n.string(R.string.pdf_page, p, n) },
    // "Pastora" is a title, the same in every language.
    signatures = listOf("Pastora", L10n.string(R.string.pdf_sign_president), L10n.string(R.string.pdf_sign_treasurer)),
)

/**
 * Export choices: format, years, classifications and activities (all selected at first; the years
 * default to the year shown in the journal, if any).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalExportDialog(
    years: List<Int>,
    classifications: List<Classification>,
    events: List<Event>,
    period: Period,
    onDismiss: () -> Unit,
    onExport: (ExportRequest) -> Unit,
) {
    var format by rememberSaveable { mutableStateOf(ExportFormat.XLSX) }
    val shownYear = when (period) {
        is Period.Year -> period.year
        is Period.Month -> period.month.year
        Period.All -> null
    }?.takeIf { it in years }
    val selectedYears = remember(years) { mutableStateListOf<Int>().apply { addAll(shownYear?.let(::listOf) ?: years) } }

    val unclassified = stringResource(R.string.unclassified)
    val noEvent = stringResource(R.string.no_event)
    val classOptions = remember(classifications, unclassified) {
        classifications.map { Option(it.id, it.name) } + Option(null, unclassified)
    }
    val eventOptions = remember(events, noEvent) { events.map { Option(it.id, it.name) } + Option(null, noEvent) }
    val selectedClasses = remember(classOptions) { mutableStateListOf<Long?>().apply { addAll(classOptions.map { it.id }) } }
    val selectedEvents = remember(eventOptions) { mutableStateListOf<Long?>().apply { addAll(eventOptions.map { it.id }) } }
    val partial = selectedClasses.size < classOptions.size || selectedEvents.size < eventOptions.size

    val classesLabel = stringResource(R.string.export_note_classifications)
    val eventsLabel = stringResource(R.string.export_note_events)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_title)) },
        text = {
            if (years.isEmpty()) {
                Text(stringResource(R.string.empty_journal))
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.export_format))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val formats = listOf(ExportFormat.XLSX to R.string.format_xlsx, ExportFormat.PDF to R.string.format_pdf)
                        formats.forEachIndexed { i, (f, label) ->
                            SegmentedButton(selected = format == f, onClick = { format = f },
                                shape = SegmentedButtonDefaults.itemShape(i, formats.size),
                                label = { Text(stringResource(label), maxLines = 1) })
                        }
                    }

                    val yearOptions = years.asReversed().map { Option(it.toLong(), it.toString()) }
                    val yearIds = selectedYears.map<Int, Long?> { it.toLong() }
                    MultiSelect(stringResource(R.string.export_years), yearOptions, yearIds,
                        hint = stringResource(R.string.export_help),
                        onToggleAll = { all ->
                            selectedYears.clear()
                            if (all) selectedYears.addAll(years)
                        }) { id ->
                        val y = id!!.toInt()
                        if (y in selectedYears) selectedYears.remove(y) else selectedYears.add(y)
                    }

                    MultiSelect(stringResource(R.string.classifications), classOptions, selectedClasses,
                        hint = stringResource(R.string.hint_export_selection),
                        onToggleAll = { selectedClasses.setAll(it, classOptions) }) { selectedClasses.toggle(it) }

                    MultiSelect(stringResource(R.string.events), eventOptions, selectedEvents,
                        hint = stringResource(R.string.hint_export_selection),
                        onToggleAll = { selectedEvents.setAll(it, eventOptions) }) { selectedEvents.toggle(it) }

                    // The yearly carry-over is explained by the "i" of the years; only the partial-selection warning stays visible.
                    if (partial) {
                        Text(stringResource(R.string.export_partial_help), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val allClasses = selectedClasses.size == classOptions.size
                    val allEvents = selectedEvents.size == eventOptions.size
                    val note = listOfNotNull(
                        if (allClasses) null else classesLabel.format(names(classOptions, selectedClasses)),
                        if (allEvents) null else eventsLabel.format(names(eventOptions, selectedEvents)),
                    ).joinToString("  ·  ").ifEmpty { null }
                    onExport(
                        ExportRequest(
                            format = format,
                            years = selectedYears.sorted(),
                            selection = ExportSelection(
                                classificationIds = if (allClasses) null else selectedClasses.toSet(),
                                eventIds = if (allEvents) null else selectedEvents.toSet(),
                            ),
                            note = note,
                        ),
                    )
                },
                enabled = selectedYears.isNotEmpty() && selectedClasses.isNotEmpty() && selectedEvents.isNotEmpty(),
            ) { Text(stringResource(R.string.export)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A choice of the dialog; [id] null = "unclassified" / "no activity". */
private data class Option(val id: Long?, val name: String)

private fun names(options: List<Option>, selected: Collection<Long?>): String =
    options.filter { it.id in selected }.joinToString(", ") { it.name }

private fun SnapshotStateList<Long?>.toggle(id: Long?) {
    if (id in this) remove(id) else add(id)
}

private fun SnapshotStateList<Long?>.setAll(all: Boolean, options: List<Option>) {
    clear()
    if (all) addAll(options.map { it.id })
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary)
}

/**
 * A choice of the dialog: a dropdown field ("All", "3 selected") whose menu ticks the options, then only
 * the selected options as chips (tap one to take it out).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiSelect(
    title: String,
    options: List<Option>,
    selected: List<Long?>,
    hint: String? = null,
    onToggleAll: (selectAll: Boolean) -> Unit,
    onToggle: (Long?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val count = options.count { it.id in selected }
    val all = count == options.size
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(title)
            if (hint != null) InfoHint(hint, title = title)
        }
        Box {
            Surface(
                onClick = { open = true },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (open) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            all -> stringResource(R.string.export_all_selected, options.size)
                            count == 0 -> stringResource(R.string.export_none_selected)
                            else -> pluralStringResource(R.plurals.export_n_selected, count, count)
                        },
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                        color = if (count == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(Icons.Outlined.ArrowDropDown, null)
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.period_all_short), fontWeight = FontWeight.Bold) },
                    leadingIcon = {
                        TriStateCheckbox(
                            state = when (count) { options.size -> ToggleableState.On; 0 -> ToggleableState.Off; else -> ToggleableState.Indeterminate },
                            onClick = null,
                        )
                    },
                    onClick = { onToggleAll(!all) },
                )
                HorizontalDivider()
                options.forEach { o ->
                    DropdownMenuItem(
                        text = { Text(o.name) },
                        leadingIcon = { Checkbox(checked = o.id in selected, onCheckedChange = null) },
                        onClick = { onToggle(o.id) },
                    )
                }
            }
        }
        when {
            all -> Text(stringResource(R.string.export_all_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            count > 0 -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.filter { it.id in selected }.forEach { o -> Chip(o.name) { onToggle(o.id) } }
            }
        }
    }
}

/** A selected option; tapping it (or its cross) takes it out of the selection. */
@Composable
private fun Chip(label: String, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = { Icon(Icons.Outlined.Close, stringResource(R.string.clear), Modifier.size(InputChipDefaults.IconSize)) },
        colors = InputChipDefaults.inputChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary,
        ),
    )
}
