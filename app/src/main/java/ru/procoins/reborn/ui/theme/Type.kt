package ru.procoins.reborn.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ru.procoins.reborn.R

/**
 * Единственное место, где задаются размеры, веса и трекинг текста.
 *
 * Шкала BRD-05: **6 базовых размеров / 8 слотов + S7TopBar**. Победители и поглощения — Приложение А
 * `brd-05-visual-system.md`. Имена ролей [AppType] не меняются.
 *
 * S1 displayLarge 40 · S2 displaySmall 24 · S3 headlineMedium 20 · S4 titleLarge 16 ·
 * S5 bodyLarge 14 · S6 bodySmall / labelLarge / labelMedium 12 (вес и трекинг различают
 * labelLarge и labelMedium) · S6-small caption 10 (плотная мета плитки быстрого ввода).
 *
 * Плюс [S7TopBar] — 22/28 Regular: стандартный titleLarge для шапки 56 dp (M3 small top
 * app bar). Слот `Typography.titleLarge` отдан ему, а прежние роли на S4 (суммы-акценты,
 * диалоги) ссылаются на S4 напрямую.
 *
 * Гарнитура — статический Roboto (`AppFontFamily`). `tnum` выравнивает суммы в колонках.
 */
private const val TABULAR_NUMBERS = "tnum"

/** Трекинг подписей: 0.2, а не 0.5 из M3 — капс на кириллице с 0.5 расползается. */
private const val OVERLINE_TRACKING = 0.2f

private val TNUM = TABULAR_NUMBERS

/** Статический Roboto (Regular / Medium / Bold / Black) — как `AppFontFamily` эталона. */
val AppFontFamily = FontFamily(
    Font(R.font.roboto_regular, FontWeight.Normal),
    Font(R.font.roboto_medium, FontWeight.Medium),
    Font(R.font.roboto_medium, FontWeight.SemiBold),
    Font(R.font.roboto_bold, FontWeight.Bold),
    Font(R.font.roboto_bold, FontWeight.ExtraBold),
    Font(R.font.roboto_black, FontWeight.Black),
)

private val S1 = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 40.sp,
    lineHeight = 48.sp,
    fontFeatureSettings = TNUM,
)

private val S2 = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 24.sp,
    lineHeight = 30.sp,
    fontFeatureSettings = TNUM,
)

private val S3 = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    fontFeatureSettings = TNUM,
)

private val S4 = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    fontFeatureSettings = TNUM,
)

private val S5 = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    fontFeatureSettings = TNUM,
)

private val S6Body = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontFeatureSettings = TNUM,
)

private val S6LabelBold = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.sp,
)

private val S6LabelMedium = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = OVERLINE_TRACKING.sp,
)

/** Самая мелкая подпись: мета бюджета плитки быстрого ввода должна влезать в одну строку. */
private val S6Small = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 10.sp,
    lineHeight = 12.sp,
    fontFeatureSettings = TNUM,
)

/** Стандартный заголовок шапки M3 (56 dp): titleLarge 22/28 Regular. Вне шкалы BRD-05. */
private val S7TopBar = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 22.sp,
    lineHeight = 28.sp,
)

/**
 * Восемь явных слотов (S1–S6 + два label на S6) плюс [S7TopBar] для слота M3 `titleLarge`.
 * Поглощённые слоты M3 повторяют победителя, чтобы `Typography` оставался полным, а экраны не
 * ссылались на исчезнувшие кегли. Экранные роли берут только эти размеры: новых кеглей под
 * конкретный экран не заводится (BRD-05 §3.3, AC-10).
 */
