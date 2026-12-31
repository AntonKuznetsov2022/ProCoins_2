package ru.procoins.reborn.ui.screens.form

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.ApiResult
import ru.procoins.reborn.domain.model.AppError
import ru.procoins.reborn.domain.model.Category
import ru.procoins.reborn.domain.model.CheckoutEntry
import ru.procoins.reborn.domain.model.CheckoutSaveResult
import ru.procoins.reborn.domain.model.Dates
import ru.procoins.reborn.domain.model.Money
import ru.procoins.reborn.domain.model.NewTransaction
import ru.procoins.reborn.domain.model.Receipt
import ru.procoins.reborn.domain.model.ReceiptQr
import ru.procoins.reborn.domain.model.SaveTransactionResult
import ru.procoins.reborn.domain.model.Subcategory
import ru.procoins.reborn.domain.model.Tag
import ru.procoins.reborn.domain.model.Transaction
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.domain.model.TransactionValidation
import ru.procoins.reborn.domain.usecase.BuildCheckoutFromReceiptUseCase
import ru.procoins.reborn.domain.usecase.DESCRIPTION_LIMIT
import ru.procoins.reborn.domain.usecase.FetchReceiptUseCase
import ru.procoins.reborn.domain.usecase.CreateTagUseCase
import ru.procoins.reborn.domain.usecase.DeleteSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.DeleteTransactionUseCase
import ru.procoins.reborn.domain.usecase.GetRatesUseCase
import ru.procoins.reborn.domain.usecase.LoadAllSubcategoriesUseCase
import ru.procoins.reborn.domain.usecase.LoadTransactionFormUseCase
import ru.procoins.reborn.domain.usecase.SaveCheckoutUseCase
import ru.procoins.reborn.domain.usecase.SaveSplitPurchaseUseCase
import ru.procoins.reborn.domain.usecase.SaveTransactionUseCase
import ru.procoins.reborn.domain.usecase.categoriesFor
import ru.procoins.reborn.ui.components.MessageEffect
import ru.procoins.reborn.ui.components.UiEffect
import ru.procoins.reborn.ui.format.formatAmountInput
import ru.procoins.reborn.ui.format.sanitizeAmountInput
import ru.procoins.reborn.ui.format.parseAmountInput
import ru.procoins.reborn.ui.model.UiText
import ru.procoins.reborn.ui.model.toUiText

/** Допуск сверки суммы строк с итогом чека: копейки не считаем расхождением. */
private const val TOTAL_MISMATCH_DELTA = 0.01

/** Строка формы: статья позиции, подкатегория, сумма в валюте операции и комментарий. */
@Immutable
data class FormLineUi(
    val key: String,
    /**
     * Статья позиции; пусто — позиция в статье операции. Своя статья появляется после переноса:
     * в чеке встречаются товары из другой статьи, и вся покупка не должна из-за них переезжать.
     */
    val categoryId: String = "",
    /** Подкатегория статьи операции; пусто — позиция без подкатегории. */
    val subcategoryId: String,
    val amount: String,
    /**
     * Комментарий позиции: у расхода показывается над строкой «подкатегория — сумма», у дохода —
     * только в split-правке. Название товара из чека подставляется сюда же; пусто — без комментария.
     */
    val comment: String = "",
    /** `id` существующей позиции покупки: по нему правка обновляет запись, а не создаёт новую. */
    val transactionId: String = "",
    /** Позиция подставлена из отсканированного чека: «Убрать чек» удаляет её вместе с чеком. */
    val fromReceipt: Boolean = false,
)

/**
 * Статья строки: пусто в строке — позиция наследует статью операции. После переноса строка помнит
 * свою статью, даже если статью операции потом сменят.
 */
internal fun lineCategoryId(line: FormLineUi, purchaseCategoryId: String): String =
    line.categoryId.ifBlank { purchaseCategoryId }

/**
 * Перенос строки в статью [categoryId] с подкатегорией [subcategoryId]. Перенос в статью операции
 * хранится как наследование (пусто), чтобы строка снова следовала за операцией.
 */
internal fun FormLineUi.movedTo(
    categoryId: String,
    subcategoryId: String,
    purchaseCategoryId: String,
): FormLineUi = copy(
    categoryId = categoryId.takeIf { it != purchaseCategoryId }.orEmpty(),
    subcategoryId = subcategoryId,
)

sealed interface FormUiState {
    data object Loading : FormUiState

