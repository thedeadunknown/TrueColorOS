package com.truecoloros.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.truecoloros.app.ui.AodApp
import com.truecoloros.app.update.UpdateNotifier
import com.truecoloros.app.update.UpdateScheduler

class MainActivity : ComponentActivity() {
    private val viewModel: AodViewModel by lazy {
        ViewModelProvider(this)[AodViewModel::class.java]
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onNotificationPermissionResult(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        viewModel.requestNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setContent {
            AodApp(viewModel = viewModel)
        }
        UpdateScheduler.schedule(this)
        handleUpdateIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUpdateIntent(intent)
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATE, false) != true) return
        intent.removeExtra(UpdateNotifier.EXTRA_OPEN_UPDATE)
        viewModel.openUpdateFromNotification()
    }

    override fun onResume() {
        super.onResume()
        // The pairing helper can connect and the updater can finish while the app is in the
        // background (or while the system installer/permission screen is in front).
        viewModel.onAppResume()
    }
}
