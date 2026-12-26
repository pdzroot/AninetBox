package com.aninetbox.android

import android.app.Application
import com.aninetbox.android.core.AppContainer

class AninetBoxApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
