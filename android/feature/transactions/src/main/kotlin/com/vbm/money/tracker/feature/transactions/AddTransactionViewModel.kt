package com.vbm.money.tracker.feature.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.AccountRepository
import com.vbm.money.tracker.core.data.CategoryRepository
import com.vbm.money.tracker.core.data.DebtDraft
import com.vbm.money.tracker.core.data.DebtRepository
import com.vbm.money.tracker.core.data.Environment
import com.vbm.money.tracker.core.data.TransactionDraft
import com.vbm.money.tracker.core.data.TransactionRepository
import com.vbm.money.tracker.core.data.ValidationException
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.DebtDirection
import com.vbm.money.tracker.core.model.MoneyDefaults
import com.vbm.money.tracker.core.model.TransactionType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject

/** What the person has typed or picked in the add sheet. */
data class AddForm(
    val editingId: UUID? = null,
    val type: TransactionType = TransactionType.EXPENSE,
    val amountText: String = "",
    val categoryId: UUID? = null,
    val sourceId: UUID? = null,
    val destinationId: UUID? = null,
    val date: LocalDate,
    /** Time of day kept from the original when editing; new entries use "now". */
    val time: LocalTime? = null,
    val note: String = "",
    /** Lent or borrowed: who it was. */
    val person: String = "",
    /** Lent or borrowed: off keeps it as a note only, so no source balance changes. */
    val movesMoney: Boolean = true,
    val error: ValidationException.Reason? = null,
) {
    val amount: Long? get() = AmountExpression.evaluate(amountText)
}

data class AddUiState(
    val form: AddForm,
    val accounts: List<Account>,
    val categories: List<Category>,
    val loaded: Boolean,
    /** Show the note box all the time (setting), rather than behind a note button. */
    val noteAlwaysShown: Boolean = false,
) {
    /** Where the entry goes if no category is picked: "Other expense" or "Other income". */
    val fallbackCategory: Category?
        get() = fallbackCategoryId?.let { id -> categories.firstOrNull { it.id == id } }
    internal val fallbackCategoryId: UUID? get() = form.type.categoryType().let(CategoryRepository::fallbackId)

    val canSave: Boolean
        get() = (form.amount ?: 0) > 0 && when (form.type) {
            TransactionType.EXPENSE -> form.sourceId != null
            TransactionType.INCOME -> form.destinationId != null
            TransactionType.LEND -> form.person.isNotBlank() && (!form.movesMoney || form.sourceId != null)
            TransactionType.BORROW -> form.person.isNotBlank() && (!form.movesMoney || form.destinationId != null)
            TransactionType.TRANSFER -> form.sourceId != null && form.destinationId != null && form.sourceId != form.destinationId
        }
}

