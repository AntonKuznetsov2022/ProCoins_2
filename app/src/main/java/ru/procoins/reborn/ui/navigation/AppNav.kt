package ru.procoins.reborn.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import ru.procoins.reborn.R
import ru.procoins.reborn.domain.model.AppLockSettings
import ru.procoins.reborn.domain.model.CategoryKind
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.TransactionKind
import ru.procoins.reborn.ui.LocalContainer
import ru.procoins.reborn.ui.components.AppFab
import ru.procoins.reborn.ui.components.LoadingState
import ru.procoins.reborn.ui.components.LocalSnackbarBottomPadding
import ru.procoins.reborn.ui.components.LocalTabChrome
import ru.procoins.reborn.ui.components.TabChrome
import ru.procoins.reborn.ui.model.QuickAddAddKind
import ru.procoins.reborn.ui.screens.accounts.AccountCreateScreen
import ru.procoins.reborn.ui.screens.accounts.AccountEditScreen
import ru.procoins.reborn.ui.screens.accounts.AccountsScreen
import ru.procoins.reborn.ui.screens.analytics.AnalyticsScreen
import ru.procoins.reborn.ui.screens.budget.BudgetScreen
import ru.procoins.reborn.ui.screens.form.TransactionFormScreen
import ru.procoins.reborn.ui.screens.investments.InvestmentsScreen
import ru.procoins.reborn.ui.screens.lock.AppLockScreen
import ru.procoins.reborn.ui.screens.login.LoginScreen
import ru.procoins.reborn.ui.screens.register.RegisterScreen
import ru.procoins.reborn.ui.screens.lock.PinSetupScreen
import ru.procoins.reborn.ui.screens.notifications.NotificationsScreen
import ru.procoins.reborn.ui.screens.planning.PlanningScreen
import ru.procoins.reborn.ui.screens.quickadd.ACCOUNT_SAVED_KEY
import ru.procoins.reborn.ui.screens.quickadd.CategoryCreateScreen
import ru.procoins.reborn.ui.screens.quickadd.QuickAddScreen
import ru.procoins.reborn.ui.screens.settings.SettingsScreen
import ru.procoins.reborn.ui.screens.transactions.TRANSACTIONS_ACCOUNT_FILTER
import ru.procoins.reborn.ui.screens.transactions.TransactionsScreen
import ru.procoins.reborn.ui.screens.transactions.resetTransactionsTabToDefaults
import java.net.URLEncoder

object AppRoutes {
    /** Первая вкладка — бюджет месяца; стартовой остаётся доска быстрого ввода. */
    const val BUDGET = "budget"

    /** Главная вкладка — доска быстрого ввода (механика CoinKeeper) вместо Обзора. */
    const val QUICKADD = "quickadd"
    const val TRANSACTIONS = "transactions"

    /** Вкладка «Счета»: пока экран-заглушка, содержимое — отдельной задачей. */
    const val ACCOUNTS = "accounts"
    const val ANALYTICS = "analytics"
    const val PLANNING = "planning"
    const val SETTINGS = "settings"
    const val INVESTMENTS = "investments"
    const val NOTIFICATIONS = "notifications"
    const val PIN_SETUP = "pin_setup"

    /** Экран входа и регистрации до появления сессии. */
    const val LOGIN = "login"
    const val REGISTER = "register"

    /** Единственная форма операции: расход, доход, перевод и правка существующей записи. */
    const val FORM = "form"

    internal const val ARG_TRANSACTION_ID = "transactionId"
    internal const val ARG_KIND = "kind"
    internal const val ARG_SCAN = "scan"
    internal const val ARG_SPLIT = "split"

    /** Предзаполнение из быстрого ввода: счёт, статья и приёмник в слотах формы. */
    internal const val ARG_ACCOUNT = "account"
    internal const val ARG_CATEGORY = "category"
    internal const val ARG_DESTINATION = "destination"
    private const val NEW_TRANSACTION = "new"

