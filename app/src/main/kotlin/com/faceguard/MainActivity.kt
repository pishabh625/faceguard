package com.faceguard

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.faceguard.ui.FaceGuardTheme
import com.faceguard.ui.SettingsScreen

/** The real FaceGuard screen. Reached only through the secret code; never left behind in Recents. */
class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        // Registered-face data is on screen: block screenshots and make any Recents thumbnail blank. Debug builds stay capturable.
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        enableEdgeToEdge()
        setContent { FaceGuardTheme { SettingsScreen(onBack = ::finishAndRemoveTask) } }
    }

    // Home or Recents pressed: close and forget this screen so it can never be found in Recents. Reopen with the code.
    override fun onUserLeaveHint() {
        finishAndRemoveTask()
    }
}
