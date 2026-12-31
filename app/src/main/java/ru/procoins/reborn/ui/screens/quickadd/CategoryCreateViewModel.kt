package ru.procoins.reborn.ui.screens.quickadd

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.domain.model.IconScope
import ru.procoins.reborn.domain.usecase.CategoryCreateResult
import ru.procoins.reborn.domain.usecase.CreateCategoryUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshotCache
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.model.AccountIconUi
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toAccountIconUi
import ru.procoins.reborn.ui.model.toUiText

sealed interface CategoryCreateUiState {
    data object Loading : CategoryCreateUiState

    data class Error(val message: UiText) : CategoryCreateUiState

    @Immutable
    data class Content(
        val name: String = "",
        val icons: List<AccountIconUi> = emptyList(),
        val iconId: String = "",
        val nameError: Boolean = false,
        val saving: Boolean = false,
    ) : CategoryCreateUiState
}

sealed interface CategoryCreateUiEvent {
    data object Retry : CategoryCreateUiEvent
    data class NameChanged(val value: String) : CategoryCreateUiEvent
    data class IconSelected(val id: String) : CategoryCreateUiEvent
    data object Save : CategoryCreateUiEvent
}

sealed interface CategoryCreateUiEffect : UiEffect {
    data object Saved : CategoryCreateUiEffect
    data class ShowMessage(override val text: UiText) : CategoryCreateUiEffect, MessageEffect
}

/**
 * Экран новой статьи (расхода или поступления). Иконки приходят из tb_icon по SCOPES
 * выбранного вида; сохранение уходит на сервер через [CreateCategoryUseCase] и сразу
 * кладёт статью в локальную базу.
 */
class CategoryCreateViewModel(
    private val kind: CategoryKind,
    private val snapshotCache: LedgerSnapshotCache,
    private val createCategory: CreateCategoryUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow<CategoryCreateUiState>(CategoryCreateUiState.Loading)
    val uiState: StateFlow<CategoryCreateUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<CategoryCreateUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<CategoryCreateUiEffect> = _uiEffect.asSharedFlow()

    init {
        load()
    }

    fun handleEvent(event: CategoryCreateUiEvent) {
        when (event) {
            CategoryCreateUiEvent.Retry -> load()
            is CategoryCreateUiEvent.NameChanged -> updateContent {
                it.copy(name = event.value, nameError = false)
            }
            is CategoryCreateUiEvent.IconSelected -> updateContent { it.copy(iconId = event.id) }
            CategoryCreateUiEvent.Save -> save()
        }
    }

    private fun load() {
        _uiState.value = CategoryCreateUiState.Loading
        viewModelScope.launch {
            try {
                val snapshot = snapshotCache.get()
                val scope = if (kind == CategoryKind.Income) IconScope.Income else IconScope.Expense
                val icons = snapshot.icons
                    .filter { it.active && it.hasScope(scope) }
                    .sortedBy { it.position }
                val defaultIcon = icons.firstOrNull { it.iconName == DEFAULT_ICON_NAME } ?: icons.firstOrNull()
                _uiState.value = CategoryCreateUiState.Content(
                    icons = icons.map { it.toAccountIconUi() },
                    iconId = defaultIcon?.id.orEmpty(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = CategoryCreateUiState.Error(AppError.Unexpected(e.message).toUiText())
            }
        }
    }

    /** Свежий снимок нужен до закрытия экрана, чтобы доска показала статью без задержки. */
    private suspend fun refreshSnapshotAfterSave() {
        try {
            snapshotCache.refreshLocal()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Статья уже записана: снимок обновится при возврате на доску.
        }
    }

    private fun save() {
        val content = _uiState.value as? CategoryCreateUiState.Content ?: return
        if (content.saving) return
        updateContent { it.copy(saving = true, nameError = false) }
        viewModelScope.launch {
            try {
                when (val result = createCategory(kind, content.name, content.iconId)) {
                    CategoryCreateResult.Saved -> {
                        refreshSnapshotAfterSave()
                        updateContent { it.copy(saving = false) }
                        _uiEffect.emit(CategoryCreateUiEffect.Saved)
                    }
                    CategoryCreateResult.InvalidName -> updateContent {
                        it.copy(saving = false, nameError = true)
                    }
                    CategoryCreateResult.InvalidKind -> {
                        updateContent { it.copy(saving = false) }
                        _uiEffect.emit(CategoryCreateUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)))
                    }
                    is CategoryCreateResult.Failed -> {
                        updateContent { it.copy(saving = false) }
                        _uiEffect.emit(CategoryCreateUiEffect.ShowMessage(result.error.toUiText()))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateContent { it.copy(saving = false) }
                _uiEffect.emit(
                    CategoryCreateUiEffect.ShowMessage(AppError.Unexpected(e.message).toUiText()),
                )
            }
        }
    }

    private inline fun updateContent(
        transform: (CategoryCreateUiState.Content) -> CategoryCreateUiState.Content,
    ) {
        _uiState.update { state ->
            if (state is CategoryCreateUiState.Content) transform(state) else state
        }
    }

    private companion object {
        const val EFFECT_BUFFER = 1
        const val DEFAULT_ICON_NAME = "MoreHoriz"
    }
}
