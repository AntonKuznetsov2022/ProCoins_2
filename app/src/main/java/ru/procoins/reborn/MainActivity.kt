package ru.procoins.reborn

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ru.procoins.reborn.di.AppContainer
import ru.procoins.reborn.domain.model.Session
import ru.procoins.reborn.domain.model.ThemeMode
import ru.procoins.reborn.ui.LocalContainer
import ru.procoins.reborn.ui.components.findActivity
import ru.procoins.reborn.ui.navigation.AppRoot
import ru.procoins.reborn.ui.theme.ProCoinsTheme

/**
 * `FragmentActivity` (а не `ComponentActivity`) — требование `androidx.biometric`:
 * системный диалог отпечатка создаётся на `FragmentActivity`.
 */
class MainActivity : FragmentActivity() {

    private val container by lazy { (application as ProCoinsApp).container }

    /**
     * Системный масштаб шрифта не применяется: размеры текста заданы токенами `AppType`, и это
     * единственный источник истины для метрик. При `font_scale` ≠ 1 подписи разъезжаются с
     * рамками фиксированной высоты (поле 40, пункт меню 48) и суммы в колонках перестают
     * совпадать. Замена конфигурации на уровне Activity покрывает и окна меню/диалогов: они
     * создаются от её контекста, а Compose берёт `fontScale` из ресурсов.
     */
    override fun attachBaseContext(newBase: Context) {
        val config = Configuration(newBase.resources.configuration).apply { fontScale = 1f }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Системные полосы прозрачные: их цвет — это то, что рисует Compose (surface схемы).
        // Без этого `auto` оставляет платформенный скрим 0xE6FFFFFF / 0x801B1B1B под панелью
        // на 3-button навигации — чужой цвет, которого нет в схеме (`AGENTS.md` §5).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        importDebugSessionIfRequested()

        setContent {
            CompositionLocalProvider(LocalContainer provides container) {
                ThemedRoot(container)
            }
        }
    }

    /**
     * Корень темы. Схема выбирается здесь, а не в экранах: `ThemeMode` из настроек ↔
     * системный ночной режим. Смена режима в настройках применяется сразу — поток DataStore
     * перерисовывает всё дерево ниже.
     */
    @Composable
    private fun ThemedRoot(container: AppContainer) {
        val mode by produceState(initialValue = ThemeMode.DEFAULT) {
            container.sessionRepository.themeMode.collect { value = it }
        }
        val darkTheme = when (mode) {
            ThemeMode.System -> isSystemInDarkTheme()
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }
        // Иконки полос должны контрастировать с поверхностью приложения, а не с системной темой:
        // при Light в ночном Android `enableEdgeToEdge` оставил бы белые иконки на светлом фоне.
        ApplySystemBarAppearance(darkTheme)
        ProCoinsTheme(darkTheme = darkTheme) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                AppRoot()
            }
        }
    }

    @Composable
    private fun ApplySystemBarAppearance(darkTheme: Boolean) {
        val view = LocalView.current
        if (view.isInEditMode) return
        val window = (view.context.findActivity() ?: return).window
        SideEffect {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    /**
     * Замок: уход в фон запоминаем, возврат сверяет паузу с grace-периодом.
     * Системный диалог отпечатка сам вызывает `onStop`, поэтому жёсткая блокировка
     * «на каждый onStop» выбивала бы из приложения сразу после успешного входа.
     */
    override fun onStart() {
        super.onStart()
        container.appLockSession.onForeground()
    }

    override fun onStop() {
        container.appLockSession.onBackground()
        super.onStop()
    }

    /**
     * Только для debug-сборки: позволяет подставить сессию, полученную CLI-клиентом,
     * чтобы проверить синхронизацию без ввода пароля.
     *   adb shell am start -n ru.procoins.reborn/.MainActivity \
     *     --es debug_uid UID --es debug_ssid SSID --es debug_sspc SSPC --es debug_email EMAIL
     */
    private fun importDebugSessionIfRequested() {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        val uid = intent?.getStringExtra("debug_uid") ?: return
        val ssid = intent.getStringExtra("debug_ssid") ?: return
        val sspc = intent.getStringExtra("debug_sspc").orEmpty()
        val email = intent.getStringExtra("debug_email").orEmpty()

        lifecycleScope.launch {
            container.sessionRepository.saveSession(Session(uid, ssid, sspc, email))
            try {
                container.syncRepository.sync()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // debug-импорт сессии не должен ронять приложение из-за синхронизации
            }
            intent?.removeExtra("debug_uid")
        }
    }
}
