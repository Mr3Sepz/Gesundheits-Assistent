package io.github.mr3sepz.gesundheit.core

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Eingelesene Tabelle: Kopfzeile plus Datenzeilen. */
data class Table(val headers: List<String>, val rows: List<List<String>>, val firstLine: Int = 2)

object TableReader {
    const val MAX_BYTES = 60_000_000
    fun read(bytes: ByteArray, delimiter: Char? = null): Table {
        require(bytes.isNotEmpty()) { "Die Datei ist leer." }
        val grid = if (bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) xlsx(bytes)
            else { val t = decode(bytes); csv(t, delimiter ?: guessDelimiter(t)) }
        return toTable(grid)
    }

    fun decode(b: ByteArray): String {
        fun at(i: Int) = if (i < b.size) b[i].toInt() and 0xff else -1
        if (at(0) == 0xFF && at(1) == 0xFE) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (at(0) == 0xFE && at(1) == 0xFF) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        val s = try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
        } catch (e: Exception) { String(b, Charset.forName("windows-1252")) }
        return s.removePrefix("\uFEFF")
    }

    fun guessDelimiter(t: String): Char {
        val lines = t.lineSequence().filter { it.isNotBlank() }.take(30).toList()
        return listOf(';', '\t', ',', '|').maxByOrNull { d ->
            val c = lines.map { l -> csv(l, d).firstOrNull()?.size ?: 1 }
            val mode = c.groupingBy { it }.eachCount().maxByOrNull { it.value * 100 + it.key }!!
            if (mode.key < 2) 0 else mode.value * 100 + mode.key
        } ?: ','
    }

    fun csv(t: String, d: Char): List<List<String>> {
        val out = ArrayList<List<String>>(); var row = ArrayList<String>(); val sb = StringBuilder(); var q = false; var i = 0
        fun cell() { row.add(clean(sb.toString())); sb.setLength(0) }
        fun line() { cell(); if (row.any { it.isNotEmpty() }) out.add(row); row = ArrayList() }
        while (i < t.length) {
            val c = t[i]
            if (q) { if (c == '"') { if (i + 1 < t.length && t[i + 1] == '"') { sb.append('"'); i++ } else q = false } else sb.append(c) }
            else when (c) {
                '"' -> if (sb.isBlank()) { sb.setLength(0); q = true } else sb.append(c)
                d -> cell(); '\n' -> line(); '\r' -> {}
                else -> sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) line()
        return out
    }

    /** Entfernt unsichtbare Zeichen, die manche Geräte vor das Datum setzen. */
    fun clean(s: String) = s.filterNot { it in "\u200b\u200c\u200d\u200e\u200f\u2060\ufeff\u202a\u202b\u202c\u202d\u202e" }.replace('\u00a0', ' ').replace('\u202f', ' ').trim()

    private fun toTable(g: List<List<String>>): Table {
        require(g.isNotEmpty()) { "In der Datei stehen keine Daten." }
        val width = g.groupingBy { it.size }.eachCount().maxByOrNull { it.value * 1000 + it.key }!!.key
        // Kopfzeile: erste Zeile in voller Breite. Steht dort schon eine Zahl oder ein Datum allein, gibt es keine Kopfzeile.
        val h = g.indexOfFirst { it.size >= width && it.count { c -> c.isNotEmpty() } * 2 >= width }.coerceAtLeast(0)
        val head = g[h]
        val noHeader = head.count { parseNumber(it) != null } * 2 > head.size || head.any { DateGuess.parse(it, DateGuess.AUTO) != null }
        val names = if (noHeader) List(head.size) { "Spalte ${it + 1}" } else head.mapIndexed { i, s -> s.ifEmpty { "Spalte ${i + 1}" } }
        val seen = HashMap<String, Int>()
        val unique = names.map { n -> val k = (seen[n] ?: 0) + 1; seen[n] = k; if (k == 1) n else "$n ($k)" }
        return Table(unique, g.drop(if (noHeader) h else h + 1), if (noHeader) h + 1 else h + 2)
    }

    private fun xlsx(b: ByteArray): List<List<String>> {
        val parts = HashMap<String, ByteArray>(); var total = 0L
        ZipInputStream(ByteArrayInputStream(b)).use { z ->
            while (true) { val e = z.nextEntry ?: break
                if (e.name == "xl/sharedStrings.xml" || e.name.startsWith("xl/worksheets/sheet")) {
                    val o = java.io.ByteArrayOutputStream(); val buf = ByteArray(65536)
                    while (true) { val n = z.read(buf); if (n < 0) break; total += n; require(total < MAX_BYTES * 4L) { "Die Tabelle ist zu groß." }; o.write(buf, 0, n) }
                    parts[e.name] = o.toByteArray() } }
        }
        val sheet = parts.keys.filter { it.startsWith("xl/worksheets/") }.minByOrNull { it.length * 1000 + it.hashCode() % 10 }
            ?: throw IllegalArgumentException("Das ist keine Excel-Tabelle (.xlsx).")
        fun doc(x: ByteArray): Element {
            val head = String(x, 0, minOf(x.size, 2000), Charsets.UTF_8)
            require("<!DOCTYPE" !in head) { "Nicht unterstützter Tabelleninhalt." }
            return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(x)).documentElement
        }
        fun Element.kids(n: String): List<Element> { val l = getElementsByTagName(n); return List(l.length) { l.item(it) as Element } }
        val strings = parts["xl/sharedStrings.xml"]?.let { doc(it).kids("si").map { s -> s.kids("t").joinToString("") { t -> t.textContent } } } ?: emptyList()
        return doc(parts[sheet]!!).kids("row").map { r ->
            val cells = ArrayList<String>()
            r.kids("c").forEach { c ->
                val ref = c.getAttribute("r").takeWhile { it.isLetter() }
                val col = if (ref.isEmpty()) cells.size else ref.fold(0) { a, ch -> a * 26 + (ch - 'A' + 1) } - 1
                while (cells.size < col) cells.add("")
                val v = c.kids("v").firstOrNull()?.textContent ?: ""
                cells.add(clean(when (c.getAttribute("t")) { "s" -> strings.getOrElse(v.toIntOrNull() ?: -1) { "" }; "inlineStr" -> c.kids("t").joinToString("") { it.textContent }; else -> v }))
            }
            cells as List<String>
        }.filter { r -> r.any { it.isNotEmpty() } }.let { g -> val w = g.maxOfOrNull { it.size } ?: 0; g.map { it + List(w - it.size) { "" } } }
    }
}
