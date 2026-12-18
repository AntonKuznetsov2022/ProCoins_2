package ru.procoins.reborn.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.view.View
import android.view.Window
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import ru.procoins.reborn.R
import ru.procoins.reborn.ui.theme.AppType
import ru.procoins.reborn.ui.theme.ProCoinsTheme
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Сканер QR-кода чека.
 *
 * Камера — фон всего диалога, поверх неё только хром: закрыть, фонарик, видоискатель,
 * подсказка и способы ввода. Позиций в QR нет — распознаём реквизиты (`t`, `s`, `fn`, `i`, `fp`),
 * по которым провайдер найдёт чек. Камера не обязательна: строку можно вставить руками,
 * а QR — распознать с фото из галереи (фото-пикер не требует разрешения на хранилище).
 *
 * [onScanned] возвращает, принят ли код: `true` — диалог можно закрывать, `false` — строка
 * не является QR чека, и ошибку показываем здесь же, не выкидывая пользователя из сканера.
 */
@Composable
fun QrScanDialog(
    onScanned: (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(context.hasCameraPermission()) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    // Без камеры сразу открываем ручной ввод: пустой чёрный видоискатель ничего не объясняет.
    var manual by rememberSaveable { mutableStateOf(!granted) }
    var manualValue by rememberSaveable { mutableStateOf("") }
    var torchOn by remember { mutableStateOf(false) }
    var torchAvailable by remember { mutableStateOf(false) }
    var galleryLoading by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    // Неверный код показываем в самом сканере: диалог не закрывается, чтобы можно было
    // навести камеру заново или поправить строку, не теряя введённое.
    var error by remember { mutableStateOf<String?>(null) }

    // Один клиент на диалог: им же распознаём фото из галереи. Закрывается вместе с композицией.
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
        )
    }
    DisposableEffect(scanner) {
        onDispose { scanner.close() }
    }

    val galleryEmpty = stringResource(R.string.checkout_scan_gallery_empty)
    val invalidQr = stringResource(R.string.checkout_qr_invalid)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { result ->
        granted = result
        manual = !result
        if (!result) torchOn = false
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        notice = null
        error = null
        galleryLoading = true
        scope.launch {
            val raw = try {
                readQrFromImage(context, uri, scanner)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            galleryLoading = false
            when {
                raw.isNullOrBlank() -> notice = galleryEmpty
                !onScanned(raw) -> error = invalidQr
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!granted && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            // Оверлей камеры рисуется под системными полосами, а не внутри их отступа.
            decorFitsSystemWindows = false,
        ),
    ) {
    ScannerSystemBars()
    // Сканер — оверлей камеры: он тёмный в любой теме приложения. Без явной тёмной схемы
    // карточка ручного ввода и поля брали бы цвета светлой темы и рисовались белым блоком
    // посреди чёрного экрана. Это не чтение системной темы, а осознанная инверсия подложки.
    ProCoinsTheme(darkTheme = true) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
            Box(Modifier.fillMaxSize()) {
                if (granted && !manual) {
                    CameraBarcodeScanner(
                        scanner = scanner,
                        torchOn = torchOn,
                        onTorchAvailable = { torchAvailable = it },
                        onBarcode = { raw ->
                            // Диалог закрывает вызывающая сторона: отказ — остаёмся на камере
                            // и объясняем, почему код не подошёл.
                            val accepted = onScanned(raw)
                            error = if (accepted) null else invalidQr
                            accepted
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                ScannerScrim()
                Column(Modifier.fillMaxSize()) {
                    ScannerTopBar(
                        showTorch = granted && !manual && torchAvailable,
                        torchOn = torchOn,
                        onTorchToggle = { torchOn = !torchOn },
                        onDismiss = onDismiss,
                    )
                    if (manual) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(
                                    horizontal = dimensionResource(R.dimen.space_2xl),
                                    vertical = dimensionResource(R.dimen.space_sm),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Прокрутка — на обёртке поверх карточки: на самой карточке она
                            // растягивала бы её фон на всю свободную высоту экрана.
                            Box(Modifier.verticalScroll(rememberScrollState())) {
                                ManualReceiptEntry(
                                    value = manualValue,
                                    onValueChange = {
                                        manualValue = it
                                        // Правка строки — новая попытка: старую ошибку убираем.
                                        error = null
                                    },
                                    onApply = {
                                        if (!onScanned(manualValue)) error = invalidQr
                                    },
                                    onGallery = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    },
                                    galleryLoading = galleryLoading,
                                    granted = granted,
                                    onRequestCamera = {
                                        permissionLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    onBackToCamera = {
                                        manual = false
                                        error = null
                                    },
                                    notice = notice,
                                    error = error,
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = dimensionResource(R.dimen.space_lg)),
                            contentAlignment = Alignment.Center,
                        ) {
                            ScanTarget()
                        }
                        ScannerFooter(
                            galleryLoading = galleryLoading,
                            notice = notice,
                            error = error,
                            onGallery = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            onManual = {
                                manual = true
                                error = null
                            },
                        )
                    }
                }
            }
        }
    }
    }
}

/**
 * Затемнение кадра: камера бывает и на солнце, и над белым столом, а хром сканера должен
 * читаться. Замер кадра ML Kit идёт по сенсору, а не по экрану, поэтому видимое затемнение
 * распознаванию не мешает — приглушаем весь кадр, а верх и низ сильнее (как в макете).
 */
@Composable
private fun ScannerScrim() {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.60f),
                    0.22f to Color.Black.copy(alpha = 0.30f),
                    0.55f to Color.Black.copy(alpha = 0.28f),
                    0.78f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Black.copy(alpha = 0.82f),
                )
            )
    )
}