    const val FORM_PATTERN =
        "$FORM/{$ARG_TRANSACTION_ID}?$ARG_KIND={$ARG_KIND}&$ARG_SCAN={$ARG_SCAN}" +
            "&$ARG_SPLIT={$ARG_SPLIT}&$ARG_ACCOUNT={$ARG_ACCOUNT}&$ARG_CATEGORY={$ARG_CATEGORY}" +
            "&$ARG_DESTINATION={$ARG_DESTINATION}"

    /**
     * Маршрут формы. [account]/[category]/[destination] — предзаполнение из жеста быстрого
     * ввода в слотах `resolveFormSelection`: у расхода счёт и статья, у перевода счёт и
     * приёмник, у поступления статья-источник дохода и счёт зачисления. Пустые строки —
     * «не предзаполнять»: форма работает как открытие через «+».
     */
    fun form(
        transactionId: String? = null,
        kind: TransactionKind? = null,
        scan: Boolean = false,
        splitId: String? = null,
        account: String = "",
        category: String = "",
        destination: String = "",
    ): String {
        val id = encodeQueryValue(transactionId ?: NEW_TRANSACTION)
        return buildString {
            append("$FORM/$id?$ARG_KIND=${encodeQueryValue(kind?.name.orEmpty())}")
            if (scan) append("&$ARG_SCAN=true")
            if (splitId != null) append("&$ARG_SPLIT=${encodeQueryValue(splitId)}")
            if (account.isNotBlank()) append("&$ARG_ACCOUNT=${encodeQueryValue(account)}")
            if (category.isNotBlank()) append("&$ARG_CATEGORY=${encodeQueryValue(category)}")
            if (destination.isNotBlank()) append("&$ARG_DESTINATION=${encodeQueryValue(destination)}")
        }
    }

    /** Значение сегмента или query-параметра: `?`, `&`, `#` и пробел не ломают маршрут. */
    private fun encodeQueryValue(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    fun transactionIdOf(raw: String?): String? = raw?.takeIf { it != NEW_TRANSACTION }

    /** `ID_SPLIT` покупки: форма открывается на всех её позициях сразу. */
    fun splitIdOf(raw: String?): String? = raw?.takeIf { it.isNotBlank() }

    /** Тип новой операции из FAB-меню; пустая строка — тип формы по умолчанию. */
    fun kindOf(raw: String?): TransactionKind? = raw?.let { value ->
        TransactionKind.entries.firstOrNull { it.name == value }
    }

    /** Отдельный экран правки счёта: открывается карандашом из шторки счёта. */
    const val ACCOUNT_EDIT = "account_edit"
    internal const val ARG_ACCOUNT_ID = "accountId"
    const val ACCOUNT_EDIT_PATTERN = "$ACCOUNT_EDIT/{$ARG_ACCOUNT_ID}"

    fun accountEdit(accountId: String): String = "$ACCOUNT_EDIT/${encodeQueryValue(accountId)}"

    fun accountIdOf(raw: String?): String? = raw?.takeIf { it.isNotBlank() }

    /** Экраны добавления с доски быстрого ввода: статья расхода, статья дохода, счёт. */
    const val NEW_EXPENSE = "new_expense"
    const val NEW_INCOME = "new_income"
    const val NEW_ACCOUNT = "new_account"

    val accountEditArguments = listOf(
        navArgument(ARG_ACCOUNT_ID) { type = NavType.StringType },
    )

    val formArguments = listOf(
        navArgument(ARG_TRANSACTION_ID) {
            type = NavType.StringType
            defaultValue = NEW_TRANSACTION
        },
        navArgument(ARG_KIND) {
            type = NavType.StringType
            defaultValue = ""
        },
        navArgument(ARG_SCAN) {
            type = NavType.BoolType
            defaultValue = false
        },
        navArgument(ARG_SPLIT) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        },
        navArgument(ARG_ACCOUNT) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        },
        navArgument(ARG_CATEGORY) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        },
        navArgument(ARG_DESTINATION) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        },
    )
}

private data class Tab(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
)

