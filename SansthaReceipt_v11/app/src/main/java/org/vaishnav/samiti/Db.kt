package org.vaishnav.samiti

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * type: credit | debit | cheque (chek mila, abhi khate me nahi) | cheque_done (chek clear ho chuka)
 * mode: sms | phonepe | phonepe_sms | cheque | cheque_cleared
 */
data class Txn(
    val id: Long,
    val ts: Long,
    val type: String,
    val amount: Double,
    val ref: String,
    val sms: String,
    val note: String,
    val receiptNo: String,
    val name: String,
    val mobile: String,
    val address: String,
    val post: String,
    val jpg: String,
    val bal: Double,
    val mode: String
)

class Db(ctx: Context) : SQLiteOpenHelper(ctx, "samiti.db", null, 3) {

    /** Chhoti settings (naya prarambhik shesh waghera). */
    val prefs: android.content.SharedPreferences = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    /** Pichhli addFromSms / addPhonePe call me kisi purani entry me judi ho to uski id. */
    var mergedId: Long? = null

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL(
            "CREATE TABLE txn(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, type TEXT, " +
                "amount REAL, ref TEXT, sms TEXT, note TEXT, receipt_no TEXT, name TEXT, " +
                "mobile TEXT, address TEXT, post TEXT, jpg TEXT, bal REAL DEFAULT 0, mode TEXT DEFAULT 'sms')"
        )
    }

    override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {
        if (o < 2) d.execSQL("ALTER TABLE txn ADD COLUMN bal REAL DEFAULT 0")
        if (o < 3) d.execSQL("ALTER TABLE txn ADD COLUMN mode TEXT DEFAULT 'sms'")
    }

    private fun map(c: Cursor) = Txn(
        c.getLong(0), c.getLong(1), c.getString(2) ?: "", c.getDouble(3),
        c.getString(4) ?: "", c.getString(5) ?: "", c.getString(6) ?: "",
        c.getString(7) ?: "", c.getString(8) ?: "", c.getString(9) ?: "",
        c.getString(10) ?: "", c.getString(11) ?: "", c.getString(12) ?: "",
        c.getDouble(13), c.getString(14) ?: "sms"
    )

    private val cols = "id,ts,type,amount,ref,sms,note,receipt_no,name,mobile,address,post,jpg,bal,mode"

    fun insert(
        ts: Long, type: String, amount: Double, ref: String, sms: String, note: String,
        bal: Double = 0.0, mode: String = "sms"
    ): Long {
        val cv = ContentValues().apply {
            put("ts", ts); put("type", type); put("amount", amount); put("ref", ref)
            put("sms", sms); put("note", note); put("receipt_no", ""); put("name", "")
            put("mobile", ""); put("address", ""); put("post", ""); put("jpg", ""); put("bal", bal)
            put("mode", mode)
        }
        return writableDatabase.insert("txn", null, cv)
    }

    /** Kisi ek entry ke kuch columns badalna. */
    fun set(id: Long, vararg kv: Pair<String, Any>) {
        val cv = ContentValues()
        for ((k, v) in kv) {
            when (v) {
                is String -> cv.put(k, v)
                is Double -> cv.put(k, v)
                is Long -> cv.put(k, v)
                is Int -> cv.put(k, v)
            }
        }
        writableDatabase.update("txn", cv, "id=?", arrayOf(id.toString()))
    }

    private fun one(sql: String, args: Array<String>): Txn? {
        readableDatabase.rawQuery(sql, args).use {
            return if (it.moveToFirst()) map(it) else null
        }
    }

    private val WINDOW = 15L * 60 * 1000

    /** Ek hi payment ki PhonePe notification aur bank SMS ko jodne ke liye (15 minute ke andar, same raashi). */
    private fun findNear(amount: Double, mode: String, ts: Long): Txn? =
        one(
            "SELECT $cols FROM txn WHERE type='credit' AND mode=? AND amount=? AND ts BETWEEN ? AND ? " +
                "ORDER BY (receipt_no='') ASC, ts ASC LIMIT 1",   // pehle wo jiski receipt ban chuki hai
            arrayOf(mode, amount.toString(), (ts - WINDOW).toString(), (ts + WINDOW).toString())
        )

    /** Bank SMS se aayi entry. Duplicate ya merge ho to -1 lautata hai. */
    fun addFromSms(ts: Long, p: Parser.P, body: String): Long {
        mergedId = null
        val d = writableDatabase
        d.rawQuery("SELECT id FROM txn WHERE sms=? AND ts=?", arrayOf(body, ts.toString())).use {
            if (it.moveToFirst()) return -1
        }
        if (p.ref.isNotEmpty()) {
            d.rawQuery("SELECT id FROM txn WHERE ref=? AND type=?", arrayOf(p.ref, p.type)).use {
                if (it.moveToFirst()) return -1
            }
        }
        if (p.type == "credit") {
            // PhonePe notification pehle aa chuki ho to naya na banakar usi me jod do
            val pp = findNear(p.amount, "phonepe", ts)
            if (pp != null) {
                set(pp.id, "ref" to p.ref, "sms" to body, "bal" to p.bal, "mode" to "phonepe_sms")
                mergedId = pp.id
                return -1
            }
        }
        return insert(ts, p.type, p.amount, p.ref, body, "", p.bal, "sms")
    }

    /** PhonePe notification se aayi entry. Duplicate ya merge ho to -1. */
    fun addPhonePe(ts: Long, amount: Double, name: String, raw: String): Long {
        mergedId = null
        // Wahi notification dobara aayi (group / update)
        val dup = one(
            "SELECT $cols FROM txn WHERE type='credit' AND mode IN ('phonepe','phonepe_sms') AND amount=? " +
                "AND ts BETWEEN ? AND ? ORDER BY ts DESC LIMIT 1",
            arrayOf(amount.toString(), (ts - 3 * 60 * 1000).toString(), (ts + 3 * 60 * 1000).toString())
        )
        if (dup != null && (name.isEmpty() || dup.note.isEmpty() || dup.note.equals(name, true))) {
            if (dup.note.isEmpty() && name.isNotEmpty()) set(dup.id, "note" to name)
            return -1
        }
        // Bank SMS pehle aa chuki ho to usi me naam jod do
        val sms = findNear(amount, "sms", ts)
        if (sms != null) {
            set(sms.id, "mode" to "phonepe_sms", "note" to name)
            mergedId = sms.id
            return -1
        }
        return insert(ts, "credit", amount, "", raw, name, 0.0, "phonepe")
    }

    fun all(): List<Txn> {
        val out = ArrayList<Txn>()
        readableDatabase.rawQuery("SELECT $cols FROM txn ORDER BY ts DESC", null).use {
            while (it.moveToNext()) out.add(map(it))
        }
        return out
    }

    fun get(id: Long): Txn? = one("SELECT $cols FROM txn WHERE id=?", arrayOf(id.toString()))

    /** Usi raashi ka sabse purana chek jo abhi clear nahi hua. */
    fun pendingCheque(amount: Double): Txn? =
        one(
            "SELECT $cols FROM txn WHERE type='cheque' AND amount=? ORDER BY ts ASC LIMIT 1",
            arrayOf(amount.toString())
        )

    fun finalizeReceipt(id: Long, no: String, name: String, mobile: String, addr: String, post: String, jpg: String) {
        val cv = ContentValues().apply {
            put("receipt_no", no); put("name", name); put("mobile", mobile)
            put("address", addr); put("post", post); put("jpg", jpg)
        }
        writableDatabase.update("txn", cv, "id=?", arrayOf(id.toString()))
    }

    /** Ab tak ka sabse bada receipt number (koi nahi to 0). */
    fun maxReceipt(): Int {
        readableDatabase.rawQuery(
            "SELECT MAX(CAST(receipt_no AS INTEGER)) FROM txn WHERE receipt_no<>''", null
        ).use { return if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    fun receiptCount(): Int =
        DatabaseUtils.queryNumEntries(readableDatabase, "txn", "receipt_no<>''").toInt()

    fun delete(id: Long) {
        writableDatabase.delete("txn", "id=?", arrayOf(id.toString()))
    }
}