/**
 * Системные иконки поверх камеры всегда светлые: оверлей тёмный в любой теме приложения.
 * Флаги ставим окну диалога, а не Activity — после закрытия оно уничтожается.
 */
@Composable
private fun ScannerSystemBars() {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view) {
        // В `Dialog` сам `LocalView` — это `DialogLayout`, который и реализует `DialogWindowProvider`;
        // при вложенной обёртке ищем провайдера по цепочке родителей.
        val window = view.findDialogWindow()
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller == null) return@DisposableEffect onDispose {}

        val previousStatus = controller.isAppearanceLightStatusBars
        val previousNavigation = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        onDispose {
            controller.isAppearanceLightStatusBars = previousStatus
            controller.isAppearanceLightNavigationBars = previousNavigation
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScannerTopBar(
    showTorch: Boolean,
    torchOn: Boolean,
    onTorchToggle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primaryFixed
    TopAppBar(
        title = { Text(stringResource(R.string.checkout_scan_screen_title)) },
        navigationIcon = {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("qr_scan_close"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.checkout_scan_close),
                )
            }
        },
        actions = {
            if (showTorch) {
                IconButton(
                    onClick = onTorchToggle,
                    modifier = Modifier.testTag("qr_scan_torch"),
                ) {
                    Icon(
                        imageVector = if (torchOn) {
                            Icons.Filled.FlashlightOn
                        } else {
                            Icons.Outlined.FlashlightOn
                        },
                        contentDescription = stringResource(R.string.checkout_scan_torch),
                        tint = if (torchOn) accent else Color.White,
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = Color.White,
            navigationIconContentColor = Color.White,
            actionIconContentColor = Color.White,
        ),
    )
}

/** Видоискатель: тонкая рамка с акцентными углами, подсказка приклеена к её нижней грани. */
@Composable
private fun ScanTarget(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primaryFixed
    val frameSize = dimensionResource(R.dimen.scanner_frame_size)
    val corner = dimensionResource(R.dimen.card_corner)
    val frameStroke = dimensionResource(R.dimen.scanner_frame_stroke)
    val bracketLength = dimensionResource(R.dimen.scanner_bracket_length)
    val bracketWidth = dimensionResource(R.dimen.scanner_bracket_width)
    val scanLineHeight = dimensionResource(R.dimen.scanner_scan_line_height)

    val transition = rememberInfiniteTransition(label = "scan")
    val sweep by transition.animateFloat(
        initialValue = 0.1f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scanSweep",
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(frameSize)) {
            drawScannerFrame(
                sweep = sweep,
                accent = accent,
                corner = corner.toPx(),
                frameStroke = frameStroke.toPx(),
                bracketLength = bracketLength.toPx(),
                bracketWidth = bracketWidth.toPx(),
                scanLineHeight = scanLineHeight.toPx(),
            )
        }
        // Подсказка — не отдельная «пилюля» в воздухе: она приклеена к нижней грани рамки и шире
        // её на 8dp с каждой стороны, поэтому рамка и подпись читаются одним блоком (как в макете).
        Surface(
            modifier = Modifier.width(frameSize + dimensionResource(R.dimen.space_lg)),
            color = Color.Black.copy(alpha = 0.55f),
            contentColor = Color.White,
            shape = RoundedCornerShape(dimensionResource(R.dimen.radius_md)),
        ) {
            Text(
                text = stringResource(R.string.checkout_scan_title),
                style = AppType.body,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(
                    horizontal = dimensionResource(R.dimen.space_md),
                    vertical = dimensionResource(R.dimen.space_sm),
                ),
            )
        }
    }
}

private fun DrawScope.drawScannerFrame(
    sweep: Float,
    accent: Color,
    corner: Float,
    frameStroke: Float,
    bracketLength: Float,
    bracketWidth: Float,
    scanLineHeight: Float,
) {
    val inset = frameStroke / 2f
    val frameTopLeft = Offset(inset, inset)
    val frameSize = Size(size.width - frameStroke, size.height - frameStroke)
    val radius = CornerRadius(corner)

    // Свечение: едва заметный широкий штрих под контуром. Широкий ореол (5×) в этой теме
    // выбеливал всю рамку — в макете контур почти не светится, акцент держат только углы.
    drawRoundRect(
        color = accent.copy(alpha = 0.05f),
        topLeft = frameTopLeft,
        size = frameSize,
        cornerRadius = radius,
        style = Stroke(width = frameStroke * 3f),
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.40f),
        topLeft = frameTopLeft,
        size = frameSize,
        cornerRadius = radius,
        style = Stroke(width = frameStroke),
    )

    // Углы: дуга скругления + короткие продолжения вдоль сторон. Скобки идут по тому же
    // прямоугольнику, что и контур: смещение внутрь давало две параллельные дуги в углу.
    val left = inset
    val top = inset
    val right = size.width - inset
    val bottom = size.height - inset
    val brackets = Path().apply {
        // Правые углы идут «по часовой»: точка входа дуги совпадает с текущей точкой пути,
        // поэтому `arcTo` только рисует дугу. Левым нужен обратный обход (минус в sweep):
        // при прямом направлении `arcTo` сначала чертит хорду от текущей точки к началу
        // дуги — угол перечёркивался по диагонали.
        moveTo(left + bracketLength, top)
        lineTo(left + corner, top)
        arcTo(Rect(left, top, left + 2f * corner, top + 2f * corner), 270f, -90f, false)
        lineTo(left, top + bracketLength)

        moveTo(right - bracketLength, top)
        lineTo(right - corner, top)
        arcTo(Rect(right - 2f * corner, top, right, top + 2f * corner), 270f, 90f, false)
        lineTo(right, top + bracketLength)

        moveTo(right, bottom - bracketLength)
        lineTo(right, bottom - corner)
        arcTo(
            Rect(right - 2f * corner, bottom - 2f * corner, right, bottom),
            0f,
            90f,
            false,
        )
        lineTo(right - bracketLength, bottom)

        moveTo(left, bottom - bracketLength)
        lineTo(left, bottom - corner)
        arcTo(Rect(left, bottom - 2f * corner, left + 2f * corner, bottom), 180f, -90f, false)
        lineTo(left + bracketLength, bottom)
    }
    drawPath(
        path = brackets,
        color = accent.copy(alpha = 0.18f),
        style = Stroke(width = bracketWidth * 3f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = brackets,
        color = accent,
        style = Stroke(width = bracketWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    // Линия сканирования ходит внутри рамки и гаснет к краям.
    val lineY = top + (bottom - top) * sweep
    val lineLeft = left + corner
    val lineWidth = right - left - 2f * corner
    val glowHeight = size.height * 0.10f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, accent.copy(alpha = 0.22f), Color.Transparent),
            startY = lineY - glowHeight,
            endY = lineY + glowHeight,
        ),
        topLeft = Offset(lineLeft, lineY - glowHeight),
        size = Size(lineWidth, glowHeight * 2f),
    )
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, accent.copy(alpha = 0.95f), Color.Transparent),
            startX = lineLeft,
            endX = lineLeft + lineWidth,
        ),
        topLeft = Offset(lineLeft, lineY - scanLineHeight / 2f),
        size = Size(lineWidth, scanLineHeight),
    )
}

