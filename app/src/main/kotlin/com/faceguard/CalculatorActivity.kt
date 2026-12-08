package com.faceguard

import android.app.ActivityManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.faceguard.ui.CalculatorScreen
import com.faceguard.ui.FaceGuardTheme

/** The launcher entry: a working calculator. The secret code from Settings opens the real screen. */
class CalculatorActivity : ComponentActivity() {
    private val vm: CalcViewModel by viewModels()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        enableEdgeToEdge()
        setContent {
            FaceGuardTheme {
                CalculatorScreen(vm, secret = Prefs.code(this)) {
                    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Follows the "Hide calculator from recent apps" setting; applied to this task each time it comes forward.
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        am.appTasks.firstOrNull { it.taskInfo.taskId == taskId }?.setExcludeFromRecents(Prefs.hideCalculator(this))
    }
}
