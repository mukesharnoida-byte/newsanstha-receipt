package org.vaishnav.samiti

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream

object Auto {

    fun saveJpg(ctx: Context, bmp: Bitmap, no: String): File {
        val dir = File(ctx.filesDir, "receipts").apply { mkdirs() }
        val f = File(dir, "Receipt_" + no.replace("/", "_") + ".jpg")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return f
    }

    /** Entry ke hisaab se (SMS / PhonePe / chek) receipt ki image. */
    fun render(ctx: Context, t: Txn, no: String, name: String, mobile: String, addr: String, post: String): Bitmap =
        Receipt.render(
            ctx, no, U.date(t.ts), name, mobile, addr, t.amount, t.ref, post,
            Cfg.payMode(t), Cfg.refLabel(t)
        )

    /**
     * Credit aate hi: receipt number (00051 se) + pad + transaction number bhar kar
     * JPG apne aap bana deta hai. Naam, mobile, pata baad me bhare jaate hain.
     *
     * Agar usi raashi ka koi chek pehle se pending hai, to ye wahi chek clear hua maana jata hai:
     * nayi receipt nahi banti, chek wali receipt isi entry se jud jati hai.
     */
    fun makeDraft(ctx: Context, db: Db, id: Long): Txn? {
        val t = db.get(id) ?: return null
        if (t.type != "credit" || t.receiptNo.isNotEmpty()) return t
        if (t.ts <= Cfg.openingTs(db)) return t   // opening balance wali entry

        val chq = db.pendingCheque(t.amount)
        if (chq != null) {
            db.finalizeReceipt(id, chq.receiptNo, chq.name, chq.mobile, chq.address, chq.post, chq.jpg)
            db.set(id, "mode" to "cheque_cleared", "note" to "चेक नं. ${chq.ref} क्लियर हुआ")
            db.set(chq.id, "type" to "cheque_done")
            return db.get(id)
        }

        val no = Cfg.nextReceiptNo(db)
        val post = Posts.options(t.amount)[0]
        val bmp = render(ctx, t, no, "", "", "", post)
        val f = saveJpg(ctx, bmp, no)
        db.finalizeReceipt(id, no, "", "", "", post, f.path)
        return db.get(id)
    }

    /** Receipt ban chuki ho aur baad me transaction number mil jaye to image dobara banana. */
    fun regen(ctx: Context, db: Db, id: Long) {
        val t = db.get(id) ?: return
        if (t.receiptNo.isEmpty() || t.name.isEmpty()) return
        val f = saveJpg(ctx, render(ctx, t, t.receiptNo, t.name, t.mobile, t.address, t.post), t.receiptNo)
        db.set(id, "jpg" to f.path)
    }
}