@Composable
private fun ScannerFooter(
    galleryLoading: Boolean,
    notice: String?,
    error: String?,
    onGallery: () -> Unit,
    onManual: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val border = BorderStroke(
        width = dimensionResource(R.dimen.field_border_width),
        color = Color.White.copy(alpha = 0.35f),
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = dimensionResource(R.dimen.space_2xl),
                end = dimensionResource(R.dimen.space_2xl),
                bottom = dimensionResource(R.dimen.space_2xl),
            ),
        verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_sm)),
    ) {
        // Ошибка распознавания живёт здесь же, у кнопок: видоискатель не перекрыт, а сообщение
        // видно в момент, когда пользователь ещё целится камерой.
        if (error != null) {
            ScannerNotice(text = error, color = MaterialTheme.colorScheme.error)
        }
        if (notice != null) {
            ScannerNotice(text = notice, color = Color.White.copy(alpha = 0.9f))
        }
        AppOutlinedButton(
            text = stringResource(R.string.checkout_scan_gallery),
            onClick = onGallery,
            enabled = !galleryLoading,
            loading = galleryLoading,
            icon = Icons.Outlined.PhotoLibrary,
            colors = scannerOutlinedColors(),
            border = border,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("qr_scan_gallery"),
        )
        AppOutlinedButton(
            text = stringResource(R.string.checkout_scan_manual),
            onClick = onManual,
            icon = Icons.Outlined.Keyboard,
            colors = scannerOutlinedColors(),
            border = border,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("qr_scan_manual_switch"),
        )
    }
}

