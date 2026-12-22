package io.github.mr3sepz.gesundheit.core

/** Kleiner JSON-Leser/-Schreiber ohne Abhängigkeiten. Objekte = Map, Listen = List, Zahlen = Double. */
object Json {
    fun write(v: Any?): String = StringBuilder().also { put(it, v) }.toString()

    private fun put(sb: StringBuilder, v: Any?) {
        when (v) {
            null -> sb.append("null")
            is String -> quote(sb, v)
            is Boolean -> sb.append(v)
            is Double -> if (v.isNaN() || v.isInfinite()) sb.append("null")
                else if (v == Math.rint(v) && Math.abs(v) < 1e15) sb.append(v.toLong()) else sb.append(v)
            is Number -> sb.append(v)
            is Map<*, *> -> {
                sb.append('{'); var first = true
                for ((k, x) in v) { if (x == null) continue; if (!first) sb.append(','); first = false; quote(sb, k.toString()); sb.append(':'); put(sb, x) }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('['); var first = true
                for (x in v) { if (!first) sb.append(','); first = false; put(sb, x) }
                sb.append(']')
            }
            else -> quote(sb, v.toString())
        }
    }

    private fun quote(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) when (c) {
            '"' -> sb.append("\\\""); '\\' -> sb.append("\\\\"); '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r"); '\t' -> sb.append("\\t")
            else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
        }
        sb.append('"')
    }

    fun parse(s: String): Any? = Reader(s).run { val v = value(); ws(); require(i == s.length) { "Unerwartete Zeichen am Ende" }; v }

    @Suppress("UNCHECKED_CAST")
    fun obj(s: String?): Map<String, Any?> = if (s.isNullOrBlank()) emptyMap() else parse(s) as Map<String, Any?>

    private class Reader(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws(); require(i < s.length) { "JSON endet unerwartet" }
            return when (s[i]) {
                '{' -> { i++; val m = LinkedHashMap<String, Any?>(); ws()
                    if (s[i] == '}') { i++; return m }
                    while (true) { ws(); val k = str(); ws(); expect(':'); m[k] = value(); ws(); if (s[i] == ',') { i++; continue }; expect('}'); return m } ; @Suppress("UNREACHABLE_CODE") m }
                '[' -> { i++; val l = ArrayList<Any?>(); ws()
                    if (s[i] == ']') { i++; return l }
                    while (true) { l.add(value()); ws(); if (s[i] == ',') { i++; continue }; expect(']'); return l } ; @Suppress("UNREACHABLE_CODE") l }
                '"' -> str()
                't' -> lit("true", true); 'f' -> lit("false", false); 'n' -> lit("null", null)
                else -> { val a = i; while (i < s.length && s[i] in "+-0123456789.eE") i++; s.substring(a, i).toDouble() }
            }
        }
        fun lit(t: String, v: Any?): Any? { require(s.startsWith(t, i)) { "Ungültiges JSON" }; i += t.length; return v }
        fun expect(c: Char) { require(i < s.length && s[i] == c) { "JSON: '$c' erwartet an Position $i" }; i++ }
        fun str(): String {
            expect('"'); val sb = StringBuilder()
            while (s[i] != '"') {
                if (s[i] == '\\') { i++
                    when (val c = s[i]) { 'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000c')
                        'u' -> { sb.append(s.substring(i + 1, i + 5).toInt(16).toChar()); i += 4 } else -> sb.append(c) }
                } else sb.append(s[i]); i++
            }
            i++; return sb.toString()
        }
    }
}