/** Шесть вкладок дока; иконки — Material Symbols Outlined (векторные drawable). */
private val TABS = listOf(
    Tab(AppRoutes.BUDGET, R.string.nav_budget, R.drawable.ic_nav_budget),
    Tab(AppRoutes.QUICKADD, R.string.quickadd_title, R.drawable.ic_nav_quickadd),
    Tab(AppRoutes.TRANSACTIONS, R.string.nav_transactions, R.drawable.ic_nav_transactions),
    Tab(AppRoutes.ACCOUNTS, R.string.nav_accounts, R.drawable.ic_nav_accounts),
    Tab(AppRoutes.ANALYTICS, R.string.nav_analytics, R.drawable.ic_nav_analytics),
    Tab(AppRoutes.PLANNING, R.string.nav_planning, R.drawable.ic_nav_planning),
)

/**
 * Пункт плавающего тулбара: у выбранной вкладки круглый индикатор, подпись — в
 * `contentDescription`. Нажатие красится в `secondaryContainer` — тот же цвет, что у активного
 * индикатора, поэтому нажатие на любую вкладку даёт такую же подсветку, как у выбранной.
 */
@Composable
private fun RowScope.AppToolbarTab(tab: Tab, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    // Нажатие красится ровно в цвет активного индикатора, а не полупрозрачным ripple:
    // так палец видит ту же подсветку, что получит вкладка после отпускания.
    val pressed by interaction.collectIsPressedAsState()
    val highlighted = selected || pressed
    Box(
        modifier = Modifier
            .width(dimensionResource(R.dimen.touch_target))
            .height(dimensionResource(R.dimen.touch_target))
            .clip(CircleShape)
            .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dimensionResource(R.dimen.floating_toolbar_indicator_size))
                .background(
                    color = if (highlighted) colors.secondaryContainer else Color.Transparent,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(tab.iconRes),
                contentDescription = stringResource(tab.labelRes),
                tint = if (highlighted) colors.onSecondaryContainer else colors.onSurfaceVariant,
                modifier = Modifier.size(dimensionResource(R.dimen.floating_toolbar_icon_size)),
            )
        }
    }
}

private sealed interface SessionGate {
    data object Loading : SessionGate
    data class Ready(val session: Session?) : SessionGate
}

/** Замок приложения: настройки читаются один раз при старте и обновляются из DataStore. */
private sealed interface LockGate {
    data object Loading : LockGate
    data class Ready(
        val settings: AppLockSettings,
        val unlocked: Boolean,
        val setupRequested: Boolean,
    ) : LockGate {
        val locked: Boolean get() = settings.hasPin && !unlocked
    }
}

@Composable
fun AppRoot(modifier: Modifier = Modifier) {
    val container = LocalContainer.current
    val gate by produceState<SessionGate>(initialValue = SessionGate.Loading) {
        container.sessionRepository.session.collect { value = SessionGate.Ready(it) }
    }
    val lock by produceState<LockGate>(initialValue = LockGate.Loading) {
        combine(
            container.appLockRepository.settings,
            container.appLockSession.unlocked,
            container.appLockSession.setupRequested,
        ) { settings, unlocked, setupRequested ->
            LockGate.Ready(settings, unlocked, setupRequested)
        }.collect { value = it }
    }

    when {
        gate is SessionGate.Loading || lock is LockGate.Loading ->
            LoadingState(modifier)

        (gate as SessionGate.Ready).session == null ->
            AuthNavHost(modifier = modifier)

        (lock as LockGate.Ready).locked && !(lock as LockGate.Ready).setupRequested ->
            AppLockScreen(modifier = modifier)

        else -> {
            val session = (gate as SessionGate.Ready).session
            MainScaffold(
                avatarInitial = avatarInitial(session?.email.orEmpty()),
                lockSetupRequested = (lock as LockGate.Ready).setupRequested,
                modifier = modifier,
            )
        }
    }
}