@Composable
private fun ManualReceiptEntry(
    value: String,
    onValueChange: (String) -> Unit,
    onApply: () -> Unit,
    onGallery: () -> Unit,
    galleryLoading: Boolean,
    granted: Boolean,
    onRequestCamera: () -> Unit,
    onBackToCamera: () -> Unit,
    notice: String?,
    error: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(dimensionResource(R.dimen.card_corner)),
    ) {
        Column(
            modifier = Modifier.padding(dimensionResource(R.dimen.space_lg)),
            verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.space_md)),
        ) {
            Text(
                text = stringResource(R.string.checkout_scan_manual_hint),
                style = AppType.supporting,
                color = colors.onSurfaceVariant,
            )
            AppTextField(
                value = value,
                onValueChange = onValueChange,
                label = stringResource(R.string.checkout_scan_manual_label),
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                testTag = "qr_scan_manual_input",
            )
            AppButton(
                text = stringResource(R.string.checkout_scan_apply),
                onClick = onApply,
                enabled = value.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("qr_scan_manual_apply"),
            )
            AppTextButton(
                text = stringResource(
                    if (granted) {
                        R.string.checkout_scan_back_to_camera
                    } else {
                        R.string.checkout_scan_grant
                    }
                ),
                onClick = if (granted) onBackToCamera else onRequestCamera,
                icon = Icons.Filled.PhotoCamera,
                modifier = Modifier.fillMaxWidth(),
            )
            AppTextButton(
                text = stringResource(
                    if (galleryLoading) {
                        R.string.checkout_scan_gallery_busy
                    } else {
                        R.string.checkout_scan_gallery
                    }
                ),
                onClick = onGallery,
                enabled = !galleryLoading,
                icon = Icons.Outlined.PhotoLibrary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("qr_scan_gallery"),
            )
            if (notice != null) {
                ScannerNotice(text = notice, color = colors.onSurfaceVariant)
            }
            // Ошибка валидации — прямо под полем: правка строки её сбрасывает.
            if (error != null) {
                ScannerNotice(text = error, color = colors.error)
            }
        }
    }
}

@Composable
private fun ScannerNotice(text: String, color: Color) {
    Text(text = text, style = AppType.supporting, color = color)
}

