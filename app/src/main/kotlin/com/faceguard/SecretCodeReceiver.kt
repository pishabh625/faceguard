package com.faceguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Dialing *#*#<code>#*#* in the phone app opens the real FaceGuard screen; the code is set in Settings. */
class SecretCodeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.data?.host != Prefs.code(c)) return // any other *#*# code is not ours
        c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
