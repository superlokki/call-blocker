package com.example.callblocker

import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.example.callblocker.ui.MainScreen
import com.example.callblocker.ui.theme.CallBlockerTheme

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "CallBlocker"
    }

    private val requestRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        Log.d(TAG, "Role result: ${result.resultCode}")
        val roleManager = getSystemService(RoleManager::class.java)
        Log.d(TAG, "Role held after request: ${roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)}")
    }

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        Log.d(TAG, "Permission results: $grants")
        // Request role after permissions, regardless of result
        requestCallScreeningRole()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        Log.d(TAG, "onCreate - checking permissions and role")

        // Check if permissions are already granted
        val contactsGranted = ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        val notifGranted = ContextCompat.checkSelfPermission(
            this, android.Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

        Log.d(TAG, "Contacts permission: $contactsGranted, Notifications permission: $notifGranted")

        if (!contactsGranted || !notifGranted) {
            // Request missing permissions
            requestPermissions.launch(
                arrayOf(
                    android.Manifest.permission.READ_CONTACTS,
                    android.Manifest.permission.POST_NOTIFICATIONS
                )
            )
        } else {
            // Permissions already granted, check role directly
            requestCallScreeningRole()
        }

        setContent {
            CallBlockerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainScreen()
                }
            }
        }
    }

    private fun requestCallScreeningRole() {
        val roleManager = getSystemService(RoleManager::class.java)
        val isAvailable = roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)
        val isHeld = roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
        Log.d(TAG, "CallScreening role - available: $isAvailable, held: $isHeld")

        if (isAvailable && !isHeld) {
            val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            requestRoleLauncher.launch(intent)
        }
    }
}
