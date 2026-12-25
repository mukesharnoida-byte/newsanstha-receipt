package org.vaishnav.samiti

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/** Letterhead jaisi light-theme receipt ki image (JPG ke liye Bitmap) banata hai. */
object Receipt {

    private const val W = 1080
    private const val MAXH = 1800

    private fun tp(size: Float, color: Int, bold: Boolean = false) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    private fun draw(
        c: Canvas, s: String, x: Float, y: Float, w: Int, p: TextPaint,
        al: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): Int {
        val l = StaticLayout.Builder.obtain(s, 0, s.length, p, w)
            .setAlignment(al).setLineSpacing(0f, 1.15f).build()
        c.save(); c.translate(x, y); l.draw(c); c.restore()
        return l.height
    }

    fun render(
        ctx: Context, no: String, date: String, name: String, mobile: String,
        addr: String, amount: Double, ref: String, post: String,
        payMode: String = "बैंक खाता / UPI", refLabel: String = "ट्रांजैक्शन नं."
    ): Bitmap {
        val big = Bitmap.createBitmap(W, MAXH, Bitmap.Config.ARGB_8888)
        val c = Canvas(big)
        c.drawColor(Color.WHITE)

        // Logo
        U.asset(ctx, "logo.png")?.let {
            val lw = 230
            val lh = (it.height * (lw.toFloat() / it.width)).toInt()
            c.drawBitmap(Bitmap.createScaledBitmap(it, lw, lh, true), 40f, 60f, null)
        }

        // Sanstha ka naam
        val red = 0xFFC62828.toInt()
        var y = 55f
        y += draw(
            c, "श्री वैष्णव ब्राह्मण (च.स.) जन जागरण समिति (रजि)\nभारत (राष्ट्रीय संगठन)",
            290f, y, 740, tp(44f, red, true), Layout.Alignment.ALIGN_CENTER
        )
        y += 10f

        // Teen karyalay ke pate
        val addrs = listOf(
            "रजिस्ट्रेशन कार्यालय : ई-23 आदर्श नगर, अर्जुन नगर आगरा (उ.प्र.) 282001 | 7599166555" to 0xFF0097A7.toInt(),
            "प्रमुख कार्यालय: सी-12 तिरुपति नगर, हिण्डौन सिटी, करौली (राज.) 322230 | 9413146277" to 0xFF2E7D32.toInt(),
            "संचालित कार्यालय: हाउस नं० 12/433 दिल्ली सहारनपुर रोड बड़ौत, बागपत (उ.प्र.) 250611 | 7409947802" to 0xFFEF6C00.toInt()
        )
        for ((t, col) in addrs) {
            y += draw(c, t, 290f, y, 760, tp(22f, col)) + 4f
        }
        if (y < 300f) y = 300f
        y += 14f

        val line = Paint().apply { color = 0xFF90CAF9.toInt(); strokeWidth = 3f }
        c.drawLine(40f, y, W - 40f, y, line)
        y += 30f

        // Title
        y += draw(
            c, "सदस्यता शुल्क रसीद", 40f, y, W - 80, tp(44f, Color.BLACK, true),
            Layout.Alignment.ALIGN_CENTER
        )
        y += 24f

        // Receipt no / date
        val hp = tp(30f, 0xFF1A237E.toInt(), true)
        draw(c, "रसीद क्रमांक : $no", 60f, y, 560, hp)
        y += draw(c, "दिनांक : $date", 640f, y, 380, hp, Layout.Alignment.ALIGN_OPPOSITE) + 26f

        // Fields
        val rows = listOf(
            "नाम" to name,
            "मोबाइल नं." to mobile,
            "पता" to addr,
            "पद / श्रेणी" to post,
            "राशि" to "₹ ${U.money(amount)}/-",
            "भुगतान माध्यम" to payMode,
            refLabel to ref.ifEmpty { "-" }
        )
        val lp = tp(30f, 0xFF424242.toInt(), true)
        val vp = tp(32f, Color.BLACK)
        val sep = Paint().apply { color = 0xFFE0E0E0.toInt(); strokeWidth = 2f }
        for ((k, v) in rows) {
            val h1 = draw(c, k, 60f, y, 300, lp)
            val vv = if (k == "राशि") tp(38f, 0xFF2E7D32.toInt(), true) else vp
            val h2 = draw(c, v.ifBlank { "______________________________" }, 370f, y, 650, vv)
            y += maxOf(h1, h2) + 14f
            c.drawLine(60f, y, W - 60f, y, sep)
            y += 14f
        }

        y += 16f
        y += draw(
            c,
            "संगठन के प्रति आपके सहयोग के लिए हार्दिक आभार। आपका आर्थिक सहयोग समाजहित के कार्यों को नई दिशा एवं गति प्रदान करेगा।",
            60f, y, W - 120, tp(26f, 0xFF424242.toInt())
        )
        y += 40f

        // Signature
        U.asset(ctx, "sign.png")?.let {
            val sw = 300
            val sh = (it.height * (sw.toFloat() / it.width)).toInt().coerceIn(40, 140)
            c.drawBitmap(Bitmap.createScaledBitmap(it, sw, sh, true), 660f, y, null)
            y += sh + 6f
        } ?: run { y += 90f }

        val sp = tp(30f, Color.BLACK, true)
        y += draw(
            c,
            "ओमपाल स्वामी गाजियाबाद\nराष्ट्रीय महासचिव\nश्री वैष्णव ब्राह्मण (च.स.) जन जागरण समिति (रजि)\n7053003454",
            520f, y, 520, sp
        )
        draw(c, "यह रसीद बैंक / UPI से प्राप्त राशि की है।", 60f, y - 60f, 430, tp(22f, 0xFF757575.toInt()))
        y += 40f

        val h = y.toInt().coerceIn(1100, MAXH)
        val out = Bitmap.createBitmap(big, 0, 0, W, h)
        val oc = Canvas(out)
        val border = Paint().apply {
            color = 0xFFFF9933.toInt(); style = Paint.Style.STROKE; strokeWidth = 6f
        }
        oc.drawRect(16f, 16f, W - 16f, h - 16f, border)
        return out
    }
}
