package dev.gabs.foreverahwatcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.gabs.foreverahwatcher.ui.ForeverAhRoot
import dev.gabs.foreverahwatcher.ui.UpdateCommand
import dev.gabs.foreverahwatcher.ui.WatchlistViewModel
import dev.gabs.foreverahwatcher.ui.theme.ForeverAhTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: WatchlistViewModel by lazy {
        val app = application as ForeverAhApp
        ViewModelProvider(this, WatchlistViewModel.factory(app.container))[WatchlistViewModel::class.java]
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        publishNotificationState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.updateCommands.collect { command ->
                    when (command) {
                        UpdateCommand.RequestInstallPermission -> openInstallPermissionSettings()
                        is UpdateCommand.InstallApk -> installApk(command.file)
                    }
                }
            }
        }
        setContent {
            ForeverAhTheme {
                ForeverAhRoot(
                    viewModel = viewModel,
                    onAllowNotifications = ::requestNotifications,
                    onOpenNotificationSettings = ::openNotificationSettings,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        publishNotificationState()
    }

    private fun publishNotificationState() {
        viewModel.setNotificationsEnabled(
            NotificationManagerCompat.from(this).areNotificationsEnabled(),
        )
    }

    private fun requestNotifications() {
        val needsRuntimePermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsRuntimePermission) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        startActivity(intent)
    }

    private fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName"),
        )
        startActivity(intent)
    }

    private fun installApk(file: java.io.File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}
