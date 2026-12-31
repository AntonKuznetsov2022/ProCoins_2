package ru.procoins.reborn.ui.screens.quickadd

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.Fixtures
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.domain.model.IconScope
import ru.procoins.reborn.domain.model.IconStyle
import ru.procoins.reborn.domain.model.LedgerIcon
import ru.procoins.reborn.domain.repository.CategorySyncRepository
import ru.procoins.reborn.domain.usecase.CreateCategoryUseCase
import ru.procoins.reborn.domain.usecase.LedgerSnapshot
import ru.procoins.reborn.ui.awaitState
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.testSnapshotCache

/** Новая статья: загрузка иконок по виду, выбор, валидация, сервер и ошибки. */
@OptIn(ExperimentalCoroutinesApi::class)
class CategoryCreateViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `иконки фильтруются по виду статьи, по умолчанию выбран «Другое»`() = runTest(dispatcher) {
        val repo = FakeCategorySyncRepository()
        val viewModel = viewModel(CategoryKind.Expense, snapshot(), repo)

        val state = awaitState(viewModel.uiState) { it is CategoryCreateUiState.Content }
            as CategoryCreateUiState.Content

        assertEquals(listOf("exp1", "exp2"), state.icons.map { it.id })
        assertEquals("exp2", state.iconId)
        assertEquals("MoreHoriz", state.icons.first { it.id == state.iconId }.iconName)
    }

    @Test
    fun `без «Другое» берётся первая иконка набора`() = runTest(dispatcher) {
        val repo = FakeCategorySyncRepository()
        val icons = listOf(icon("inc1", "AccountBalance", IconScope.Income, 10))
        val viewModel = viewModel(CategoryKind.Income, snapshot(icons), repo)

        val state = awaitState(viewModel.uiState) { it is CategoryCreateUiState.Content }
            as CategoryCreateUiState.Content

        assertEquals("inc1", state.iconId)
        assertEquals(listOf("inc1"), state.icons.map { it.id })
    }

    @Test
    fun `пустое имя не уходит на сервер и подсвечивает поле`() = runTest(dispatcher) {
        val repo = FakeCategorySyncRepository()
        val viewModel = viewModel(CategoryKind.Expense, snapshot(), repo)
        awaitState(viewModel.uiState) { it is CategoryCreateUiState.Content }

        viewModel.handleEvent(CategoryCreateUiEvent.Save)
        advanceUntilIdle()

        val state = viewModel.uiState.value as CategoryCreateUiState.Content
        assertTrue(state.nameError)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `сохранение уходит на сервер, сбрасывает снимок и закрывает экран`() = runTest(dispatcher) {
        val repo = FakeCategorySyncRepository()
        val cache = testSnapshotCache(load = { snapshot() }, scope = backgroundScope)
        val viewModel = CategoryCreateViewModel(
            kind = CategoryKind.Income,
            snapshotCache = cache,
            createCategory = CreateCategoryUseCase(repo),
        )
        awaitState(viewModel.uiState) { it is CategoryCreateUiState.Content }
        val effect = async { viewModel.uiEffect.first() }

        viewModel.handleEvent(CategoryCreateUiEvent.NameChanged("Премия"))
        viewModel.handleEvent(CategoryCreateUiEvent.IconSelected("inc1"))
        viewModel.handleEvent(CategoryCreateUiEvent.Save)
        advanceUntilIdle()

        assertEquals(
            listOf(Triple(CategoryKind.Income, "Премия", "inc1")),
            repo.calls,
        )
        assertEquals(CategoryCreateUiEffect.Saved, effect.await())
        assertFalse((viewModel.uiState.value as CategoryCreateUiState.Content).saving)
        assertEquals(1L, cache.version.value)
    }

    @Test
    fun `ошибка сети показывается сообщением, форма остаётся открытой`() = runTest(dispatcher) {
        val repo = FakeCategorySyncRepository()
        repo.result = ApiResult.Failure(AppError.Network)
        val viewModel = viewModel(CategoryKind.Expense, snapshot(), repo)
        awaitState(viewModel.uiState) { it is CategoryCreateUiState.Content }
        val effect = async { viewModel.uiEffect.first() }

        viewModel.handleEvent(CategoryCreateUiEvent.NameChanged("Аптека"))
        viewModel.handleEvent(CategoryCreateUiEvent.Save)
        advanceUntilIdle()

        assertEquals(
            CategoryCreateUiEffect.ShowMessage(UiText.Res(R.string.error_network)),
            effect.await(),
        )
        val state = viewModel.uiState.value as CategoryCreateUiState.Content
        assertFalse(state.saving)
        assertEquals("Аптека", state.name)
    }

    @Test
    fun `ошибка загрузки показывает Error и Retry перечитывает снимок`() = runTest(dispatcher) {
        var fails = true
        val cache = testSnapshotCache(
            load = {
                if (fails) error("db is locked")
                snapshot()
            },
            scope = backgroundScope,
        )
        val viewModel = CategoryCreateViewModel(
            kind = CategoryKind.Expense,
            snapshotCache = cache,
            createCategory = CreateCategoryUseCase(FakeCategorySyncRepository()),
        )

        awaitState(viewModel.uiState) { it is CategoryCreateUiState.Error }
        fails = false
        viewModel.handleEvent(CategoryCreateUiEvent.Retry)

        awaitState(viewModel.uiState) { it is CategoryCreateUiState.Content }
    }

    @Test
    fun `правка имени снимает ошибку и меняет состояние`() = runTest(dispatcher) {
        val viewModel = viewModel(CategoryKind.Expense, snapshot(), FakeCategorySyncRepository())
        awaitState(viewModel.uiState) { it is CategoryCreateUiState.Content }

        viewModel.handleEvent(CategoryCreateUiEvent.Save)
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value as CategoryCreateUiState.Content).nameError)

        viewModel.handleEvent(CategoryCreateUiEvent.NameChanged("Кафе"))
        val state = viewModel.uiState.value as CategoryCreateUiState.Content
        assertFalse(state.nameError)
        assertEquals("Кафе", state.name)
    }

    private fun TestScope.viewModel(
        kind: CategoryKind,
        snapshot: LedgerSnapshot,
        repo: CategorySyncRepository,
        cache: ru.procoins.reborn.domain.usecase.LedgerSnapshotCache? = null,
    ): CategoryCreateViewModel = CategoryCreateViewModel(
        kind = kind,
        snapshotCache = cache ?: testSnapshotCache(load = { snapshot }, scope = backgroundScope),
        createCategory = CreateCategoryUseCase(repo),
    )

    private fun snapshot(
        icons: List<LedgerIcon> = listOf(
            icon("inc1", "AccountBalance", IconScope.Income, 10),
            icon("inc2", "MoreHoriz", IconScope.Income, 20),
            icon("exp1", "CreditCard", IconScope.Expense, 10),
            icon("exp2", "MoreHoriz", IconScope.Expense, 20),
        ),
    ): LedgerSnapshot = LedgerSnapshot(
        transactions = emptyList(),
        categories = emptyList(),
        subcategories = emptyList(),
        rates = Fixtures.rates,
        icons = icons,
    )

    private fun icon(
        id: String,
        iconName: String,
        scope: IconScope,
        position: Int,
    ): LedgerIcon = LedgerIcon(
        id = id,
        code = id,
        iconName = iconName,
        style = IconStyle.Outlined,
        labelRu = iconName,
        scopes = setOf(scope),
        position = position,
    )

    private class FakeCategorySyncRepository : CategorySyncRepository {
        val calls = mutableListOf<Triple<CategoryKind, String, String>>()
        var result: ApiResult<Unit> = ApiResult.Ok(Unit)

        override suspend fun create(
            kind: CategoryKind,
            name: String,
            iconId: String,
        ): ApiResult<Unit> {
            calls += Triple(kind, name, iconId)
            return result
        }

        override suspend fun pushPending(): ApiResult<Int> = ApiResult.Ok(0)
    }
}
