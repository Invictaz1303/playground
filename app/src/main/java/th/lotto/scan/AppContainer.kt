package th.lotto.scan

import android.content.Context
import th.lotto.core.RandomPicker
import th.lotto.scan.data.DataStoreUserPrefs
import th.lotto.scan.data.DefaultLotteryRepository
import th.lotto.scan.data.LotteryRepository
import th.lotto.scan.data.UserPrefs
import th.lotto.scan.ocr.MlKitTextScanner
import th.lotto.scan.ocr.TextScanner

/**
 * App-wide singletons, created lazily. FINAL: screens/ViewModels depend only on the interface types
 * exposed here, never on the concrete classes.
 */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    /** Draw results (network + JSON file cache in filesDir/draws). */
    val repository: LotteryRepository by lazy {
        DefaultLotteryRepository(cacheDir = java.io.File(appContext.filesDir, "draws"))
    }

    /** On-device OCR (ML Kit bundled Latin text recognizer). */
    val textScanner: TextScanner by lazy { MlKitTextScanner(appContext) }

    /** Small persisted user settings (DataStore). */
    val userPrefs: UserPrefs by lazy { DataStoreUserPrefs(appContext) }

    /** SecureRandom-backed number generator. */
    val randomPicker: RandomPicker by lazy { RandomPicker() }
}
