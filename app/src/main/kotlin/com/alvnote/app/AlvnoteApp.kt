package com.alvnote.app

import android.app.Application
import com.alvnote.app.di.AppContainer

class AlvnoteApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