/** Гость: вход и регистрация — отдельный NavHost, пока сессии нет. */
@Composable
private fun AuthNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = AppRoutes.LOGIN,
        modifier = modifier,
        enterTransition = detailEnterTransition,
        exitTransition = noExitTransition,
        popEnterTransition = noEnterTransition,
        popExitTransition = detailExitTransition,
        predictivePopEnterTransition = noPredictivePopEnterTransition,
        predictivePopExitTransition = detailPredictivePopExitTransition,
    ) {
        composable(AppRoutes.LOGIN) {
            LoginScreen(
                onLoggedIn = {},
                onRegister = { navController.navigate(AppRoutes.REGISTER) },
            )
        }
        composable(AppRoutes.REGISTER) {
            RegisterScreen(
                onBack = { navController.popBackStack() },
                onRegistered = {},
            )
        }
    }
}

/** Буква аватара из email: до @, первая буква в верхнем регистре; пустой email — пустая строка. */
private fun avatarInitial(email: String): String =
    email.trim().substringBefore('@').firstOrNull()?.uppercaseChar()?.toString().orEmpty()

@Composable
private fun MainScaffold(
    avatarInitial: String,
    lockSetupRequested: Boolean,
    modifier: Modifier = Modifier,
) {
    val container = LocalContainer.current
    LaunchedEffect(container) {
        try {
            container.warmMarketData()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Публичный кэш прогревается в фоне: ошибка не должна ронять каркас.
        }
    }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    // После входа по email и паролю показываем создание кода поверх основного каркаса.
    LaunchedEffect(lockSetupRequested, route) {
        if (lockSetupRequested && route != null && route != AppRoutes.PIN_SETUP) {
            navController.navigate(AppRoutes.PIN_SETUP)
        }
    }
    val tabChrome = remember(navController, avatarInitial) {
        TabChrome(
            avatarInitial = avatarInitial,
            onNotifications = { navController.navigate(AppRoutes.NOTIFICATIONS) },
            onSettings = { navController.navigate(AppRoutes.SETTINGS) },
        )
    }

    // Панель — часть каркаса, а не каждого экрана. Раньше `TabScaffold` пересоздавал
    // `Scaffold` + `NavigationBar` внутри кросс-фейда на каждый переход, и вместе с ними
    // пересобирались все элементы панели. Теперь при переключении вкладок меняется
    // только содержимое `NavHost`.
    val showBar = route == null || route in TAB_ROUTES
    // Снекбар экрана должен висеть над плавающим тулбаром: на вкладках добавляем его высоту
    // с запасом, на дочерних экранах тулбара нет — запас нулевой.
    val snackbarBottomPadding = if (showBar) {
        dimensionResource(R.dimen.screen_padding_bottom_fab)
    } else {
        0.dp
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .consumeWindowInsets(inner),
        ) {
            CompositionLocalProvider(
                LocalSnackbarBottomPadding provides snackbarBottomPadding,
                LocalTabChrome provides tabChrome,
            ) {
                NavHost(
                navController = navController,
                startDestination = AppRoutes.QUICKADD,
                modifier = Modifier.fillMaxSize(),
                // Переключение вкладок — без анимации: экран подменяется сразу, панель остаётся
                // на месте. Кросс-фейд удваивал стоимость кадра (два экрана в композиции).
                //
                // Форма открывается «поверх» вкладки: въезжает справа, а вкладка под ней стоит
                // на месте. Раньше обе половины ехали одновременно — кадр transition'а считал
                // и уходящий список операций, и собирающуюся форму.
                enterTransition = detailEnterTransition,
                exitTransition = noExitTransition,
                popEnterTransition = noEnterTransition,
                popExitTransition = detailExitTransition,
                predictivePopEnterTransition = noPredictivePopEnterTransition,
                predictivePopExitTransition = detailPredictivePopExitTransition,
            ) {
                composable(AppRoutes.BUDGET) {
                    BudgetScreen()
                }
                composable(AppRoutes.QUICKADD) { entry ->
                    QuickAddScreen(
                        // Жест быстрого ввода открывает существующую форму: вид, счёт и статья
                        // уже выбраны парой «источник → цель», пользователь вводит сумму.
                        onOpenForm = { prefill ->
                            navController.navigate(
                                AppRoutes.form(
                                    kind = prefill.kind,
                                    account = prefill.accountId,
                                    category = prefill.categoryId,
                                    destination = prefill.destinationId,
                                )
                            )
                        },
                        // Фильтр передаётся через `SavedStateHandle` вкладки: маршрут вкладки
                        // не получает аргументов и остаётся стабильным для `restoreState`.
                        onShowAccountOperations = { accountId ->
                            navController.navigateToTab(AppRoutes.TRANSACTIONS)
                            // После навигации текущая запись — уже «Операции»: её состояние
                            // переживает поворот и смерть процесса вместе с фильтром.
                            navController.currentBackStackEntry?.let { entry ->
                                entry.savedStateHandle[TRANSACTIONS_ACCOUNT_FILTER] = accountId
                            }
                        },
                        onEditAccount = { accountId ->
                            navController.navigate(AppRoutes.accountEdit(accountId))
                        },
                        onAdd = { kind ->
                            navController.navigate(
                                when (kind) {
                                    QuickAddAddKind.Income -> AppRoutes.NEW_INCOME
                                    QuickAddAddKind.Account -> AppRoutes.NEW_ACCOUNT
                                    QuickAddAddKind.Expense -> AppRoutes.NEW_EXPENSE
                                }
                            )
                        },
                        savedStateHandle = entry.savedStateHandle,
                    )
                }
                composable(
                    route = AppRoutes.ACCOUNT_EDIT_PATTERN,
                    arguments = AppRoutes.accountEditArguments,
                ) { entry ->
                    AccountEditScreen(
                        accountId = AppRoutes.accountIdOf(
                            entry.arguments?.getString(AppRoutes.ARG_ACCOUNT_ID)
                        ).orEmpty(),
                        onDone = { navController.popBackStack() },
                        onSaved = {
                            navController.previousBackStackEntry
                                ?.savedStateHandle
                                ?.set(ACCOUNT_SAVED_KEY, true)
                            navController.popBackStack()
                        },
                    )
                }
                composable(AppRoutes.NEW_EXPENSE) {
                    CategoryCreateScreen(
                        kind = CategoryKind.Expense,
                        onDone = { navController.popBackStack() },
                    )
                }
                composable(AppRoutes.NEW_INCOME) {
                    CategoryCreateScreen(
                        kind = CategoryKind.Income,
                        onDone = { navController.popBackStack() },
                    )
                }
                composable(AppRoutes.NEW_ACCOUNT) {
                    AccountCreateScreen(
                        onDone = { navController.popBackStack() },
                        onSaved = { navController.popBackStack() },
                    )
                }
                composable(AppRoutes.TRANSACTIONS) { entry ->
                    TransactionsScreen(
                        savedStateHandle = entry.savedStateHandle,
                        onEditTransaction = { id -> navController.navigate(AppRoutes.form(transactionId = id)) },
                        onEditSplit = { id -> navController.navigate(AppRoutes.form(splitId = id)) },
                    )
                }
                composable(AppRoutes.ACCOUNTS) {
                    AccountsScreen()
                }
                composable(AppRoutes.ANALYTICS) {
                    AnalyticsScreen()
                }
                composable(AppRoutes.PLANNING) {
                    PlanningScreen()
                }
                composable(AppRoutes.SETTINGS) {
                    SettingsScreen(
                        onSetupPin = { navController.navigate(AppRoutes.PIN_SETUP) },
                        onBack = { navController.popBackStack() },
                        onInvestments = { navController.navigate(AppRoutes.INVESTMENTS) },
                    )
                }
                composable(AppRoutes.INVESTMENTS) {
                    InvestmentsScreen(onBack = { navController.popBackStack() })
                }
                composable(AppRoutes.NOTIFICATIONS) {
                    NotificationsScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(AppRoutes.PIN_SETUP) {
                    val skip: (() -> Unit)? = if (lockSetupRequested) {
                        {
                            container.appLockSession.finishSetup()
                            container.unlockSession()
                            navController.popBackStack()
                        }
                    } else {
                        null
                    }
                    PinSetupScreen(
                        onCancel = { navController.popBackStack() },
                        onSaved = {
                            if (lockSetupRequested) container.appLockSession.finishSetup()
                            navController.popBackStack()
                        },
                        onSkip = skip,
                    )
                }
                composable(
                    route = AppRoutes.FORM_PATTERN,
                    arguments = AppRoutes.formArguments,
                ) { entry ->
                    TransactionFormScreen(
                        transactionId = AppRoutes.transactionIdOf(
                            entry.arguments?.getString(AppRoutes.ARG_TRANSACTION_ID)
                        ),
                        initialKind = AppRoutes.kindOf(entry.arguments?.getString(AppRoutes.ARG_KIND)),
                        startScanning = entry.arguments?.getBoolean(AppRoutes.ARG_SCAN) == true,
                        splitId = AppRoutes.splitIdOf(entry.arguments?.getString(AppRoutes.ARG_SPLIT)),
                        prefillAccountId = entry.arguments?.getString(AppRoutes.ARG_ACCOUNT),
                        prefillCategoryId = entry.arguments?.getString(AppRoutes.ARG_CATEGORY),
                        prefillDestinationId = entry.arguments?.getString(AppRoutes.ARG_DESTINATION),
                        onDone = { navController.popBackStack() },
                    )
                }
                }
            }

            // Плавающий тулбар и FAB лежат поверх контента: список прокручивается под ними,
            // отдельной полосы-подложки нет. Кнопка открывает форму, FAB-меню с тулбаром
            // запрещено гайдлайном M3.
            AnimatedVisibility(
                visible = showBar,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(TAB_FADE_MILLIS)) +
                    scaleIn(tween(TAB_FADE_MILLIS), initialScale = FLOATING_BAR_HIDDEN_SCALE),
                exit = fadeOut(tween(TAB_FADE_MILLIS)) +
                    scaleOut(tween(TAB_FADE_MILLIS), targetScale = FLOATING_BAR_HIDDEN_SCALE),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = dimensionResource(R.dimen.space_md)),
                    contentAlignment = Alignment.Center,
                ) {
                    // Шесть вкладок плюс Expressive FAB 80 в обычном формате занимают 404dp.
                    // На 360dp берём компактные FAB 56 и padding 4 (пара = 360dp), а на ещё более
                    // узких — горизонтальный скролл, чтобы тач-цели 48dp не сжимались.
                    val compact = maxWidth < dimensionResource(R.dimen.floating_bar_pair_width)
                    val narrow = maxWidth < dimensionResource(R.dimen.floating_bar_compact_width)
                    val scrollState = rememberScrollState()
                    val floatingShape = RoundedCornerShape(dimensionResource(R.dimen.floating_toolbar_corner))
                    val shadowColor = MaterialTheme.colorScheme.scrim
                    // Светлая тема: белая таблетка `surfaceContainerLowest` с контуром
                    // `outlineVariant` — как на макете нового appbar. В тёмной `surfaceContainerLowest`
                    // почти совпадает с фоном, а тень не видна: поднимаем тон до
                    // `surfaceContainerHigh` и меняем контур на более контрастный `outline`.
                    val darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                    val floatingColors = FloatingToolbarDefaults.standardFloatingToolbarColors().copy(
                        toolbarContainerColor = if (darkTheme) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                    )
                    Row(
                        modifier = if (narrow) {
                            Modifier.horizontalScroll(scrollState)
                        } else {
                            Modifier
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(
                            dimensionResource(
                                if (compact) R.dimen.space_sm else R.dimen.space_md,
                            )
                        ),
                    ) {
                        HorizontalFloatingToolbar(
                            expanded = true,
                            modifier = Modifier
                                .height(dimensionResource(R.dimen.floating_toolbar_height))
                                .shadow(
                                    elevation = dimensionResource(R.dimen.floating_toolbar_elevation),
                                    shape = floatingShape,
                                    ambientColor = shadowColor,
                                    spotColor = shadowColor,
                                )
                                // Контур: тень на светлом фоне почти не читается, а волосяная
                                // линия отделяет таблетку от текста, который уходит под неё.
                                .border(
                                    width = dimensionResource(R.dimen.floating_toolbar_border),
                                    color = if (darkTheme) {
                                        MaterialTheme.colorScheme.outline
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = floatingShape,
                                ),
                            colors = floatingColors,
                            contentPadding = PaddingValues(
                                horizontal = dimensionResource(
                                    if (compact) {
                                        R.dimen.floating_toolbar_padding_horizontal_compact
                                    } else {
                                        R.dimen.floating_toolbar_padding_horizontal
                                    }
                                ),
                                vertical = dimensionResource(R.dimen.floating_toolbar_padding_vertical),
                            ),
                            shape = floatingShape,
                        ) {
                            TABS.forEach { tab ->
                                AppToolbarTab(
                                    tab = tab,
                                    selected = route == tab.route,
                                    onClick = { navController.navigateToTab(tab.route) },
                                )
                            }
                        }
                        // Кнопка есть на каждой вкладке: добавление операции доступно отовсюду,
                        // а центрируется вся пара «таблетка + FAB» целиком.
                        AppFab(
                            onClick = { navController.navigate(AppRoutes.form()) },
                            contentDescription = stringResource(R.string.action_add_transaction),
                            compact = compact,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Оболочка вкладок больше не нужна: `Scaffold` с панелью живёт в [MainScaffold], а экран
 * рисует только своё содержимое (свой `AppScreenScaffold` с `TopAppBar`).
 */
private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    // «Операции» при каждом входе на вкладку начинаются списком текущего месяца: месяц,
    // на котором остановились в прошлый раз, и календарь не восстанавливаются.
    val entry = currentBackStackEntry
    if (route == AppRoutes.TRANSACTIONS && entry?.destination?.route == route) {
        resetTransactionsTabToDefaults(entry.savedStateHandle)
    }
}

/** Анимации навигации: вкладки переключаются без анимации, дочерние экраны — слайдом. */
private const val TAB_FADE_MILLIS = 150
private const val SLIDE_MILLIS = 240

/** Плавающая панель уходит и возвращается масштабом: полосы-подложки под ней нет. */
private const val FLOATING_BAR_HIDDEN_SCALE = 0.9f

/** Вкладки: панель остаётся на месте, поэтому экрану достаточно мгновенной подмены. */
private val TAB_ROUTES = TABS.map { it.route }.toSet()

/** Экраны, которые открываются «поверх» вкладки и закрываются назад: форма операции, создание кода. */
private val DETAIL_ROUTES =
    setOf(
        AppRoutes.FORM_PATTERN,
        AppRoutes.ACCOUNT_EDIT_PATTERN,
        AppRoutes.NEW_EXPENSE,
        AppRoutes.NEW_INCOME,
        AppRoutes.NEW_ACCOUNT,
        AppRoutes.PIN_SETUP,
        AppRoutes.SETTINGS,
        AppRoutes.INVESTMENTS,
        AppRoutes.NOTIFICATIONS,
        AppRoutes.REGISTER,
    )

private val slideSpec get() = tween<IntOffset>(SLIDE_MILLIS, easing = FastOutSlowInEasing)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isOpeningDetail(): Boolean =
    targetState.destination.route in DETAIL_ROUTES

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isClosingDetail(): Boolean =
    initialState.destination.route in DETAIL_ROUTES

private val detailEnterTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition =
    { if (isOpeningDetail()) slideInFromRight() else EnterTransition.None }

private val noEnterTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition =
    { EnterTransition.None }

private val detailExitTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition =
    { if (isClosingDetail()) slideOutToRight() else ExitTransition.None }

private val noExitTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition =
    { ExitTransition.None }

private val noPredictivePopEnterTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition =
    { EnterTransition.None }

private val detailPredictivePopExitTransition:
    AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition =
    { if (isClosingDetail()) slideOutToRight() else ExitTransition.None }

/** Форма открывается «поверх» вкладки: въезжает справа, вкладка под ней остаётся на месте. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideInFromRight(): EnterTransition =
    slideIntoContainer(SlideDirection.Left, slideSpec)

/** Возврат назад — обратное движение: форма уезжает вправо, вкладка уже стоит на месте. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.slideOutToRight(): ExitTransition =
    slideOutOfContainer(SlideDirection.Right, slideSpec)
