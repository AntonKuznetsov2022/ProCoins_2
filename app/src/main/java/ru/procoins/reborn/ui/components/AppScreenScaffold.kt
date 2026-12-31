package ru.procoins.reborn.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType

/**
 * Действия общего tab-топбара: колокол и аватар. Приходят из каркаса вкладок, чтобы
 * экраны не тащили навигационные зависимости и не дублировали кнопки.
 */
data class TabChrome(
    val avatarInitial: String,
    val onNotifications: () -> Unit,
    val onSettings: () -> Unit,
)

/** Значение задаёт `MainScaffold`; вне вкладок null — детальные экраны живут без колокола. */
val LocalTabChrome = compositionLocalOf<TabChrome?> { null }

/**
 * Прокручиваемая колонка формы: отступы каркаса, IME и шаг [R.dimen.space_sm] между блоками.
 */
@Composable
fun AppFormColumn(
    inner: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(appContentPadding(inner, ignoreBottomWhenIme = true))
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
        content = content,
    )
}

/**
 * Общий shell экрана: `TopAppBar` + snackbar + FAB + системные инсеты.
 * Экраны отличаются только заголовком, действиями и содержимым — свой `Scaffold` в экране запрещён.
 *
 * [tabTopBar] включает вид вкладки: заголовок — бренд приложения, справа — колокол
 * (`notifications`) и аватар (`settings`) из [LocalTabChrome]. В детальном виде
 * (по умолчанию) остаётся переданный [title] и необязательная стрелка «Назад».
 *
 * IME в `contentWindowInsets` не входит: клавиатуру экраны с вводом берут через
 * `Modifier.imePadding()` на скролле. Иначе Scaffold и `imePadding` суммируются — между полем
 * и клавиатурой остаётся пустой зазор примерно в высоту IME (`.cursor/notes/known-issues/ui-compose.md`).
 *
 * Высота шапки — `app_bar_height` = 56, стандарт M3 small top app bar; заголовок —
 * `AppType.topBarTitle` (titleLarge 22/28), подзаголовок — `AppType.meta`. `expandedHeight`,
 * а не `Modifier.height`: системные инсеты навешиваются снаружи высоты, иначе статус-бар
 * съел бы половину заголовка.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    tabTopBar: Boolean = false,
    centerTitle: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    val tabChrome = LocalTabChrome.current
    val settingsLabel = stringResource(R.string.nav_settings)
    val titleBlock: @Composable () -> Unit = {
        Column {
            Text(
                text = if (tabTopBar) stringResource(R.string.app_name) else title,
                style = AppType.topBarTitle,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = AppType.meta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val navigationBlock: @Composable () -> Unit = {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("action_back")) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        }
    }
    val actionsBlock: @Composable RowScope.() -> Unit = {
        actions()
        if (tabTopBar && tabChrome != null) {
            IconButton(
                onClick = tabChrome.onNotifications,
                modifier = Modifier.testTag("action_notifications"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = stringResource(R.string.notifications_title),
                    modifier = Modifier.size(dimensionResource(R.dimen.top_bar_icon_size)),
                )
            }
            IconButton(
                onClick = tabChrome.onSettings,
                modifier = Modifier
                    .testTag("action_settings")
                    .semantics { contentDescription = settingsLabel },
            ) {
                Box(
                    modifier = Modifier
                        .size(dimensionResource(R.dimen.top_bar_avatar_size))
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tabChrome.avatarInitial,
                        style = AppType.cta,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
        }
    }
    val topBarColors = TopAppBarDefaults.topAppBarColors(
        containerColor = surface,
        scrolledContainerColor = surface,
    )
    Scaffold(
        modifier = modifier,
        containerColor = surface,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.exclude(WindowInsets.ime),
        topBar = {
            if (centerTitle) {
                CenterAlignedTopAppBar(
                    expandedHeight = dimensionResource(R.dimen.app_bar_height),
                    title = titleBlock,
                    navigationIcon = navigationBlock,
                    actions = actionsBlock,
                    colors = topBarColors,
                )
            } else {
                TopAppBar(
                    expandedHeight = dimensionResource(R.dimen.app_bar_height),
                    title = titleBlock,
                    navigationIcon = navigationBlock,
                    actions = actionsBlock,
                    colors = topBarColors,
                )
            }
        },
        snackbarHost = {
            snackbarHostState?.let { hostState ->
                SnackbarHost(
                    hostState = hostState,
                    // На вкладке снизу висит плавающий тулбар каркаса: снекбар поднимается над ним.
                    modifier = Modifier.padding(bottom = LocalSnackbarBottomPadding.current),
                )
            }
        },
        floatingActionButton = floatingActionButton,
        content = content,
    )
}
