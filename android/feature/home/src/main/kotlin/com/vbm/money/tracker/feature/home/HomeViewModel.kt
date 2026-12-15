package com.vbm.money.tracker.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import com.vbm.money.tracker.core.data.AccountMode
import com.vbm.money.tracker.core.data.AccountRepository
import com.vbm.money.tracker.core.data.CategoryRepository
import com.vbm.money.tracker.core.data.Environment
import com.vbm.money.tracker.core.data.TransactionRepository
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.TransactionListItem
import com.vbm.money.tracker.core.model.TransactionType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject

/** One line of the Home list: a day header or a transaction. */
sealed interface HomeListItem {
    data class Day(val date: LocalDate) : HomeListItem
    data class Row(val item: TransactionListItem) : HomeListItem
}

data class HomeFilter(val query: String = "", val type: TransactionType? = null)

data class HomeUiState(
    val totalBalance: Long = 0,
    val month: PeriodTotals = PeriodTotals(0, 0),
    val quickAdd: List<Category> = emptyList(),
    val transactionCount: Int = 0,
    val isGuest: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    accounts: AccountRepository,
    categories: CategoryRepository,
    private val transactions: TransactionRepository,
    accountMode: AccountMode,
    env: Environment,
) : ViewModel() {
    private val zone: ZoneId = env.zone
    val filter = MutableStateFlow(HomeFilter())

    private val guest = flow { emit(accountMode.isGuest()) }

    /** Most used expense categories first, topped up with the first system ones for new users. */
    private val quickAdd: Flow<List<Category>> = combine(
        categories.observe(CategoryType.EXPENSE),
        transactions.observeTopExpenseCategoryIds(QUICK_ADD),
    ) { all, top ->
        val byId = all.associateBy { it.id }
        (top.mapNotNull { byId[it] } + all).distinctBy { it.id }.take(QUICK_ADD)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        accounts.observeTotalBalance(),
        transactions.observeMonthTotals(),
        quickAdd,
        transactions.observeCount(),
        guest,
    ) { balance, month, quick, count, isGuest ->
        HomeUiState(balance, month, quick, count, isGuest)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    val list: Flow<PagingData<HomeListItem>> = filter
        .debounce { if (it.query.isEmpty()) 0 else 250 }
        .flatMapLatest { f -> transactions.pagedTransactions(f.query, f.type) }
        .map { page -> page.withDayHeaders(zone) }
        .cachedIn(viewModelScope)

    fun setQuery(query: String) { filter.value = filter.value.copy(query = query) }
    fun setType(type: TransactionType?) { filter.value = filter.value.copy(type = type) }

    fun delete(id: UUID) = viewModelScope.launch { transactions.delete(id) }
    fun undoDelete(id: UUID) = viewModelScope.launch { transactions.restore(id) }

    private companion object {
        const val QUICK_ADD = 6
    }
}

internal fun PagingData<TransactionListItem>.withDayHeaders(zone: ZoneId): PagingData<HomeListItem> =
    map<TransactionListItem, HomeListItem> { HomeListItem.Row(it) }
        .insertSeparators { before, after ->
            val next = (after as? HomeListItem.Row)?.item?.transaction?.occurredAt?.atZone(zone)?.toLocalDate()
                ?: return@insertSeparators null
            val prev = (before as? HomeListItem.Row)?.item?.transaction?.occurredAt?.atZone(zone)?.toLocalDate()
            if (prev != next) HomeListItem.Day(next) else null
        }
