package com.caisse.vlm.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.caisse.vlm.data.CashRepository
import com.caisse.vlm.data.Classification
import com.caisse.vlm.data.ClassificationKind
import com.caisse.vlm.data.Event
import com.caisse.vlm.data.Movement
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.ui.components.parseAriary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

data class MovementForm(
    val loaded: Boolean = false,
    val existing: Movement? = null,
    val type: MovementType = MovementType.IN,
    val date: LocalDate = LocalDate.now(),
    val amountText: String = "",
    val label: String = "",
    val classificationId: Long? = null,
    val eventId: Long? = null,
    val showErrors: Boolean = false,
) {
    val amount: Long? get() = parseAriary(amountText)?.takeIf { it > 0 }
    val labelMissing: Boolean get() = label.isBlank() && type != MovementType.OPENING
    val isValid: Boolean get() = amount != null && !labelMissing
}

class EditMovementViewModel(private val repo: CashRepository) : ViewModel() {
    private val _form = MutableStateFlow(MovementForm())
    val form: StateFlow<MovementForm> = _form.asStateFlow()

    val classifications: StateFlow<List<Classification>> =
        repo.classifications.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val events: StateFlow<List<Event>> =
        repo.events.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Labels already used, most frequent first: suggested while typing. */
    val pastLabels: StateFlow<List<String>> = MutableStateFlow<List<String>>(emptyList()).also { flow ->
        viewModelScope.launch {
            flow.value = repo.movements.first().map { it.label.trim() }.filter { it.isNotEmpty() }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        }
    }

    private var started = false

    fun load(id: Long, type: MovementType) {
        if (started) return
        started = true
        viewModelScope.launch {
            val m = if (id != 0L) repo.movement(id) else null
            _form.value = if (m == null) MovementForm(loaded = true, type = type)
            else MovementForm(
                loaded = true, existing = m, type = m.type, date = m.date,
                amountText = m.amount.toString(), label = m.label,
                classificationId = m.classificationId, eventId = m.eventId,
            )
        }
    }

    fun setType(t: MovementType) = _form.update { f ->
        val keep = f.classificationId?.let { id -> classifications.value.firstOrNull { it.id == id }?.kind?.accepts(t) } == true
        f.copy(type = t, classificationId = f.classificationId.takeIf { keep })
    }

    fun setDate(d: LocalDate) = _form.update { it.copy(date = d) }
    fun setAmount(text: String) = _form.update { it.copy(amountText = text.filter(Char::isDigit).take(13)) }
    fun setLabel(text: String) = _form.update { it.copy(label = text) }
    fun setClassification(id: Long?) = _form.update { it.copy(classificationId = id) }
    fun setEvent(id: Long?) = _form.update { it.copy(eventId = id) }

    /** Creates a classification from the form and selects it. */
    fun addClassification(name: String) {
        val type = _form.value.type
        val c = Classification(
            name = name.trim(),
            kind = if (type == MovementType.OUT) ClassificationKind.OUT else ClassificationKind.IN,
            position = (classifications.value.maxOfOrNull { it.position } ?: 0) + 1,
            uid = UUID.randomUUID().toString(),
        )
        viewModelScope.launch {
            repo.saveClassification(c)
            val created = repo.classifications.first().firstOrNull { it.uid == c.uid }
            setClassification(created?.id)
        }
    }

    /** Creates an activity from the form and selects it. */
    fun addEvent(name: String) {
        val e = Event(name = name.trim(), date = _form.value.date)
        viewModelScope.launch {
            repo.saveEvent(e)
            val created = repo.events.first().firstOrNull { it.uid == e.uid }
            setEvent(created?.id)
        }
    }

    /** Saves and calls [onDone]; shows the errors instead when the form is incomplete. */
    fun save(onDone: () -> Unit) {
        val f = _form.value
        if (!f.isValid) {
            _form.update { it.copy(showErrors = true) }
            return
        }
        val base = f.existing ?: Movement(date = f.date, label = "", type = f.type, amount = 0)
        val m = base.copy(
            date = f.date,
            label = f.label.trim(),
            type = f.type,
            amount = f.amount!!,
            classificationId = f.classificationId.takeIf { f.type != MovementType.OPENING },
            eventId = f.eventId.takeIf { f.type != MovementType.OPENING },
        )
        viewModelScope.launch {
            repo.saveMovement(m)
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val m = _form.value.existing ?: return
        viewModelScope.launch {
            repo.deleteMovement(m)
            onDone()
        }
    }
}