@Composable
private fun scannerOutlinedColors(): ButtonColors = ButtonDefaults.outlinedButtonColors(
    contentColor = Color.White,
    disabledContentColor = Color.White.copy(alpha = 0.6f),
)

/**
 * Превью камеры + анализ кадров ML Kit.
 *
 * Принятый код отдаётся один раз: анализатор может успеть прислать несколько кадров,
 * пока диалог закрывается, и повторный вызов перезаписал бы уже введённые позиции.
 * Отклонённый код (не QR чека) запоминается: пока он в кадре, повторно его не отдаём,
 * иначе экран засыпало бы одинаковой ошибкой на каждом кадре, а как только код убрали
 * из кадра — можно пробовать снова.
 */
@Composable
private fun CameraBarcodeScanner(
    scanner: BarcodeScanner,
    torchOn: Boolean,
    onTorchAvailable: (Boolean) -> Unit,
    onBarcode: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnTorchAvailable by rememberUpdatedState(onTorchAvailable)
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val handled = remember { AtomicBoolean(false) }
    // Код, который уже показали пользователю: держим его в кадре — не повторяем.
    val seen = remember { AtomicReference<String?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }

    AndroidView(factory = { previewView }, modifier = modifier)

    DisposableEffect(lifecycleOwner, previewView, scanner) {
        val executor = ContextCompat.getMainExecutor(context)
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { useCase ->
                useCase.setAnalyzer(executor) { proxy ->
                    // Кадр может прийти уже после закрытия диалога — состояние уже снято.
                    if (handled.get()) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    findQr(proxy, scanner) { value ->
                        when {
                            value == null -> seen.set(null)
                            value == seen.get() -> Unit
                            else -> {
                                seen.set(value)
                                // Результат отдаём в UI-поток: дальше вызывающий меняет состояние Compose.
                                previewView.post {
                                    if (currentOnBarcode(value)) handled.set(true)
                                }
                            }
                        }
                    }
                }
            }

        providerFuture.addListener({
            if (disposed) return@addListener
            val cameraProvider = runCatching { providerFuture.get() }.getOrNull()
                ?: return@addListener
            provider = cameraProvider
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            cameraProvider.unbindAll()
            val bound = runCatching {
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            }.getOrNull()
            camera = bound
            currentOnTorchAvailable(bound?.cameraInfo?.hasFlashUnit() == true)
        }, executor)

        onDispose {
            disposed = true
            analysis.clearAnalyzer()
            provider?.unbindAll()
            camera = null
        }
    }

    LaunchedEffect(torchOn, camera) {
        val bound = camera ?: return@LaunchedEffect
        if (bound.cameraInfo.hasFlashUnit()) {
            runCatching { bound.cameraControl.enableTorch(torchOn) }
        }
    }
}

/** Один кадр → ML Kit → строка QR в [onResult] (`null` — кода в кадре нет); кадр закрывается всегда. */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun findQr(proxy: ImageProxy, scanner: BarcodeScanner, onResult: (String?) -> Unit) {
    val mediaImage = proxy.image
    if (mediaImage == null) {
        proxy.close()
        onResult(null)
        return
    }
    val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
    scanner.process(image)
        .addOnSuccessListener { barcodes ->
            onResult(barcodes.firstNotNullOfOrNull { it.rawValue })
        }
        .addOnFailureListener { onResult(null) }
        .addOnCompleteListener { proxy.close() }
}

/** Фото из галереи → строка QR; `null` — на фото не нашлось кода или файл не читается. */
private suspend fun readQrFromImage(
    context: Context,
    uri: Uri,
    scanner: BarcodeScanner,
): String? = withContext(Dispatchers.IO) {
    val image = InputImage.fromFilePath(context, uri)
    suspendCancellableCoroutine { continuation ->
        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                if (continuation.isActive) {
                    continuation.resume(barcodes.firstNotNullOfOrNull { it.rawValue })
                }
            }
            .addOnFailureListener {
                if (continuation.isActive) continuation.resume(null)
            }
    }
}

/** Окно диалога: провайдер — сам `DialogLayout` или один из его родителей. */
private fun View.findDialogWindow(): Window? {
    var current: View? = this
    while (current != null) {
        if (current is DialogWindowProvider) return current.window
        current = current.parent as? View
    }
    return null
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
