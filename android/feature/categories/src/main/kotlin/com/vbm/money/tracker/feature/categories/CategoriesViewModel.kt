package com.vbm.money.tracker.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.CategoryRepository
import com.vbm.money.tracker.core.data.ValidationException
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.GuestLimitReachedException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class CategoryEditor(
    val id: UUID? = null,
    val name: String = "",
    val icon: String = "gift",
    val color: String = CATEGORY_COLORS.first(),
    val error: ValidationException.Reason? = null,
)

data class CategoriesUiState(
    val type: CategoryType = CategoryType.EXPENSE,
    val categories: List<Category> = emptyList(),
    val editor: CategoryEditor? = null,
    val limitReached: Boolean = false,
)

/** Colours offered for custom categories (Material 600 tones that read on light and dark). */
val CATEGORY_COLORS = listOf("#E53935", "#D81B60", "#8E24AA", "#3949AB", "#039BE5", "#00897B", "#43A047", "#FB8C00", "#6D4C41", "#546E7A")

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val categories: CategoryRepository,
) : ViewModel() {
    private val type = MutableStateFlow(CategoryType.EXPENSE)
    private val editor = MutableStateFlow<CategoryEditor?>(null)
    private val limitReached = MutableStateFlow(false)

    val uiState: StateFlow<CategoriesUiState> = combine(
        type,
        type.flatMapLatest { categories.observe(it, includeArchived = true) },
        editor,
        limitReached,
    ) { t, list, e, limit -> CategoriesUiState(t, list, e, limit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    fun setType(t: CategoryType) { type.value = t }
    fun startAdd() { editor.value = CategoryEditor() }
    fun startEdit(c: Category) {
        if (c.isSystem) return
        editor.value = CategoryEditor(c.id, c.name, c.icon ?: "gift", c.color ?: CATEGORY_COLORS.first())
    }
    fun edit(change: (CategoryEditor) -> CategoryEditor) = editor.update { it?.let(change)?.copy(error = null) }
    fun closeEditor() { editor.value = null }
    fun dismissLimit() { limitReached.value = false }

    fun saveEditor() = viewModelScope.launch {
        val e = editor.value ?: return@launch
        try {
            if (e.id == null) categories.create(e.name, type.value, e.icon, e.color) else categories.update(e.id, e.name, e.icon, e.color)
            editor.value = null
        } catch (ex: ValidationException) {
            editor.update { it?.copy(error = ex.reason) }
        } catch (ex: GuestLimitReachedException) {
            editor.value = null
            limitReached.value = true
        }
    }

    fun togglePin(c: Category) = viewModelScope.launch { categories.setPinned(c.id, !c.pinned) }
    fun toggleHidden(c: Category) = viewModelScope.launch { categories.setHidden(c.id, !c.hidden) }

    /** Moves a pinned category one place up (-1) or down (+1). */
    fun movePin(c: Category, by: Int) = viewModelScope.launch {
        val pinned = uiState.value.categories.filter { it.pinned }.sortedBy { it.pinOrder }.toMutableList()
        val i = pinned.indexOfFirst { it.id == c.id }
        val j = i + by
        if (i < 0 || j !in pinned.indices) return@launch
        pinned.add(j, pinned.removeAt(i))
        categories.reorderPins(pinned.map { it.id })
    }

    fun setArchived(c: Category, archived: Boolean) = viewModelScope.launch {
        if (!c.isSystem) categories.setArchived(c.id, archived)
    }
}
