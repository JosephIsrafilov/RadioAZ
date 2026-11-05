package az.radio.app

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Radio.appContext = this
    }
}
