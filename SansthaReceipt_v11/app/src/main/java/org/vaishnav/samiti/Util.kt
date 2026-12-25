package org.vaishnav.samiti

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object U {
    fun date(ts: Long): String = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(ts))

    fun money(d: Double): String =
        if (d % 1.0 == 0.0) String.format(Locale.US, "%,d", d.toLong())
        else String.format(Locale.US, "%,.2f", d)

    fun asset(ctx: Context, name: String): Bitmap? = try {
        ctx.assets.open(name).use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
    }

    fun uri(ctx: Context, f: File): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    /** WhatsApp me file bhejna. mobile diya ho to seedha usi ki chat khulti hai. */
    fun sendWhatsApp(ctx: Context, f: File, mime: String, mobile: String?, text: String?) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri(ctx, f))
            if (text != null) putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (!mobile.isNullOrBlank()) {
            val digits = mobile.filter { it.isDigit() }.takeLast(10)
            i.putExtra("jid", "91$digits@s.whatsapp.net")
        }
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                i.setPackage(pkg)
                ctx.startActivity(i)
                return
            } catch (e: Exception) {
            }
        }
        i.setPackage(null)
        i.removeExtra("jid")
        ctx.startActivity(Intent.createChooser(i, "भेजें"))
    }

    /** Koi bhi app chunkar file bhejna (Excel/PDF ke liye). */
    fun share(ctx: Context, f: File, mime: String) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri(ctx, f))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "भेजें"))
    }

    fun toast(ctx: Context, s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
}
