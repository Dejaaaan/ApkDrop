package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.ApkDropScreen
import com.example.ui.theme.ApkDropTheme
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        initializeMobileAdsOnce()
        setContent {
            val isAdsReady by adsInitialized.collectAsStateWithLifecycle()
            ApkDropTheme {
                ApkDropScreen(isAdsReady = isAdsReady)
            }
        }
    }

    private fun initializeMobileAdsOnce() {
        if (initStarted.compareAndSet(false, true)) {
            val appContext = applicationContext
            adsInitScope.launch {
                runCatching {
                    MobileAds.initialize(appContext) {
                        adsInitialized.value = true
                    }
                }.onFailure {
                    initStarted.set(false)
                }
            }
        }
    }

    companion object {
        private val adsInitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val initStarted = AtomicBoolean(false)
        private val adsInitialized = MutableStateFlow(false)
    }
}
