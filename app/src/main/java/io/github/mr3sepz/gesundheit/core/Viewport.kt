package io.github.mr3sepz.gesundheit.core

/** Sichtbarer Zeitausschnitt eines Diagramms in Sekunden. */
data class Viewport(val from: Double, val to: Double) {
    val span get() = to - from

    /**
     * Zoomt um [focus] (0 = linker, 1 = rechter Rand) und schiebt um [shift] Bildbreiten. Bleibt immer innerhalb von [full].
     * Bewusst ohne coerceIn(min, max): Bei vollem Ausschnitt kann max durch Rundung knapp unter min liegen, und das würde abstürzen.
     */
    fun change(full: Viewport, zoom: Double, focus: Double, shift: Double, minimum: Double = MIN_SPAN): Viewport {
        val z = if (zoom.isFinite() && zoom > 0) zoom else 1.0; val f = if (focus.isFinite()) focus.coerceIn(0.0, 1.0) else 0.5; val s = if (shift.isFinite()) shift else 0.0
        val n = maxOf(span / z, minOf(minimum, full.span))
        if (n >= full.span) return full
        val a = maxOf(minOf(from + f * (span - n) - s * n, full.to - n), full.from)
        return Viewport(a, minOf(a + n, full.to))
    }

    /** Bis zur zehnfachen Spanne zoomen. Der Fokus bleibt bis zum Nullpunkt fest. */
    fun vertical(base: Viewport, zoom: Double, focus: Double, shift: Double, signed: Boolean = false): Viewport {
        val domain = Viewport(if(signed) base.from-9*base.span else maxOf(0.0,base.from-9*base.span), base.to+9*base.span)
        return change(domain, maxOf(zoom, span/(10*base.span)), focus, shift, base.span/100)
    }

    /** Schneidet eine Linie auf den Ausschnitt zu. Punkte außerhalb werden durch die Schnittstelle am Rand ersetzt. */
    fun clip(p: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        val a = p.indexOfFirst { it.first >= from }; val b = p.indexOfLast { it.first <= to }
        fun cut(i: Int, x: Double): Pair<Double, Double> { val (x1, y1) = p[i]; val (x2, y2) = p[i + 1]; return x to if (x2 == x1) y2 else y1 + (y2 - y1) * (x - x1) / (x2 - x1) }
        if (a < 0 || b < 0) return emptyList()
        return buildList { if (a > 0) add(cut(a - 1, from)); for (i in a..b) add(p[i]); if (b < p.lastIndex) add(cut(b, to)) }
    }
    companion object { const val MIN_SPAN = 3600.0 }
}

fun markerSize(count: Int) = when {
    count <= 15 -> 4
    count <= 30 -> 2
    count <= 60 -> 1
    else -> 0
}
