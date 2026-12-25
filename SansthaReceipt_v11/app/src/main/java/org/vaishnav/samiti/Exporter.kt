package org.vaishnav.samiti

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Bank-statement jaisa hisab: Excel (.xlsx) aur PDF dono. */
object Exporter {

    data class Row(val date: String, val desc: String, val cr: Double, val dr: Double, val bal: Double)

    private const val TITLE = "श्री वैष्णव ब्राह्मण (च.स.) जन जागरण समिति (रजि)"

    /** (opening balance, rows) */
    fun data(db: Db, from: Long, to: Long): Pair<Double, List<Row>> {
        var bal = Cfg.openingBal(db)
        var opening = Cfg.openingBal(db)
        val ots = Cfg.openingTs(db)
        val rows = ArrayList<Row>()
        for (t in db.all().sortedBy { it.ts }) {
            if (t.ts <= ots) continue   // opening balance me pehle se shamil
            if (t.mode == "phonepe" && t.receiptNo.isEmpty()) continue   // receipt bane bina hisab me nahi
            if (t.type != "credit" && t.type != "debit") continue   // chek jab tak bank me na aaye, hisab me nahi
            val cr = if (t.type == "credit") t.amount else 0.0
            val dr = if (t.type == "debit") t.amount else 0.0
            if (t.ts < from) {
                bal += cr - dr
                opening = bal
            } else if (t.ts <= to) {
                bal += cr - dr
                val desc = if (t.type == "credit") {
                    buildString {
                        append(t.name.ifEmpty { t.note.ifEmpty { "जमा" } })
                        if (t.post.isNotEmpty()) append(" - ").append(t.post)
                        if (t.ref.isNotEmpty()) append(" (Ref ").append(t.ref).append(")")
                        if (t.receiptNo.isNotEmpty()) append(" [").append(t.receiptNo).append("]")
                    }
                } else {
                    t.note.ifEmpty { "खर्च" + if (t.ref.isNotEmpty()) " (Ref ${t.ref})" else "" }
                }
                rows.add(Row(U.date(t.ts), desc, cr, dr, bal))
            }
        }
        return Pair(opening, rows)
    }

    private fun dir(ctx: Context) = File(ctx.cacheDir, "exports").apply { mkdirs() }

    // ---------------------------------------------------------------- Excel

    private fun esc(s: String) =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun colName(i: Int) = ('A' + i).toString()