    @Immutable
    data class Content(
        val kind: TransactionKind,
        /** Форма открыта на существующей операции: сохраняем в неё, а не создаём новую. */
        val isEditing: Boolean,
        val accounts: List<Category>,
        /** Статьи текущего вида операции: расход или доход; у перевода их нет. */
        val categories: List<Category>,
        /** Счета и цели — приёмники перевода. */
        val destinations: List<Category>,
        /** Остатки счетов в валюте счёта: справа в шторке выбора счёта. */
        val accountBalances: Map<String, Double> = emptyMap(),
        /**
         * Счёт операции: списания у расхода и перевода, зачисления у дохода.
         */
        val accountId: String,
        /** Счёт-приёмник перевода; у расхода и дохода не используется. */
        val destinationId: String,
        /** Статья операции — по умолчанию для всех строк; строка может быть перенесена в другую. */
        val categoryId: String,
        /** Сумма перевода: у перевода одна сумма и нет разбивки по статьям. */
        val amount: String,
        /** Все подкатегории: перенесённой строке нужны подкатегории её статьи. */
        val allSubcategories: List<Subcategory> = emptyList(),
        val currency: String,
        /**
         * Курс валюты операции к рублю из кэша, по которому операция будет сохранена;
         * `null` у рублёвого счёта — пересчёт в форме не показывается.
         */
        val exchangeRate: Double? = null,
        val date: String,
        val description: String,
        val lines: List<FormLineUi>,
        /** Активные метки, отсортированные по алфавиту. */
        val tags: List<Tag> = emptyList(),
        val selectedTagIds: Set<String> = emptySet(),
        val saving: Boolean,
        val error: UiText?,
        /** Считанный QR чека; `null`, пока чек не отсканирован. */
        val receipt: ReceiptQr? = null,
        /** Идёт запрос позиций по реквизитам чека. */
        val receiptLoading: Boolean = false,
        /** Позиции, полученные по чеку; `null` — проверить чек не удалось или он ещё не считан. */
        val fetchedReceipt: Receipt? = null,
        /** Причина, по которой позиции не пришли; показывается прямо в блоке чека. */
        val receiptFailure: UiText? = null,
        /** Можно ли повторить запрос: при исчерпанном лимите — нет, он не пройдёт до обновления. */
        val receiptRetryable: Boolean = true,
        /** Форма открыта на покупке: строки правятся, а сохранение обновляет все позиции сразу. */
        val splitPurchase: Boolean = false,
    ) : FormUiState {
        /** Статья строки с учётом наследования от операции. */
        fun categoryOf(line: FormLineUi): String = lineCategoryId(line, categoryId)

        /** Итог операции: сумма распознанных строк или сумма перевода. */
        val total: Double
            get() = if (hasLines) {
                lines.sumOf { parseAmountInput(it.amount) ?: 0.0 }
            } else {
                parseAmountInput(amount) ?: 0.0
            }

        /** Рублёвый эквивалент итога по курсу валютного счёта; у рублёвой операции — `null`. */
        val rubTotal: Double?
            get() = exchangeRate?.let { total * it }

        /** Итог чека: из QR, а если там его нет — из ответа провайдера. */
        val receiptTotal: Double? get() = receipt?.total ?: fetchedReceipt?.total

        val totalMismatch: Boolean
            get() = receiptTotal?.let { kotlin.math.abs(it - total) > TOTAL_MISMATCH_DELTA } ?: false

        /** Позиции получены локально (демо), а не из базы ОФД. */
        val receiptIsDemo: Boolean get() = fetchedReceipt?.demo == true

        /** У перевода нет статей: вместо строк — одно поле суммы. */
        val hasLines: Boolean get() = kind != TransactionKind.Transfer

        /**
         * Позиции показаны в форме: у расхода и других видов — всегда, у дохода — только когда
         * правится split-покупка. В этом же режиме поле «Комментарий» живёт у каждой позиции,
         * а общее поле сверху скрыто.
         */
        val showsLineItems: Boolean
            get() = hasLines && (kind != TransactionKind.Income || splitPurchase)

        /**
         * Строка, которую редактирует поле суммы в шапке формы. Пока позиция одна,
         * сумма вводится сверху; при двух и более строках шапка показывает итог,
         * а суммы правятся в самих строках.
         */
        val editableAmountLine: FormLineUi?
            get() = if (hasLines && lines.size == 1) lines.single() else null

        /** Чек — только у нового расхода: доходы и переводы по чеку не распознаются. */
        val hasReceipt: Boolean get() = kind == TransactionKind.Expense && !isEditing

        /** Строки правятся у новой операции и у покупки; у одиночной существующей — нет. */
        val canEditLines: Boolean get() = hasLines && (!isEditing || splitPurchase)
    }
}

