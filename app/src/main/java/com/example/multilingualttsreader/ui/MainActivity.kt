package com.example.multilingualttsreader.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle

open class MainActivity : ComponentActivity() {
    internal val readerViewModel: ReaderViewModel by viewModels { createReaderViewModelFactory() }

    internal open fun createReaderViewModelFactory(): ViewModelProvider.Factory = ReaderViewModel.Factory(applicationContext)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MultilingualTtsReaderTheme {
                val state = readerViewModel.uiState.collectAsStateWithLifecycle()
                ReaderScreen(
                    state = state.value,
                    onStopContinue = readerViewModel::toggleStopContinue,
                    onReplay = readerViewModel::replay,
                    onRateChange = readerViewModel::setRate,
                    onClearDiagnostic = readerViewModel::clearDiagnostic,
                )
            }
        }
        if (savedInstanceState == null) {
            readerViewModel.acceptIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readerViewModel.acceptIntent(intent)
    }
}
