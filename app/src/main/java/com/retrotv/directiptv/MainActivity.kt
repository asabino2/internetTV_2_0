package com.retrotv.directiptv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.retrotv.directiptv.tuner.AndroidDvbDriverClient
import com.retrotv.directiptv.ui.MainScreen
import com.retrotv.directiptv.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val usbTunerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            viewModel.refreshTunerDevices()
        }
    }

    private val pickM3uLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            persistReadPermission(uri)
            val name = queryDisplayName(uri) ?: uri.lastPathSegment.orEmpty()
            viewModel.onM3uFilePicked(uri.toString(), name)
        }
    }

    private val pickXmltvLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            persistReadPermission(uri)
            val name = queryDisplayName(uri) ?: uri.lastPathSegment.orEmpty()
            viewModel.onXmltvFilePicked(uri.toString(), name)
        }
    }

    private val dvbDriverLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onDvbDriverActivityResult(result.resultCode, result.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        val usbFilter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(AndroidDvbDriverClient.ACTION_DVB_DEVICE_ATTACHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(usbTunerReceiver, usbFilter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(usbTunerReceiver, usbFilter)
        }

        setContent {
            MainScreen(
                viewModel = viewModel,
                onPickM3uFile = {
                    runCatching { pickM3uLauncher.launch(arrayOf("*/*")) }
                        .onFailure {
                            viewModel.reportFilePickerUnavailable(isM3u = true)
                        }
                },
                onPickXmltvFile = {
                    runCatching { pickXmltvLauncher.launch(arrayOf("*/*")) }
                        .onFailure {
                            viewModel.reportFilePickerUnavailable(isM3u = false)
                        }
                },
                onOpenNativeTunerSetup = {
                    val intent = viewModel.getNativeTunerSetupIntentForScan()
                    if (intent != null) {
                        runCatching { startActivity(intent) }
                    }
                },
                onLaunchDvbDriver = {
                    runCatching {
                        dvbDriverLauncher.launch(AndroidDvbDriverClient.createConnectIntent())
                    }.onFailure {
                        viewModel.onDvbDriverActivityResult(
                            RESULT_FIRST_USER,
                            Intent().putExtra("ErrorCode", "DRIVER_NOT_INSTALLED"),
                        )
                    }
                },
            )
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.releaseDvbDriverSessionOnBackground()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(usbTunerReceiver) }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (viewModel.handleRemoteKeyDown(event.keyCode)) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun persistReadPermission(uri: Uri) {
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)
                    } else null
                }
        }.getOrNull()
    }
}
