package com.vanilegal.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.vanilegal.app.service.LegalDictationAccessibilityService
import com.vanilegal.app.ui.MainViewModel
import com.vanilegal.app.ui.VaniLegalApp
import com.vanilegal.app.ui.theme.VaniLegalTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissions()
    }

    private val overlaySettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissions()
    }

    private val accessibilitySettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.refreshPermissions()
        setContent {
            VaniLegalTheme {
                VaniLegalApp(
                    viewModel = viewModel,
                    onRequestOverlay = ::openOverlaySettings,
                    onRequestMicrophone = ::requestRuntimePermissions,
                    onRequestAccessibility = ::openAccessibilitySettings,
                    onRequestNotifications = ::requestRuntimePermissions,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    private fun requestRuntimePermissions() {
        val permissions = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }

    private fun openOverlaySettings() {
        val direct = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        try {
            overlaySettingsLauncher.launch(direct)
        } catch (_: ActivityNotFoundException) {
            runCatching {
                overlaySettingsLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }.onFailure {
                Toast.makeText(this, R.string.service_start_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun openAccessibilitySettings() {
        val serviceComponent = ComponentName(
            this,
            LegalDictationAccessibilityService::class.java,
        ).flattenToString()

        // Prefer the service-specific details screen where the platform provides it.
        // The action is hidden from the public SDK, so use its stable string value and
        // always keep fallbacks for OEM Settings implementations such as Lenovo's.
        val directDetails = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").apply {
            putExtra(Intent.EXTRA_COMPONENT_NAME, serviceComponent)
        }

        // AOSP Settings understands these fragment arguments even on versions that do
        // not expose the details action; other OEMs safely ignore the unknown extras.
        val highlightedList = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            val arguments = Bundle().apply {
                putString(":settings:fragment_args_key", serviceComponent)
            }
            putExtra(":settings:fragment_args_key", serviceComponent)
            putExtra(":settings:show_fragment_args", arguments)
        }

        val candidates = listOf(
            directDetails,
            highlightedList,
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )

        for (intent in candidates) {
            try {
                accessibilitySettingsLauncher.launch(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try the next, less specific Settings screen.
            } catch (_: SecurityException) {
                // Some OEM firmware rejects hidden/detail intents.
            }
        }

        Toast.makeText(
            this,
            R.string.accessibility_settings_unavailable,
            Toast.LENGTH_LONG,
        ).show()
    }
}
