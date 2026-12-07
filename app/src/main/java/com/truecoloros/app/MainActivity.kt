package com.truecoloros.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.truecoloros.app.ui.AodApp

class MainActivity : ComponentActivity() {
    private val viewModel: AodViewModel by lazy {
        ViewModelProvider(this)[AodViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AodApp(viewModel = viewModel)
        }
    }
}
