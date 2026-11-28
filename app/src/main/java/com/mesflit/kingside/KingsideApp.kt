package com.mesflit.kingside

import android.app.Application
import com.mesflit.kingside.data.Repository

class KingsideApp : Application() {
    lateinit var repo: Repository
        private set

    override fun onCreate() {
        super.onCreate()
        repo = Repository(this)
    }
}