val AppTypography: Typography = Typography(
    displayLarge = S1,
    displayMedium = S1,
    displaySmall = S2,
    headlineLarge = S2,
    headlineMedium = S3,
    headlineSmall = S3,
    titleLarge = S7TopBar,
    titleMedium = S4,
    titleSmall = S4,
    bodyLarge = S5,
    bodyMedium = S5,
    bodySmall = S6Body,
    labelLarge = S6LabelBold,
    labelMedium = S6LabelMedium,
    labelSmall = S6LabelMedium,
    // Expressive-слоты. Не заданный слот M3 подставил бы из своего Roboto, поэтому каждый
    // повторяет свой базовый стиль; отдельного усиленного начертания нет.
    displayLargeEmphasized = S1,
    displayMediumEmphasized = S1,
    displaySmallEmphasized = S2,
    headlineLargeEmphasized = S2,
    headlineMediumEmphasized = S3,
    headlineSmallEmphasized = S3,
    titleLargeEmphasized = S7TopBar,
    titleMediumEmphasized = S4,
    titleSmallEmphasized = S4,
    bodyLargeEmphasized = S5,
    bodyMediumEmphasized = S5,
    bodySmallEmphasized = S6Body,
    labelLargeEmphasized = S6LabelBold,
    labelMediumEmphasized = S6LabelMedium,
    labelSmallEmphasized = S6LabelMedium,
)

/**
 * Именованные роли (`AGENTS.md` §6). Экран берёт токен, а не собирает `copy(weight=…)`.
 */
object AppType {

    /** Крупная сумма-герой (баланс, итог периода) — S2 displaySmall 24/30. */
    val amountPrimary: TextStyle = AppTypography.displaySmall

    /** Сумма в поле ввода формы — S3 headlineMedium 20/26. */
    val amountField: TextStyle = AppTypography.headlineMedium

    /** Сумма в строке списка — S5 bodyLarge 14/20 Medium, табличные цифры. */
    val amountRow: TextStyle = AppTypography.bodyLarge.copy(fontWeight = FontWeight.Medium)

    /** Акцентное число (доля категории, метрика, цифра клавиатуры) — S4 titleLarge 16/22 Bold. */
    val amountEmphasis: TextStyle = S4.copy(fontWeight = FontWeight.Bold)

    /** Заголовок стандартной шапки M3 (56 dp) — titleLarge 22/28 Regular. */
    val topBarTitle: TextStyle = AppTypography.titleLarge

    /** Заголовок секции карточки — S6 labelMedium 12/16 Medium, капс на рендере. */
    val sectionHeader: TextStyle = AppTypography.labelMedium

    /** Заголовок плотной карточки — S5 bodyLarge 14/20. */
    val cardHeader: TextStyle = AppTypography.bodyLarge

    /** Основной текст с лёгким акцентом (итог, подпись значения). */
    val bodyEmphasis: TextStyle = AppTypography.bodyLarge.copy(fontWeight = FontWeight.Medium)

    /** Основной читаемый текст — S5 14/20. */
    val body: TextStyle = AppTypography.bodyLarge

    /** Вторая строка под заголовком — S6 bodySmall 12/16. */
    val supporting: TextStyle = AppTypography.bodySmall

    /** Плотная мета плитки (сумма бюджета и процент) — S6-small 10/12, одна строка. */
    val caption: TextStyle = S6Small

    /** Подписи, оверлайны, бейджи — S6 labelMedium 12/16 Medium + 0.2. */
    val meta: TextStyle = AppTypography.labelMedium

    /** Компактные числа в chrome — S6 labelMedium 12/16 Medium, табличные цифры. */
    val metaNumeric: TextStyle = AppTypography.labelMedium.copy(fontFeatureSettings = TNUM)

    /** Заголовок диалога — S4 titleLarge 16/22 Bold. */
    val dialogTitle: TextStyle = S4.copy(fontWeight = FontWeight.Bold)

    /** Кнопка диалога — S4 titleLarge 16/22 Bold, строчными. */
    val dialogButton: TextStyle = S4.copy(fontWeight = FontWeight.Bold)

    /**
     * Подпись поля формы — S6 labelMedium + lineHeight 12, капс на рендере. Строка держится
     * впритык: зазор 4 до рамки, иначе подпись «съедает» ритм формы.
     */
    val fieldLabel: TextStyle = AppTypography.labelMedium.copy(lineHeight = 12.sp)

    /** Значение поля ввода — S5 bodyLarge 14/20: в поле 40dp строка по центру без воздуха. */
    val field: TextStyle = AppTypography.bodyLarge

    /** Подпись кнопки и текстового действия — S6 labelLarge 12/16 Bold, капс на рендере. */
    val cta: TextStyle = AppTypography.labelLarge
}