package com.display.signage.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.display.signage.MainActivity
import com.display.signage.SignageApplication
import com.display.signage.server.SignageServerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != "android.intent.action.QUICKBOOT_POWERON") {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as? SignageApplication
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val shouldStart = app?.repository?.getSettings()?.autoStartOnBoot ?: true
                if (shouldStart) {
                    SignageServerService.start(context.applicationContext)
                    val launchIntent = Intent(context.applicationContext, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    context.applicationContext.startActivity(launchIntent)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
