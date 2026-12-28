package com.example

import android.app.Application
import com.example.data.AppPreferences
import com.example.data.PromptTemplateRepository
import com.example.data.SessionDatabase
import com.example.data.SessionRepository
import com.example.data.SharedFileCache
import com.example.webview.WebViewSessionManager

class SessionSwitcherApp : Application() {
    lateinit var repository: SessionRepository
        private set

    lateinit var promptTemplateRepository: PromptTemplateRepository
        private set

    lateinit var preferences: AppPreferences
        private set

    lateinit var webViewSessionManager: WebViewSessionManager
        private set

    override fun onCreate() {
        super.onCreate()
        SharedFileCache.cleanupOldFiles(this)
        val database = SessionDatabase.getInstance(this)
        repository = SessionRepository(database.sessionDao())
        promptTemplateRepository = PromptTemplateRepository(database.promptTemplateDao())
        preferences = AppPreferences(this)
        webViewSessionManager = WebViewSessionManager(this)
    }
}
