package org.vaishnav.samiti

import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** PhonePe me aaye "paise mile" wale notification ko padhta hai. */
class NotifListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            val pkg = sbn.packageName
            val isWa = pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b"
            if (!isWa && !pkg.startsWith("com.phonepe")) return
            // Personal account ke UPI se receipt na bane: ye tabhi chalta hai jab app me chalu kiya ho
            if (!Db(this).prefs.getBoolean("pp_on", true)) return
            val ex = sbn.notification.extras
            val title = ex.getCharSequence("android.title")?.toString() ?: ""
            val big = ex.getCharSequence("android.bigText")?.toString()
            val text = big ?: ex.getCharSequence("android.text")?.toString() ?: ""
            val full = (title + "\n" + text).trim()
            if (full.isEmpty()) return

            // WhatsApp ke normal chat notification ko chhod kar sirf "X sent you ₹100" wala payment notification
            val p = if (isWa) PP.parseWhatsApp(full) else PP.parse(full)
            if (!isWa || p != null) PP.remember(this, (if (isWa) "[WhatsApp] " else "") + full, p)
            if (p == null) return

            val db = Db(this)
            val id = db.addPhonePe(sbn.postTime, p.amount, p.name, full)
            if (id > 0) {
                // Bank SMS ki tarah: receipt number + image apne aap. Naam/mobile/pata notification dabakar.
                val t = try {
                    Auto.makeDraft(this, db, id)
                } catch (e: Exception) {
                    db.get(id)
                }
                val who = if (p.name.isNotEmpty()) " (${p.name})" else ""
                Notify.credit(this, id, p.amount, "PhonePe पर मिले$who। " + Notify.textFor(t))
            } else {
                db.mergedId?.let { Auto.regen(this, db, it) }
            }
        } catch (e: Exception) {
        }
    }
}

object PP {
    data class R(val amount: Double, val name: String)

    private val amtRe = Regex("(?:₹|Rs\\.?|INR)\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)", RegexOption.IGNORE_CASE)
    private val fromRe = Regex(
        "(?:from|by)\\s+([^,.\\n]{2,40}?)(?=\\s+(?:via|using|on|is|has|for|in)\\b|\\s*[,.\\n]|\\s*$)",
        RegexOption.IGNORE_CASE
    )
    private val paidYouRe = Regex("^\\s*([^,.\\n]{2,40}?)\\s+(?:paid|sent)\\s+you", RegexOption.IGNORE_CASE)

    private val waRe = Regex(
        "^\\s*([^\\n:]{2,40}?)\\s+sent you\\s*(?:₹|Rs\\.?)\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )

    /** WhatsApp Pay: "Ramesh sent you ₹100". Chat message jaisa kuch bhi aur ho to nahi liya jata. */
    fun parseWhatsApp(full: String): R? {
        val m = waRe.find(full) ?: return null
        val amount = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: return null
        if (amount <= 0) return null
        return R(amount, m.groupValues[1].trim())
    }

    /** Sirf "paise mile" wale notification. Bheje gaye, fail, request, refund waghera chhod diye jaate hain. */
    fun parse(full: String): R? {
        val low = full.lowercase()
        val credit = listOf("received", "credited", "paid you", "sent you", "प्राप्त", "मिले").any { low.contains(it) }
        if (!credit) return null
        val skip = listOf("paid to", "sent to", "debited", "failed", "declined", "request", "refund", "pending", "reminder")
        if (skip.any { low.contains(it) }) return null
        val amount = amtRe.find(full)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: return null
        if (amount <= 0) return null
        val name = (fromRe.find(full)?.groupValues?.get(1) ?: paidYouRe.find(full)?.groupValues?.get(1) ?: "").trim()
        return R(amount, name)
    }

    /** Aakhri 5 PhonePe notification yaad rakhta hai, taaki "PhonePe जाँच" me dikha sake. */
    fun remember(c: Context, text: String, r: R?) {
        val sp = c.getSharedPreferences("pp", Context.MODE_PRIVATE)
        val old = (sp.getString("last", "") ?: "").split("\u0001").filter { it.isNotEmpty() }
        val line = text.replace("\n", " | ") +
            (if (r != null) "\n=> पढ़ा: ₹${r.amount}, नाम: ${r.name.ifEmpty { "-" }}" else "\n=> जमा नहीं माना गया")
        val all = (listOf(line) + old).take(5)
        sp.edit().putString("last", all.joinToString("\u0001")).apply()
    }
}