    fun xlsx(ctx: Context, db: Db, from: Long, to: Long, label: String): File {
        val (opening, rows) = data(db, from, to)
        val sheet = ArrayList<List<Any>>()
        sheet.add(listOf(TITLE))
        sheet.add(listOf("बैंक स्टेटमेंट - खाता xxxx9476 | अवधि: $label"))
        sheet.add(listOf<Any>())
        sheet.add(listOf("क्र.", "दिनांक", "विवरण", "जमा (Credit)", "खर्च (Debit)", "शेष (Balance)"))
        sheet.add(listOf("", "", "प्रारंभिक शेष", "", "", opening))
        var n = 1
        var tc = 0.0
        var td = 0.0
        for (r in rows) {
            sheet.add(listOf(n++, r.date, r.desc, r.cr, r.dr, r.bal))
            tc += r.cr; td += r.dr
        }
        sheet.add(listOf("", "", "कुल", tc, td, opening + tc - td))

        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        sb.append("<cols><col min=\"1\" max=\"1\" width=\"6\" customWidth=\"1\"/>")
        sb.append("<col min=\"2\" max=\"2\" width=\"13\" customWidth=\"1\"/>")
        sb.append("<col min=\"3\" max=\"3\" width=\"60\" customWidth=\"1\"/>")
        sb.append("<col min=\"4\" max=\"6\" width=\"16\" customWidth=\"1\"/></cols><sheetData>")
        sheet.forEachIndexed { ri, row ->
            sb.append("<row r=\"${ri + 1}\">")
            row.forEachIndexed { ci, v ->
                val ref = colName(ci) + (ri + 1)
                when (v) {
                    is Number -> sb.append("<c r=\"$ref\"><v>$v</v></c>")
                    else -> {
                        val s = v.toString()
                        if (s.isNotEmpty())
                            sb.append("<c r=\"$ref\" t=\"inlineStr\"><is><t>${esc(s)}</t></is></c>")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")

        val f = File(dir(ctx), "Statement.xlsx")
        ZipOutputStream(FileOutputStream(f)).use { z ->
            fun put(name: String, s: String) {
                z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray(Charsets.UTF_8)); z.closeEntry()
            }
            put(
                "[Content_Types].xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                    "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                    "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                    "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                    "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>"
            )
            put(
                "_rels/.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"
            )
            put(
                "xl/workbook.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                    "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
                    "<sheets><sheet name=\"Statement\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"
            )
            put(
                "xl/_rels/workbook.xml.rels",
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                    "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>"
            )
            put("xl/worksheets/sheet1.xml", sb.toString())
        }
        return f
    }

    // ------------------------------------------------------------------ PDF

    fun pdf(ctx: Context, db: Db, from: Long, to: Long, label: String): File {
        val (opening, rows) = data(db, from, to)
        val doc = PdfDocument()
        val pw = 595
        val ph = 842
        val bold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10f; typeface = Typeface.DEFAULT_BOLD }
        val norm = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f }
        val line = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.7f }
        val xDate = 30f; val xDesc = 92f; val xCr = 345f; val xDr = 420f; val xBal = 495f

        var page: PdfDocument.Page? = null
        var cv: android.graphics.Canvas? = null
        var y = 0f
        var pageNo = 0

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pw, ph, pageNo).create())
            cv = page!!.canvas
            val c = cv!!
            val t = TextPaint(bold).apply { textSize = 13f; color = 0xFFC62828.toInt() }
            c.drawText(TITLE, 30f, 40f, t)
            c.drawText("बैंक स्टेटमेंट - खाता xxxx9476   |   अवधि: $label", 30f, 60f, bold)
            y = 85f
            c.drawLine(30f, y - 12f, pw - 30f, y - 12f, line)
            c.drawText("दिनांक", xDate, y, bold)
            c.drawText("विवरण", xDesc, y, bold)
            c.drawText("जमा", xCr, y, bold)
            c.drawText("खर्च", xDr, y, bold)
            c.drawText("शेष", xBal, y, bold)
            y += 8f
            c.drawLine(30f, y, pw - 30f, y, line)
            y += 16f
        }

        fun rowOut(d: String, desc: String, cr: String, dr: String, bal: String, p: TextPaint = norm) {
            if (y > ph - 50f) newPage()
            val c = cv!!
            c.drawText(d, xDate, y, p)
            c.drawText(TextUtils.ellipsize(desc, p, 240f, TextUtils.TruncateAt.END).toString(), xDesc, y, p)
            c.drawText(cr, xCr, y, p)
            c.drawText(dr, xDr, y, p)
            c.drawText(bal, xBal, y, p)
            y += 6f
            c.drawLine(30f, y, pw - 30f, y, line)
            y += 14f
        }

        newPage()
        rowOut("", "प्रारंभिक शेष", "", "", U.money(opening), bold)
        var tc = 0.0
        var td = 0.0
        for (r in rows) {
            rowOut(
                r.date, r.desc,
                if (r.cr > 0) U.money(r.cr) else "",
                if (r.dr > 0) U.money(r.dr) else "",
                U.money(r.bal)
            )
            tc += r.cr; td += r.dr
        }
        rowOut("", "कुल", U.money(tc), U.money(td), U.money(opening + tc - td), bold)
        page?.let { doc.finishPage(it) }

        val f = File(dir(ctx), "Statement.pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }
}
