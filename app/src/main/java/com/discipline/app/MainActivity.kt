package com.discipline.app

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.discipline.app.data.Keys
import com.discipline.app.data.store
import com.discipline.app.timer.TimerEngine
import com.discipline.app.ui.DisciplineRoot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)
    private var route by mutableStateOf<String?>(null)
    private var lockEnabled = false
    private var prompting = false
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // Use the fastest refresh rate the screen offers (120 Hz on Phone (2a)).
        display?.let { d ->
            val mode = d.mode
            d.supportedModes.filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
                .maxByOrNull { it.refreshRate }
                ?.let { best -> window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId } }
        }
        // Read once before drawing, so locked content never flashes up.
        lockEnabled = runBlocking { store.data.first()[Keys.appLock] == true }
        locked = lockEnabled
        if (savedInstanceState == null) route = intent?.data?.host
        lifecycleScope.launch {
            store.data.collect {
                lockEnabled = it[Keys.appLock] == true
                if (lockEnabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        if (Build.VERSION.SDK_INT >= 33 && savedInstanceState == null) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent { DisciplineRoot(locked, { authenticate() }, route, { route = null }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route = intent.data?.host
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { TimerEngine.finishIfDue(applicationContext) }
        if (locked) authenticate()
    }

    override fun onStop() {
        super.onStop()
        if (lockEnabled && !isChangingConfigurations && !prompting) locked = true
    }

    private fun authenticate() {
        if (prompting) return
        // If the phone has no screen lock any more, do not trap the user out of their own data.
        if (BiometricManager.from(this).canAuthenticate(AUTHENTICATORS) != BiometricManager.BIOMETRIC_SUCCESS) {
            locked = false
            return
        }
        prompting = true
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                prompting = false
                locked = false
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                prompting = false
            }
        }).authenticate(
            BiometricPrompt.PromptInfo.Builder().setTitle("Unlock DISCIPLINE").setAllowedAuthenticators(AUTHENTICATORS).build()
        )
    }
}
