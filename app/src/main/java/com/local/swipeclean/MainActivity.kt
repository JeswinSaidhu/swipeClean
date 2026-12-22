package com.local.swipeclean

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.local.swipeclean.domain.model.FileEntry
import com.local.swipeclean.shizuku.ShizukuConnectionManager
import com.local.swipeclean.shizuku.ShizukuStatus
import com.local.swipeclean.ui.navigation.SwipeCleanNavHost
import com.local.swipeclean.ui.theme.SwipeCleanTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val appContainer
        get() = (application as SwipeCleanApp).container

    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appContainer.shizukuManager.startObserving()

        setContent {
            val themeMode by appContainer.themePreferences.themeMode.collectAsStateWithLifecycle()

            SwipeCleanTheme(themeMode = themeMode) {
                SwipeCleanNavHost(
                    container = appContainer,
                    themeMode = themeMode,
                    resumeTick = resumeTick.intValue,
                    onCycleTheme = { appContainer.themePreferences.cycleThemeMode() },
                    onRequestAllFilesAccess = ::openAllFilesAccessSettings,
                    onShizukuAction = ::handleShizukuAction,
                    onOpenExternal = ::openFileExternally
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appContainer.shizukuManager.refreshStatus()
        // Automatically purge temp copies streamed from Shizuku once user returns
        appContainer.tempFileOpener.purgeTempFiles(maxAgeMs = 2 * 60_000L)
        resumeTick.intValue++
    }

    override fun onDestroy() {
        if (isFinishing) {
            appContainer.shizukuManager.stopObserving()
            appContainer.tempFileOpener.purgeTempFiles(maxAgeMs = 0L)
        }
        super.onDestroy()
    }

    private fun openAllFilesAccessSettings() {
        val packageIntent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(packageIntent)
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    private fun handleShizukuAction(status: ShizukuStatus) {
        when (status) {
            ShizukuStatus.PERMISSION_REQUIRED -> {
                appContainer.shizukuManager.requestPermission()
            }
            ShizukuStatus.CONNECTED -> {
                Toast.makeText(this, "Shizuku service is connected.", Toast.LENGTH_SHORT).show()
            }
            ShizukuStatus.BINDING -> {
                appContainer.shizukuManager.refreshStatus()
            }
            ShizukuStatus.DISCONNECTED -> {
                appContainer.shizukuManager.refreshStatus()
                appContainer.shizukuManager.triggerBind()
                if (appContainer.shizukuManager.status.value != ShizukuStatus.CONNECTED &&
                    appContainer.shizukuManager.status.value != ShizukuStatus.BINDING
                ) {
                    launchShizukuApp()
                }
            }
            ShizukuStatus.NOT_RUNNING -> {
                launchShizukuApp()
            }
            ShizukuStatus.NOT_INSTALLED -> {
                Toast.makeText(
                    this,
                    "Install and start Shizuku to access Android/data and Android/obb.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun launchShizukuApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(
            ShizukuConnectionManager.SHIZUKU_PACKAGE
        )
        if (launchIntent != null) {
            startActivity(launchIntent)
        } else {
            Toast.makeText(
                this,
                "Shizuku app is not installed on this device.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openFileExternally(entry: FileEntry) {
        lifecycleScope.launch {
            val intentResult = appContainer.tempFileOpener.createViewIntent(entry)
            intentResult.fold(
                onSuccess = { intent ->
                    try {
                        startActivity(Intent.createChooser(intent, "Open ${entry.name}"))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(
                            this@MainActivity,
                            "No installed app can open .${entry.extension} files.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onFailure = { err ->
                    Toast.makeText(
                        this@MainActivity,
                        err.message ?: "Unable to open file.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    }
}