sealed interface AddEvent {
    data object Saved : AddEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddTransactionViewModel @Inject constructor(
    private val transactions: TransactionRepository,
    accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val debts: DebtRepository,
    private val preferences: UserPreferencesRepository,
    private val env: Environment,
) : ViewModel() {
    private val form = MutableStateFlow(AddForm(date = LocalDate.now(env.clock)))
    private val loaded = MutableStateFlow(false)
    private val events = Channel<AddEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    private val accountList = accounts.observeAccounts()
    private val categoryList = form.map { it.type }.flatMapLatest { type ->
        categories.observe(type.categoryType())
    }

    val uiState: StateFlow<AddUiState> = combine(form, accountList, categoryList, loaded, preferences.noteAlwaysShown) { f, a, c, l, note ->
        AddUiState(f, a, c, l, note)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddUiState(form.value, emptyList(), emptyList(), false))

    private var started = false

    /** Call once when the sheet opens: either edit [transactionId] or start fresh, pre-picking [presetCategoryId]. */
    fun start(transactionId: UUID?, presetCategoryId: UUID?, presetType: TransactionType? = null) {
        if (started) return
        started = true
        viewModelScope.launch {
            val defaults = preferences.defaults.first()
            val accounts = accountList.first()
            if (transactionId != null) {
                val t = transactions.get(transactionId)
                if (t != null) {
                    val at = t.occurredAt.atZone(env.zone)
                    form.value = AddForm(
                        editingId = t.id, type = t.type, amountText = AmountExpression.fromMinor(t.amount),
                        categoryId = t.categoryId, sourceId = t.sourceAccountId, destinationId = t.destinationAccountId,
                        date = at.toLocalDate(), time = at.toLocalTime(), note = t.note.orEmpty(),
                    )
                }
            } else {
                form.update { it.withDefaults(presetType ?: TransactionType.EXPENSE, defaults, accounts) }
                if (presetCategoryId != null) form.update { it.copy(categoryId = presetCategoryId) }
            }
            loaded.value = true
        }
    }

    fun setType(type: TransactionType) = viewModelScope.launch {
        val defaults = preferences.defaults.first()
        val accounts = accountList.first()
        form.update { it.copy(categoryId = null, error = null).withDefaults(type, defaults, accounts) }
    }

    fun press(key: Char) = form.update { it.copy(amountText = AmountExpression.press(it.amountText, key), error = null) }
    /** Text from the phone keyboard: kept only as far as it can still become an amount (commas dropped). */
    fun setAmountText(text: String) = form.update {
        it.copy(amountText = text.filter { ch -> ch != ',' && ch != ' ' }.fold("") { acc, ch -> AmountExpression.press(acc, ch) }, error = null)
    }

    fun backspace() = form.update { it.copy(amountText = AmountExpression.backspace(it.amountText)) }
    fun clearAmount() = form.update { it.copy(amountText = "") }
    fun pickCategory(id: UUID) = form.update { it.copy(categoryId = if (it.categoryId == id) null else id, error = null) }
    fun pickSource(id: UUID) = form.update { it.copy(sourceId = id, error = null) }
    fun pickDestination(id: UUID) = form.update { it.copy(destinationId = id, error = null) }
    fun pickDate(date: LocalDate) = form.update { it.copy(date = date) }
    fun togglePin(c: Category) = viewModelScope.launch { categories.setPinned(c.id, !c.pinned) }
    fun unhide(c: Category) = viewModelScope.launch { categories.setHidden(c.id, false) }
    fun setNoteAlwaysShown(on: Boolean) = viewModelScope.launch { preferences.setNoteAlwaysShown(on) }
    fun setNote(note: String) = form.update { it.copy(note = note.take(500)) }
    fun setPerson(person: String) = form.update { it.copy(person = person.take(100), error = null) }
    fun setMovesMoney(on: Boolean) = form.update { it.copy(movesMoney = on, error = null) }

    private suspend fun fallbackFor(type: TransactionType): UUID? {
        val id = CategoryRepository.fallbackId(type.categoryType()) ?: return null
        // Only if it is really there (it is seeded on every phone and account).
        return id.takeIf { categories.get(it) != null }
    }

    fun save() = viewModelScope.launch {
        val f = form.value
        val amount = f.amount ?: return@launch
        val time = f.time ?: LocalTime.now(env.clock)
        val at = ZonedDateTime.of(f.date, time, env.zone).toInstant()
        if (f.type.isDebtMove && f.editingId == null) {
            // A new loan: it becomes a debt (Lent and borrowed), with its first money move.
            val lent = f.type == TransactionType.LEND
            val account = if (!f.movesMoney) null else if (lent) f.sourceId else f.destinationId
            try {
                debts.create(
                    DebtDraft(
                        person = f.person, direction = if (lent) DebtDirection.LENT else DebtDirection.BORROWED, amount = amount,
                        accountId = account, categoryId = f.categoryId, occurredAt = at, note = f.note,
                    ),
                )
                events.send(AddEvent.Saved)
            } catch (e: ValidationException) {
                form.update { it.copy(error = e.reason) }
            }
            return@launch
        }
        val draft = TransactionDraft(
            id = f.editingId,
            type = f.type,
            amount = amount,
            sourceAccountId = f.sourceId.takeIf { f.type != TransactionType.INCOME },
            destinationAccountId = f.destinationId.takeIf { f.type != TransactionType.EXPENSE },
            // Every expense and income gets a category: none picked means "Other expense" / "Other income".
            categoryId = f.categoryId ?: fallbackFor(f.type),
            occurredAt = at,
            note = f.note,
        )
        try {
            transactions.save(draft)
            events.send(AddEvent.Saved)
        } catch (e: ValidationException) {
            form.update { it.copy(error = e.reason) }
        }
    }
}

internal fun TransactionType.categoryType(): CategoryType = when (this) {
    TransactionType.INCOME -> CategoryType.INCOME
    TransactionType.EXPENSE -> CategoryType.EXPENSE
    TransactionType.TRANSFER -> CategoryType.TRANSFER
    TransactionType.LEND, TransactionType.BORROW -> CategoryType.DEBT
}

/** Pre-fills sources from the user's defaults: the default source pays, the default destination receives. */
internal fun AddForm.withDefaults(type: TransactionType, defaults: MoneyDefaults, accounts: List<Account>): AddForm {
    val ids = accounts.map { it.id }
    val source = defaults.defaultSourceId?.takeIf { it in ids } ?: ids.firstOrNull()
    val destination = defaults.defaultDestinationId?.takeIf { it in ids } ?: ids.firstOrNull()
    return when (type) {
        TransactionType.EXPENSE, TransactionType.LEND -> copy(type = type, sourceId = sourceId ?: source, destinationId = null)
        TransactionType.INCOME, TransactionType.BORROW -> copy(type = type, destinationId = destination, sourceId = null)
        TransactionType.TRANSFER -> {
            val from = sourceId ?: source
            copy(type = type, sourceId = from, destinationId = ids.firstOrNull { it != from })
        }
    }
}
