package com.yuhaofe.gammathemehub

import android.app.Application
import com.yuhaofe.gammathemehub.state.ThemeHubStore

class GammaThemeHubApp : Application() {
    val store: ThemeHubStore by lazy { ThemeHubStore(this) }

    override fun onCreate() {
        super.onCreate()
        store.initIfNeeded()
    }
}