sealed interface FormUiEvent {
    data class KindChanged(val kind: TransactionKind) : FormUiEvent
    data class AccountSelected(val id: String) : FormUiEvent
    data class DestinationSelected(val id: String) : FormUiEvent
    data class CategorySelected(val id: String) : FormUiEvent
    /** Сумма перевода: у него нет строк, одно числовое поле. */
    data class AmountChanged(val value: String) : FormUiEvent
    /**
     * Валюта суммы операции: выбирается в hero-карточке. У перевода по умолчанию — валюта
     * счёта-источника, у дохода — валюта статьи; выбор может переопределить её (решение владельца).
     */
    data class CurrencySelected(val currency: String) : FormUiEvent
    data class DateChanged(val value: String) : FormUiEvent
    /** Кнопка «Вчера / Сегодня»: сегодня ↔ вчера. */
    data object DateToggled : FormUiEvent
    data class DescriptionChanged(val value: String) : FormUiEvent
    /** Перенос строки в другую статью и/или подкатегорию. */
    data class LineMoved(val key: String, val categoryId: String, val subcategoryId: String) : FormUiEvent
    data class LineAmountChanged(val key: String, val value: String) : FormUiEvent
    data class LineCommentChanged(val key: String, val value: String) : FormUiEvent
    data object LineAdded : FormUiEvent
    data class LineRemoved(val key: String) : FormUiEvent
    data class TagToggled(val id: String) : FormUiEvent
    data class TagCreated(val name: String) : FormUiEvent
    /** Результат сканирования QR: реквизиты чека подставляются в форму. */
    data class ReceiptScanned(val raw: String) : FormUiEvent
    data object ReceiptCleared : FormUiEvent
    data object Save : FormUiEvent
    data object Delete : FormUiEvent
}

sealed interface FormUiEffect : UiEffect {
    data object Close : FormUiEffect
    data class ShowMessage(override val text: UiText) : FormUiEffect, MessageEffect
}

/**
 * Одна форма на все операции: расход, доход и перевод, а также правка существующей операции
 * и покупки, разнесённой по статьям (`splitId`): у покупки правятся все строки сразу.
 *
 * Предзаполнение [prefillAccountId]/[prefillCategoryId]/[prefillDestinationId] — из жеста
 * быстрого ввода: пара «источник → цель» уже знает вид операции и ссылки. Работает только
 * для новой операции — правка показывает значения самой операции, а не жеста.
 */
