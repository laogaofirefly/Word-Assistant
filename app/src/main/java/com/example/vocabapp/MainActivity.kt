package com.example.vocabapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.vocabapp.notification.ReviewNotifier
import com.example.vocabapp.ui.VocabApp

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val openTab = intent.getStringExtra(ReviewNotifier.EXTRA_OPEN_TAB)
        intent.removeExtra(ReviewNotifier.EXTRA_OPEN_TAB)
        ReviewNotifier.ensureDailyAlarm(this)
        setContent {
            Surface(modifier = Modifier.fillMaxSize()) {
                VocabApp(viewModel = viewModel, initialTab = openTab)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.pauseMusicForBackground()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppForeground()
    }

    override fun onDestroy() {
        super.onDestroy()
        viewModel.pauseMusicForBackground()
    }
}
