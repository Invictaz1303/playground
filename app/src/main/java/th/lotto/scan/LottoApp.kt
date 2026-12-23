package th.lotto.scan

import android.app.Application

/** Application class. Owns the single [AppContainer] (manual dependency injection, no DI framework). */
class LottoApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Shortcut for ViewModels: `getApplication<Application>().appContainer`. */
val Application.appContainer: AppContainer
    get() = (this as LottoApp).container
