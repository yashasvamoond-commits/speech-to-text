package com.vanilegal.app

import android.app.Application
import com.vanilegal.app.di.AppContainer

class VaniLegalApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
