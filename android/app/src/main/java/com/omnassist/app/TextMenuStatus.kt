package com.omnassist.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

object TextMenuStatus {
    fun isProcessTextRegistered(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_PROCESS_TEXT).apply {
            type = "text/plain"
            setPackage(context.packageName)
        }
        val flags = PackageManager.MATCH_DEFAULT_ONLY
        val list = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(flags.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(intent, flags)
        }
        return list.any {
            it.activityInfo?.name == ProcessTextActivity::class.java.name
        }
    }
}