class TransactionFormViewModel(
    private val transactionId: String?,
    private val initialKind: TransactionKind?,
    private val splitId: String? = null,
    private val prefillAccountId: String? = null,
    private val prefillCategoryId: String? = null,
    private val prefillDestinationId: String? = null,
    private val loadForm: LoadTransactionFormUseCase,
    private val loadAllSubcategories: LoadAllSubcategoriesUseCase,
    private val saveCheckout: SaveCheckoutUseCase,
    private val saveSplitPurchase: SaveSplitPurchaseUseCase,
    private val saveTransaction: SaveTransactionUseCase,
    private val deleteTransaction: DeleteTransactionUseCase,
    private val deleteSplitPurchase: DeleteSplitPurchaseUseCase,
    private val createTag: CreateTagUseCase,
    private val getRates: GetRatesUseCase,
    private val fetchReceipt: FetchReceiptUseCase,
    private val buildFromReceipt: BuildCheckoutFromReceiptUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow<FormUiState>(FormUiState.Loading)
    val uiState: StateFlow<FormUiState> = _uiState.asStateFlow()

    private val _uiEffect = MutableSharedFlow<FormUiEffect>(extraBufferCapacity = EFFECT_BUFFER)
    val uiEffect: SharedFlow<FormUiEffect> = _uiEffect.asSharedFlow()

    private var rates: Map<String, Double> = mapOf(Money.BASE_CURRENCY to 1.0)
    private var existing: Transaction? = null
    private var lineCounter = 0
    /** Запрос позиций чека: отмена при «Убрать чек», чтобы поздний ответ не вернул строки. */
    private var receiptFetchJob: Job? = null

    /** Все категории из загрузки формы: смене вида операции не нужен новый запрос. */
    private var allCategories: List<Category> = emptyList()

    init {
        viewModelScope.launch { loadInitialState() }
    }

    /**
     * Проверка до закрытия сканера: неверный код показываем в самом оверлее, а форму
     * не трогаем. Разбор живёт в модели, чтобы UI не дублировал правила QR чека.
     */
    fun isReceiptQrValid(raw: String): Boolean = ReceiptQr.parse(raw) != null

    fun handleEvent(event: FormUiEvent) {
        val state = _uiState.value as? FormUiState.Content ?: return
        when (event) {
            is FormUiEvent.KindChanged -> selectKind(state, event.kind)

            is FormUiEvent.AccountSelected -> selectAccount(state, event.id)

            is FormUiEvent.DestinationSelected ->
                _uiState.value = state.copy(destinationId = event.id, error = null)

            is FormUiEvent.CategorySelected -> selectCategory(state, event.id)

            is FormUiEvent.AmountChanged -> _uiState.value = state.copy(
                amount = amountInputOf(event.value),
                error = null,
            )

            is FormUiEvent.CurrencySelected -> _uiState.value = state.copy(
                currency = event.currency,
                exchangeRate = exchangeRateOf(event.currency),
                error = null,
            )

            is FormUiEvent.DateChanged -> _uiState.value = state.copy(date = event.value, error = null)

            FormUiEvent.DateToggled -> _uiState.value = state.copy(
                date = Dates.previousOrToday(state.date),
                error = null,
            )

            is FormUiEvent.DescriptionChanged ->
                _uiState.value = state.copy(description = event.value, error = null)

            is FormUiEvent.LineMoved -> if (state.hasLines) {
                updateLine(state, event.key) { line ->
                    line.movedTo(
                        categoryId = event.categoryId,
                        subcategoryId = event.subcategoryId,
                        purchaseCategoryId = state.categoryId,
                    )
                }
            }

            is FormUiEvent.LineAmountChanged -> if (state.hasLines) {
                updateLine(state, event.key) { it.copy(amount = amountInputOf(event.value)) }
            }

            is FormUiEvent.LineCommentChanged -> if (state.showsLineItems) {
                updateLine(state, event.key) { it.copy(comment = event.value.take(DESCRIPTION_LIMIT)) }
            }

            FormUiEvent.LineAdded -> if (state.canEditLines) {
                _uiState.value = state.copy(
                    lines = state.lines + FormLineUi(nextKey(), subcategoryId = "", amount = ""),
                    error = null,
                )
            }

            is FormUiEvent.LineRemoved -> if (state.canEditLines && state.lines.size > 1) {
                _uiState.value = state.copy(
                    lines = state.lines.filterNot { it.key == event.key },
                    error = null,
                )
            }

            is FormUiEvent.TagToggled -> _uiState.value = state.copy(
                selectedTagIds = if (event.id in state.selectedTagIds) {
                    state.selectedTagIds - event.id
                } else {
                    state.selectedTagIds + event.id
                },
                error = null,
            )

            is FormUiEvent.TagCreated -> createNewTag(state, event.name)

            is FormUiEvent.ReceiptScanned -> if (state.hasReceipt) onReceiptScanned(state, event.raw)

            FormUiEvent.ReceiptCleared -> {
                receiptFetchJob?.cancel()
                receiptFetchJob = null
                val kept = state.lines.filterNot { it.fromReceipt }
                _uiState.value = state.copy(
                    receipt = null,
                    fetchedReceipt = null,
                    receiptLoading = false,
                    receiptFailure = null,
                    receiptRetryable = true,
                    error = null,
                    lines = when {
                        kept.isNotEmpty() -> kept
                        state.kind == TransactionKind.Transfer -> emptyList()
                        else -> listOf(FormLineUi(nextKey(), subcategoryId = "", amount = ""))
                    },
                )
            }

            FormUiEvent.Save -> save(state)

            FormUiEvent.Delete -> if (state.isEditing) delete()
        }
    }

    private fun onReceiptScanned(state: FormUiState.Content, raw: String) {
        if (state.receiptLoading) return
        val qr = ReceiptQr.parse(raw)
        if (qr == null) {
            _uiState.value = state.copy(error = UiText.Res(R.string.checkout_qr_invalid))
            return
        }
        _uiState.value = state.copy(
            date = qr.date,
            receipt = qr,
            fetchedReceipt = null,
            receiptLoading = true,
            receiptFailure = null,
            receiptRetryable = true,
            error = null,
        )
        receiptFetchJob = viewModelScope.launch {
            val result = fetchReceipt(qr)
            // Пока шёл запрос, пользователь мог править форму — применяем к текущему состоянию.
            val current = _uiState.value as? FormUiState.Content ?: return@launch
            when (result) {
                is ApiResult.Ok -> applyReceipt(current, result.value)
                is ApiResult.Failure -> {
                    _uiState.value = current.copy(
                        receiptLoading = false,
                        receiptFailure = result.error.toUiText(),
                        receiptRetryable = result.error !is AppError.ReceiptQuotaExceeded,
                    )
                    _uiEffect.emit(FormUiEffect.ShowMessage(result.error.toUiText()))
                }
            }
        }
    }

    /**
     * Позиции чека становятся строками формы. Если позиций нет, строки не трогаем: дата и итог
     * из QR уже подставлены, остальное пользователь вводит вручную.
     */
    private fun applyReceipt(state: FormUiState.Content, receipt: Receipt) {
        val entries = buildFromReceipt(receipt, state.categoryId)
        _uiState.value = state.copy(
            receiptLoading = false,
            fetchedReceipt = receipt,
            receiptFailure = null,
            receiptRetryable = true,
            lines = entries.map { entry ->
                // Свежие строки чека идут в статью операции: прежние переносы относились к старым.
                FormLineUi(
                    key = nextKey(),
                    subcategoryId = "",
                    amount = formatAmountInput(entry.amount),
                    comment = entry.title,
                    fromReceipt = true,
                )
            }.ifEmpty { state.lines },
            error = null,
        )
    }

    private suspend fun loadInitialState() {
        try {
            // Форма, курсы и подкатегории независимы: ждём их параллельно, чтобы форма появилась
            // на кадр раньше и не досоставлялась уже во время анимации перехода.
            val loaded = coroutineScope {
                val formAsync = async { loadForm(transactionId, splitId) }
                val ratesAsync = async { getRates() }
                val subcategoriesAsync = async { loadAllSubcategories() }
                Triple(formAsync.await(), ratesAsync.await(), subcategoriesAsync.await())
            }
            rates = loaded.second
            val form = loaded.first
            val allSubcategories = loaded.third

            // Операцию удалили, пока экран был в фоне: создавать вместо неё новую нельзя.
            if ((transactionId != null || splitId != null) && form.transaction == null) {
                _uiEffect.emit(FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)))
                _uiEffect.emit(FormUiEffect.Close)
                return
            }

            // Тип операции: явно выбранный при открытии важнее типа существующей операции.
            val kind = initialKind ?: form.kind
            val categories = if (kind == form.kind) form.categories else categoriesFor(kind, form.allCategories)
            if (kind != TransactionKind.Transfer && categories.isEmpty()) {
                _uiEffect.emit(FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)))
                _uiEffect.emit(FormUiEffect.Close)
                return
            }
            if (form.accounts.isEmpty()) {
                _uiEffect.emit(FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)))
                _uiEffect.emit(FormUiEffect.Close)
                return
            }

            existing = form.transaction
            allCategories = form.allCategories
            // Предзаполнение в тех же слотах, что и восстановление: форма валидирует ссылки
            // против справочников сама, незнакомый id тихо падает в первый элемент списка.
            val prefillActive = transactionId == null && splitId == null
            val selection = resolveFormSelection(
                kind = kind,
                originalKind = form.kind,
                transaction = form.transaction,
                accounts = form.accounts,
                categories = categories,
                destinations = form.destinations,
                restoredCategory = prefillCategoryId?.takeIf { prefillActive && it.isNotBlank() },
                restoredAccount = prefillAccountId?.takeIf { prefillActive && it.isNotBlank() },
                restoredDestination = prefillDestinationId?.takeIf { prefillActive && it.isNotBlank() },
                defaultAccountId = form.defaultAccountId,
            )
            // У дохода поле счёта — это приёмник: `resolveFormSelection` держит его в destinationId.
            val accountId = when (kind) {
                TransactionKind.Income -> selection.destinationId.ifBlank {
                    form.accounts.firstOrNull()?.id.orEmpty()
                }

                else -> selection.accountId
            }
            val transaction = form.transaction?.takeIf { kind == form.kind }
            // Покупку правим строками: каждая позиция помнит свой `id`, иначе правка создала бы дубли.
            val lines = if (splitId != null && form.parts.isNotEmpty()) {
                form.parts.map { part ->
                    FormLineUi(
                        key = nextKey(),
                        transactionId = part.id,
                        categoryId = when (kind) {
                            TransactionKind.Income -> part.accountId
                            else -> part.categoryId
                        },
                        subcategoryId = part.subcategoryId,
                        amount = formatAmountInput(part.amount),
                        comment = part.description,
                    )
                }
            } else {
                val line = transaction
                    ?.takeIf { kind != TransactionKind.Transfer }
                    ?.let {
                        FormLineUi(
                            key = nextKey(),
                            subcategoryId = it.subcategoryId,
                            amount = formatAmountInput(it.amount),
                            comment = it.description.takeIf {
                                kind != TransactionKind.Income && kind != TransactionKind.Transfer
                            }.orEmpty(),
                        )
                    }
                listOf(line ?: FormLineUi(nextKey(), subcategoryId = "", amount = ""))
            }

            val currency = defaultCurrency(kind, accountId, selection.categoryId, form.accounts, categories)
            _uiState.value = FormUiState.Content(
                kind = kind,
                isEditing = transactionId != null || splitId != null,
                accounts = form.accounts,
                categories = categories,
                destinations = form.destinations,
                accountBalances = form.accountBalances,
                accountId = accountId,
                destinationId = if (kind == TransactionKind.Transfer) selection.destinationId else "",
                categoryId = selection.categoryId,
                amount = transaction
                    ?.takeIf { kind == TransactionKind.Transfer }
                    ?.let { formatAmountInput(it.amount) }
                    .orEmpty(),
                allSubcategories = allSubcategories,
                currency = currency,
                exchangeRate = exchangeRateOf(currency),
                date = transaction?.date ?: form.today,
                description = transaction?.description.orEmpty(),
                lines = lines,
                tags = form.tags,
                selectedTagIds = form.selectedTagIds,
                saving = false,
                error = null,
                splitPurchase = splitId != null,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiEffect.emit(FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)))
            _uiEffect.emit(FormUiEffect.Close)
        }
    }

    /**
     * Смена вида операции. Полный список категорий уже загружен, поэтому статьи нового вида
     * фильтруются локально — без запроса к базе переключатель отвечает в том же кадре.
     * Подкатегории прежних статей к новым не относятся и у строк сбрасываются, суммы остаются.
     */
    private fun selectKind(state: FormUiState.Content, kind: TransactionKind) {
        if (state.kind == kind) return
        val categories = if (kind == TransactionKind.Transfer) {
            emptyList()
        } else {
            categoriesFor(kind, allCategories)
        }
        val accountId = state.accountId
            .takeIf { id -> state.accounts.any { it.id == id } }
            ?: state.accounts.firstOrNull()?.id.orEmpty()
        val categoryId = state.categoryId
            .takeIf { id -> categories.any { it.id == id } }
            ?: categories.firstOrNull()?.id.orEmpty()
        val currency = defaultCurrency(kind, accountId, categoryId, state.accounts, categories)
        // Сумма перевода живёт отдельным полем, а у расхода и дохода — в единственной строке:
        // при смене вида переносим её, чтобы введённое значение не потерялось.
        val previousTotal = state.total
        val clearedLines = state.lines.map { it.copy(categoryId = "", subcategoryId = "") }
        val lines = if (kind == TransactionKind.Transfer) {
            clearedLines
        } else {
            val base = clearedLines.ifEmpty {
                listOf(FormLineUi(nextKey(), subcategoryId = "", amount = ""))
            }
            val seedFromTransfer = state.kind == TransactionKind.Transfer &&
                base.none { parseAmountInput(it.amount) != null }
            if (seedFromTransfer && previousTotal > 0.0) {
                base.mapIndexed { index, line ->
                    if (index == 0) line.copy(amount = formatAmountInput(previousTotal)) else line
                }
            } else {
                base
            }
        }
        val amount = if (kind == TransactionKind.Transfer) {
            previousTotal.takeIf { it > 0.0 }?.let { formatAmountInput(it) }.orEmpty()
        } else {
            ""
        }
        // Комментарий живёт то сверху (доход/перевод), то у каждой позиции (расход и split-правка).
        // При смене вида переносим его, чтобы введённый текст не пропал вместе со скрытым полем.
        val newShowsComments = kind != TransactionKind.Transfer &&
            (kind != TransactionKind.Income || state.splitPurchase)
        val (commentLines, description) = when {
            state.showsLineItems && !newShowsComments ->
                lines to (lines.firstOrNull { it.comment.isNotBlank() }?.comment ?: state.description)
            !state.showsLineItems && newShowsComments ->
                lines.mapIndexed { index, line ->
                    if (index == 0) line.copy(comment = state.description) else line
                } to ""
            else -> lines to state.description
        }
        _uiState.value = state.copy(
            kind = kind,
            categories = categories,
            accountId = accountId,
            destinationId = if (kind == TransactionKind.Transfer) {
                defaultDestination(kind, state.destinations, accountId)
            } else {
                ""
            },
            categoryId = categoryId,
            amount = amount,
            currency = currency,
            exchangeRate = exchangeRateOf(currency),
            description = description,
            lines = commentLines,
            error = null,
        )
    }

    private fun selectAccount(state: FormUiState.Content, id: String) {
        val account = state.accounts.firstOrNull { it.id == id } ?: return
        // У дохода счёт — приёмник, поэтому валюта операции от него не зависит: она из статьи.
        val currency = if (state.kind == TransactionKind.Income) state.currency else account.currency
        val exchangeRate = if (state.kind == TransactionKind.Income) {
            state.exchangeRate
        } else {
            exchangeRateOf(account.currency)
        }
        _uiState.value = state.copy(
            accountId = account.id,
            // Приёмник перевода не может совпадать с его источником.
            destinationId = if (state.kind == TransactionKind.Transfer && state.destinationId == account.id) {
                defaultDestination(state.kind, state.destinations, account.id)
            } else {
                state.destinationId
            },
            currency = currency,
            exchangeRate = exchangeRate,
            error = null,
        )
    }

    /**
     * Смена статьи операции. Подкатегории прежней статьи к новой не относятся, поэтому у строк без
     * своей статьи они сбрасываются; перенесённые строки остаются в своих статьях.
     */
    private fun selectCategory(state: FormUiState.Content, id: String) {
        if (state.categoryId == id) return
        val category = state.categories.firstOrNull { it.id == id } ?: return
        // У дохода статья — источник валюты: при смене статьи валюта по умолчанию меняется.
        val currency = if (state.kind == TransactionKind.Income) {
            category.currency.takeIf { it.isNotBlank() } ?: Money.BASE_CURRENCY
        } else {
            state.currency
        }
        _uiState.value = state.copy(
            categoryId = category.id,
            lines = state.lines.map { line ->
                when {
                    // Строка наследовала статью операции — подкатегории прежней статьи не подходят.
                    line.categoryId.isBlank() -> line.copy(subcategoryId = "")
                    // Перенос совпал с новой статьёй операции — снова наследуем.
                    line.categoryId == category.id -> line.copy(categoryId = "")
                    else -> line
                }
            },
            currency = currency,
            exchangeRate = if (state.kind == TransactionKind.Income) {
                exchangeRateOf(currency)
            } else {
                state.exchangeRate
            },
            error = null,
        )
    }

    /**
     * Метка, введённая в поиске списка: создаётся локально и сразу ставится на операцию.
     * Существующая метка (без учёта регистра) переиспользуется — дублей не появляется.
     */
    private fun createNewTag(state: FormUiState.Content, name: String) {
        viewModelScope.launch {
            val tag = try {
                createTag(name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiEffect.emit(FormUiEffect.ShowMessage(UiText.Res(R.string.error_unexpected)))
                return@launch
            } ?: return@launch
            val current = _uiState.value as? FormUiState.Content ?: return@launch
            val tags = (current.tags.filterNot { it.id == tag.id } + tag)
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            _uiState.value = current.copy(tags = tags, selectedTagIds = current.selectedTagIds + tag.id)
        }
    }

    private fun save(state: FormUiState.Content) {
        if (state.saving) return
        // Длинный комментарий не обрезаем молча: показываем ошибку, чтобы текст не пропал.
        val commentTooLong = if (state.showsLineItems) {
            state.lines.any { it.comment.trim().length > DESCRIPTION_LIMIT }
        } else {
            state.description.trim().length > DESCRIPTION_LIMIT
        }
        if (commentTooLong) {
            fail(TransactionValidation.DescriptionTooLong.toUiText())
            return
        }
        when {
            // Покупка сохраняется строками: обновление, создание и удаление позиций — один заход.
            state.splitPurchase -> saveSplit(state)
            // Перевод — всегда одна операция: разбивка по статьям к нему не относится.
            state.kind == TransactionKind.Transfer -> saveTransfer(state)
            state.isEditing -> saveExisting(state)
            else -> saveNew(state)
        }
    }

    /** Сохранение правки покупки: каждая строка несёт `id` своей позиции (или пусто — новая). */
    private fun saveSplit(state: FormUiState.Content) {
        val group = splitId ?: return
        val entries = state.lines.map { line ->
            CheckoutEntry(
                categoryId = state.categoryOf(line),
                subcategoryId = line.subcategoryId,
                amount = parseAmountInput(line.amount) ?: INVALID_AMOUNT,
                id = line.transactionId,
                comment = line.comment.trim(),
            )
        }
        if (entries.any { it.amount <= 0.0 }) {
            fail(TransactionValidation.AmountInvalid.toUiText())
            return
        }
        _uiState.value = state.copy(saving = true, error = null)
        viewModelScope.launch {
            val result = saveSplitPurchase(
                groupId = group,
                accountId = state.accountId,
                date = state.date,
                description = "",
                currency = state.currency,
                entries = entries,
                rates = rates,
                kind = state.kind,
                tagIds = state.selectedTagIds,
            )
            handleCheckoutResult(result)
        }
    }

    /** Новая операция: расход или доход, разнесённый по статьям (одна позиция — одна операция). */
    private fun saveNew(state: FormUiState.Content) {
        // Комментарий per-position есть у расхода (и других видов с позициями); у дохода без
        // split-правки сверху остаётся общее поле — его и сохраняем описанием операции.
        val perPositionComments = state.showsLineItems
        val entries = state.lines.map { line ->
            CheckoutEntry(
                // Строка, перенесённая в другую статью, сохраняется в ней, а не в статье операции.
                categoryId = state.categoryOf(line),
                subcategoryId = line.subcategoryId,
                amount = parseAmountInput(line.amount) ?: INVALID_AMOUNT,
                comment = if (perPositionComments) line.comment.trim() else null,
            )
        }
        if (entries.any { it.amount <= 0.0 }) {
            fail(TransactionValidation.AmountInvalid.toUiText())
            return
        }
        _uiState.value = state.copy(saving = true, error = null)
        viewModelScope.launch {
            val result = saveCheckout(
                accountId = state.accountId,
                date = state.date,
                description = if (perPositionComments) "" else state.description.trim(),
                currency = state.currency,
                entries = entries,
                rates = rates,
                kind = state.kind,
                tagIds = state.selectedTagIds,
            )
            handleCheckoutResult(result)
        }
    }

    /** Правка существующей операции расхода или дохода: статья и сумма у неё одни. */
    private fun saveExisting(state: FormUiState.Content) {
        val line = state.lines.firstOrNull()
        val amount = line?.let { parseAmountInput(it.amount) }
        if (line == null || amount == null || amount <= 0.0) {
            fail(TransactionValidation.AmountInvalid.toUiText())
            return
        }
        saveDraft(
            state = state,
            draft = draftOf(
                state = state,
                amount = amount,
                categoryId = state.categoryOf(line),
                subcategoryId = line.subcategoryId,
                description = if (state.showsLineItems) {
                    line.comment.trim()
                } else {
                    state.description.trim()
                },
            ),
        )
    }

    private fun saveTransfer(state: FormUiState.Content) {
        val amount = parseAmountInput(state.amount)
        if (amount == null || amount <= 0.0) {
            fail(TransactionValidation.AmountInvalid.toUiText())
            return
        }
        saveDraft(
            state = state,
            draft = draftOf(
                state = state,
                amount = amount,
                categoryId = "",
                subcategoryId = "",
                description = state.description.trim(),
            ),
        )
    }

    /** Отправка черновика одиночной операции: правка существующей или перевод. */
    private fun saveDraft(state: FormUiState.Content, draft: NewTransaction) {
        _uiState.value = state.copy(saving = true, error = null)
        viewModelScope.launch {
            when (val result = saveTransaction(existing = existing, draft = draft, rates = rates)) {
                is SaveTransactionResult.Saved -> _uiEffect.emit(FormUiEffect.Close)
                is SaveTransactionResult.Invalid -> fail(result.reason.toUiText())
                is SaveTransactionResult.Failed -> fail(result.error.toUiText())
            }
        }
    }

    /**
     * Серверная запись из состояния формы. У дохода счёт операции живёт в `destinationId`,
     * а статья — в `categoryId`: так их раскладывает `TransactionFactory`.
     */
    private fun draftOf(
        state: FormUiState.Content,
        amount: Double,
        categoryId: String,
        subcategoryId: String,
        description: String,
    ): NewTransaction = NewTransaction(
        kind = state.kind,
        amount = amount,
        currency = state.currency,
        categoryId = categoryId,
        accountId = if (state.kind == TransactionKind.Income) "" else state.accountId,
        destinationId = when (state.kind) {
            TransactionKind.Income -> state.accountId
            TransactionKind.Transfer -> state.destinationId
            else -> ""
        },
        subcategoryId = subcategoryId,
        description = description,
        date = state.date,
        time = "",
        tagIds = state.selectedTagIds,
    )

    private fun delete() {
        splitId?.let { group ->
            viewModelScope.launch {
                when (val result = deleteSplitPurchase(group)) {
                    is ApiResult.Ok -> _uiEffect.emit(FormUiEffect.Close)
                    is ApiResult.Failure -> _uiEffect.emit(
                        FormUiEffect.ShowMessage(result.error.toUiText())
                    )
                }
            }
            return
        }
        val id = transactionId ?: return
        viewModelScope.launch {
            when (val result = deleteTransaction(id)) {
                is ApiResult.Ok -> _uiEffect.emit(FormUiEffect.Close)
                is ApiResult.Failure -> _uiEffect.emit(
                    FormUiEffect.ShowMessage(result.error.toUiText())
                )
            }
        }
    }

    private fun updateLine(
        state: FormUiState.Content,
        key: String,
        transform: (FormLineUi) -> FormLineUi,
    ) {
        _uiState.value = state.copy(
            lines = state.lines.map { if (it.key == key) transform(it) else it },
            error = null,
        )
    }

    /** Исход сохранения покупки: закрыть форму или показать причину отказа. */
    private suspend fun handleCheckoutResult(result: CheckoutSaveResult) {
        when (result) {
            is CheckoutSaveResult.Saved -> _uiEffect.emit(FormUiEffect.Close)
            is CheckoutSaveResult.Invalid -> fail(result.reason.toUiText())
            is CheckoutSaveResult.Failed -> fail(result.error.toUiText())
        }
    }

    private fun fail(error: UiText) {
        val current = _uiState.value as? FormUiState.Content ?: return
        _uiState.value = current.copy(saving = false, error = error)
    }

    private fun nextKey(): String = "line-${++lineCounter}"

    /** Поле суммы: только цифры и десятичный разделитель; выражений и знаков больше нет. */
    private fun amountInputOf(raw: String): String = sanitizeAmountInput(raw)

    /**
     * Валюта операции по умолчанию: у дохода — валюта статьи (источника), у расхода и перевода —
     * валюта счёта-источника. Выбор в hero-карточке может переопределить её событием
     * [FormUiEvent.CurrencySelected].
     */
    private fun defaultCurrency(
        kind: TransactionKind,
        accountId: String,
        categoryId: String,
        accounts: List<Category>,
        categories: List<Category>,
    ): String = when (kind) {
        TransactionKind.Income -> categories.firstOrNull { it.id == categoryId }?.currency
        else -> accounts.firstOrNull { it.id == accountId }?.currency
    }?.takeIf { it.isNotBlank() } ?: Money.BASE_CURRENCY

    /** Курс валюты операции к рублю; для рублёвого счёта пересчёт не показывается. */
    private fun exchangeRateOf(currency: String): Double? =
        currency.takeIf { !it.equals(Money.BASE_CURRENCY, ignoreCase = true) }
            ?.let { Money.rate(it, rates) }

    private companion object {
        const val INVALID_AMOUNT = -1.0
        const val EFFECT_BUFFER = 2
    }
}
