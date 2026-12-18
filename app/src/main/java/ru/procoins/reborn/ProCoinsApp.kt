package ru.procoins.reborn

import android.app.Application
import android.os.StrictMode
import androidx.camera.lifecycle.ProcessCameraProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ru.procoins.reborn.di.AppContainer

class ProCoinsApp : Application() {

    lateinit var container: AppContainer
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        installDebugStrictMode()
        super.onCreate()
        container = AppContainer(this)

        // Только лёгкое чтение настроек — никаких запросов к Room в onCreate.
        scope.launch {
            val hasSession = container.sessionRepository.currentSession() != null
            if (hasSession && container.sessionRepository.autoSync.first()) {
                container.autoSyncScheduler.setEnabled(true)
            }
        }

        warmUpCamera()
    }

    /**
     * Прогрев CameraX. Первый `ProcessCameraProvider.getInstance` поднимает камерный стек и
     * занимает главный поток на десятки миллисекунд; если сделать это в момент открытия
     * сканера, кадры диалога рвутся ровно тогда, когда пользователь ждёт превью. Здесь
     * инициализация стартует в фоне вместе с приложением, и к первому сканированию провайдер
     * уже готов. Права на камеру для получения провайдера не нужны — их спрашивает диалог.
     */
    private fun warmUpCamera() {
        scope.launch {
            try {
                ProcessCameraProvider.getInstance(this@ProCoinsApp)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Прогрев не критичен: без него диалог поднимет камеру сам и покажет ошибку.
            }
        }
    }

    /**
     * Диагностический гейт debug-сборки — аналог `allWarningsAsErrors` для потока: случайное
     * чтение/запись на диск, сеть или медленный вызов на главном потоке попадают в logcat
     * во время ручного прогона (§2), а не тихо проедают кадр. Политика ставится до
     * `super.onCreate()` и инициализации контейнера, чтобы поймать и сам старт.
     *
     * Release не затрагивается: вся политика — под `BuildConfig.DEBUG`, поэтому §8
     * («проект не пишет в Logcat») остаётся в силе — это платформенный диагност, а не
     * логирование приложения.
     */
    private fun installDebugStrictMode() {
        if (!BuildConfig.DEBUG) return
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build(),
        )
    }
}
