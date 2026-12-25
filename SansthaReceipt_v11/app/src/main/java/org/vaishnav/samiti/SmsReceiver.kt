package org.vaishnav.samiti

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(c: Context, i: Intent) {
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(i) ?: return
        if (msgs.isEmpty()) return
        val body = msgs.joinToString("") { it.messageBody ?: "" }
        val p = Parser.parse(body) ?: return
        val ts = p.ts ?: msgs[0].timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
        val db = Db(c)
        val id = db.addFromSms(ts, p, body)

        if (id <= 0) {
            // Ye payment PhonePe notification se pehle hi aa chuki thi: transaction number jod diya
            db.mergedId?.let { mid ->
                try {
                    val had = db.get(mid)?.receiptNo?.isNotEmpty() == true
                    if (had) {
                        Auto.regen(c, db, mid)
                    } else {
                        // PhonePe me dikhi payment ki bank se pushti ho gayi (9476 khata): ab receipt banao
                        val t = Auto.makeDraft(c, db, mid)
                        Notify.credit(c, mid, p.amount, Notify.textFor(t))
                    }
                } catch (e: Exception) {
                }
            }
            return
        }
        if (p.type != "credit") return

        val t = try {
            Auto.makeDraft(c, db, id)
        } catch (e: Exception) {
            db.get(id)
        }
        Notify.credit(c, id, p.amount, Notify.textFor(t))
    }
}
