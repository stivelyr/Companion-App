package com.alva.companion

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.alva.companion.ui.CompanionApp
import com.alva.companion.ui.CompanionViewModel
import com.alva.companion.ui.theme.AlvaCompanionTheme

class MainActivity : ComponentActivity() {

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val vm = CompanionViewModel(application)
        setContent {
            AlvaCompanionTheme {
                var hasPermissions by remember {
                    mutableStateOf(blePermissionsGranted())
                }
                CompanionApp(
                    vm = vm,
                    hasPermissions = hasPermissions,
                    onRequestPermissions = {
                        permissionLauncher.launch(requiredPermissions())
                        hasPermissions = blePermissionsGranted()
                    },
                )
            }
        }
    }

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun blePermissionsGranted(): Boolean = requiredPermissions().all {
        ContextCompat.checkSelfPermission(this, it) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
}
