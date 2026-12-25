package org.vaishnav.samiti

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object Notify {
    fun credit(c: Context, id: Long, amount: Double, text: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel("credit", "जमा राशि", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val open = Intent(c, MainActivity::class.java).apply {
            putExtra("txn", id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pi = PendingIntent.getActivity(
            c, id.toInt(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        val b = Notification.Builder(c)
        if (Build.VERSION.SDK_INT >= 26) b.setChannelId("credit")
        b.setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("₹${U.money(amount)} जमा हुए")
            .setContentText(text)
            .setContentIntent(pi)
            .setAutoCancel(true)
        nm.notify(id.toInt(), b.build())
    }

    /** Draft ban jane ke baad notification ka text. */
    fun textFor(t: Txn?): String = when {
        t == null -> "रसीद बनाने के लिए यहाँ दबाएँ"
        t.mode == "cheque_cleared" -> "चेक क्लियर हुआ। रसीद ${t.receiptNo} पहले ही बन चुकी है"
        t.receiptNo.isNotEmpty() -> "रसीद ${t.receiptNo} बन गई। नाम/मोबाइल/पता भरकर भेजें"
        else -> "रसीद बनाने के लिए यहाँ दबाएँ"
    }
}
