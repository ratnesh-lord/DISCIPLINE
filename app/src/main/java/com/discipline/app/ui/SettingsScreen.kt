package com.discipline.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewModelScope
import com.discipline.app.AUTHENTICATORS
import com.discipline.app.data.*
import com.discipline.app.timer.Reminders
import com.discipline.app.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(data: AppData, vm: MainViewModel, back: () -> Unit) {
    val context = LocalContext.current
    var message by remember { mutableStateOf("") }
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }

    fun io(success: String, block: suspend () -> Unit) {
        vm.viewModelScope.launch {
            message = try {
                withContext(Dispatchers.IO) { block() }
                success
            } catch (e: Exception) {
                "That did not work: ${e.message}"
            }
        }
    }

    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) io("Backup saved.") { Backup.write(context, uri, Backup.toJson(vm.repo.now())) }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) io("Progress exported.") { Backup.write(context, uri, Backup.toCsv(vm.repo.now())) }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreFrom = it }

    Screen("SETTINGS", back) {
        Panel(title = "Privacy") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("App lock (fingerprint, face or PIN)", Modifier.weight(1f))
                Switch(data.settings.appLock, { on ->
                    val can = BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
                    if (on && !can) message = "Set a screen lock on your phone first."
                    else vm.act { edit { it[Keys.appLock] = on } }
                })
            }
            Text("The lock also blocks screenshots. Home-screen widgets stay visible, so add only those you are happy to show.", color = Grey)
            Text("This app has no internet permission, no accounts, no ads and no tracking.", color = Grey)
        }
        Panel(title = "Your data") {
            PrimaryButton("Back up to a file") { backup.launch("discipline-backup.json") }
            SecondaryButton("Restore from a backup") { pick.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
            SecondaryButton("Export progress (CSV)") { export.launch("discipline-progress.csv") }
            Text("Backup files are not encrypted, and they include your journal. Keep them somewhere private.", color = Grey)
            if (message.isNotEmpty()) Text(message)
        }
        Panel(title = "Notifications on Nothing OS") {
            Text("If reminders arrive late, allow notifications and set Battery to Unrestricted for this app.", color = Grey)
            SecondaryButton("Notification settings") {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
            SecondaryButton("App and battery settings") {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            }
        }
    }

    restoreFrom?.let { uri ->
        Confirm("Replace all data?", "Everything in the app now is replaced by the backup.", "Restore", {
            io("Backup restored.") {
                Backup.restore(context.applicationContext, Backup.read(context, uri))
                Reminders.scheduleAll(context.applicationContext)
                Widgets.updateAll(context.applicationContext)
            }
        }) { restoreFrom = null }
    }
}
