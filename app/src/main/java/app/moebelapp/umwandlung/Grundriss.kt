package app.moebelapp.umwandlung

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Stichprobe einer Oberfläche im Raum (Raummaße in Metern, y nach oben, Boden bei 0). */
internal class Flaechenpunkt(val x: V, val n: V, val bild: Int, val anModell: Boolean)

/** Eine Wandstrecke; [seite] ist die Richtung in den Raum. */
internal class Wand(val a: DoubleArray, val b: DoubleArray) {
    val laenge = hypot(b[0] - a[0], b[1] - a[1]); val laengs = doubleArrayOf((b[0] - a[0]) / laenge, (b[1] - a[1]) / laenge)
    var innen = doubleArrayOf(0.0, 0.0)
    fun abstand(x: Double, z: Double) = (x - a[0]) * innen[0] + (z - a[1]) * innen[1]
    fun stelle(x: Double, z: Double) = (x - a[0]) * laengs[0] + (z - a[1]) * laengs[1]
}

/** Stück einer Wand, das auf keiner Aufnahme zu erkennen ist. */
class Luecke(val wand: Int, val von: Double, val bis: Double)

internal class Grundriss(val ecken: List<DoubleArray>, val waende: List<Wand>, val luecken: List<Luecke>) {
    fun verschoben(dx: Double, dz: Double): Grundriss { val e = ecken.map { doubleArrayOf(it[0] + dx, it[1] + dz) }; return Grundriss(e, e.indices.map { i -> Wand(e[i], e[(i + 1) % e.size]).also { it.innen = waende[i].innen } }, luecken) }
    fun innen(x: Double, z: Double): Boolean { var r = false; var j = ecken.size - 1; for (i in ecken.indices) { val a = ecken[i]; val b = ecken[j]; if ((a[1] > z) != (b[1] > z) && x < (b[0] - a[0]) * (z - a[1]) / (b[1] - a[1]) + a[0]) r = !r; j = i }; return r }
}

/**
 * Sucht den Umriss, der freien Blick und Wandflächen am besten erklärt: Aus Häufungen von Wandflächen
 * entstehen mögliche Wandlinien, die den Plan in Felder teilen. Ein minimaler Schnitt trennt innen von außen.
 */
internal fun grundrissFinden(punkte: List<Flaechenpunkt>, kameras: List<V>, wenige: Boolean): Grundriss? {
    val z0 = 0.05; if (punkte.size < 200) return null
    val xs = DoubleArray(punkte.size) { punkte[it].x[0] }; val zs = DoubleArray(punkte.size) { punkte[it].x[2] }
    val lo = doubleArrayOf(min(xs.quantil(0.004), kameras.minOf { it[0] } - 0.4) - 0.5, min(zs.quantil(0.004), kameras.minOf { it[2] } - 0.4) - 0.5); val hi = doubleArrayOf(max(xs.quantil(0.996), kameras.maxOf { it[0] } + 0.4) + 0.5, max(zs.quantil(0.996), kameras.maxOf { it[2] } + 0.4) + 0.5)
    val nx = ((hi[0] - lo[0]) / z0).toInt() + 1; val nz = ((hi[1] - lo[1]) / z0).toInt() + 1; if (nx > 900 || nz > 900) return null
    // Freier Blick: wie viele verschiedene Bilder durch ein Feld hindurchsehen
    val frei = IntArray(nx * nz); val zuletzt = IntArray(nx * nz) { -1 }
    for (p in punkte) {
        val k = kameras[p.bild]; val d = hypot(p.x[0] - k[0], p.x[2] - k[2]); val s = max(1, (d / z0 / 0.7).toInt()); val ende = 1 - 0.12 / max(0.13, d)
        for (i in 0..s) { val t = i.toDouble() / s * ende; val a = ((k[0] + (p.x[0] - k[0]) * t - lo[0]) / z0).toInt(); val b = ((k[2] + (p.x[2] - k[2]) * t - lo[1]) / z0).toInt(); if (a !in 0 until nx || b !in 0 until nz) break; val q = b * nx + a; if (zuletzt[q] != p.bild) { zuletzt[q] = p.bild; frei[q]++ } }
    }
    val summe = Array(nz + 1) { IntArray(nx + 1) }; val noetig = if (wenige) 1 else 2
    for (b in 0 until nz) for (a in 0 until nx) summe[b + 1][a + 1] = summe[b][a + 1] + summe[b + 1][a] - summe[b][a] + (if (frei[b * nx + a] >= noetig) 1 else 0)
    fun anteil(x0: Double, x1: Double, za: Double, zb: Double): Double { val a = ((x0 - lo[0]) / z0).roundToInt().coerceIn(0, nx); val b = ((x1 - lo[0]) / z0).roundToInt().coerceIn(0, nx); val c = ((za - lo[1]) / z0).roundToInt().coerceIn(0, nz); val d = ((zb - lo[1]) / z0).roundToInt().coerceIn(0, nz); val f = (b - a) * (d - c); return if (f <= 0) 0.0 else (summe[d][b] - summe[c][b] - summe[d][a] + summe[c][a]).toDouble() / f }

    // Wandflächen je Richtung: 5 cm Tiefe, 10 cm Länge, 20 cm Höhe; jedes Feld zählt nur einmal
    class Belege(val achse: Int) {
        val nw = ((hi[achse] - lo[achse]) / 0.05).toInt() + 1; val nu = ((hi[1 - achse] - lo[1 - achse]) / 0.10).toInt() + 1
        val feld = Array(nw) { IntArray(nu) } // Bitmaske der Höhen
        fun nimm(p: Flaechenpunkt) { val w = ((p.x[achse * 2] - lo[achse]) / 0.05).toInt(); val u = ((p.x[2 - achse * 2] - lo[1 - achse]) / 0.10).toInt(); val h = (p.x[1] / 0.2).toInt(); if (w in 0 until nw && u in 0 until nu && h in 1..12) feld[w][u] = feld[w][u] or (1 shl h) }
        fun staerke(w: Int, u: Int, r: Int): Int { var m = 0; for (k in max(0, w - r)..min(nw - 1, w + r)) m = m or feld[k][u]; return Integer.bitCount(m) }
    }
    val belege = arrayOf(Belege(0), Belege(1))
    for (p in punkte) if (!p.anModell) { if (abs(p.n[0]) > 0.87) belege[0].nimm(p) else if (abs(p.n[2]) > 0.87) belege[1].nimm(p) }
    fun linien(k: Int): List<Double> {
        val b = belege[k]; val h = DoubleArray(b.nw) { w -> (0 until b.nu).sumOf { u -> val s = Integer.bitCount(b.feld[w][u]); if (s >= 2) min(6, s).toDouble() else 0.0 } }
        val g = DoubleArray(b.nw) { w -> (-3..3).sumOf { d -> if (w + d in h.indices) h[w + d] * doubleArrayOf(1.0, 0.8, 0.45, 0.15)[abs(d)] else 0.0 } }
        val spitzen = g.indices.filter { w -> g[w] > 14 && (max(0, w - 4)..min(b.nw - 1, w + 4)).all { g[it] <= g[w] } }.sortedByDescending { g[it] }; val nimm = ArrayList<Int>()
        for (w in spitzen) if (nimm.none { abs(it - w) < 5 } && nimm.size < 16) nimm += w
        return (listOf(lo[k]) + nimm.sorted().map { w -> var s = 0.0; var m = 0.0; for (d in -2..2) if (w + d in h.indices) { s += h[w + d] * (w + d + 0.5); m += h[w + d] }; lo[k] + s / m * 0.05 } + listOf(hi[k])).distinct()
    }
    val lx = linien(0); val lz = linien(1); val na = lx.size - 1; val nb = lz.size - 1; if (na < 3 || nb < 3) return null
    fun beleg(k: Int, wert: Double, u0: Double, u1: Double): BooleanArray {
        val b = belege[k]; val w = ((wert - lo[k]) / 0.05).toInt(); val n = max(1, ((u1 - u0) / 0.1).roundToInt()); val roh = BooleanArray(n) { val u = ((u0 + (it + 0.5) * (u1 - u0) / n - lo[1 - k]) / 0.10).toInt(); u in 0 until b.nu && b.staerke(w, u, 3) >= 2 }
        return BooleanArray(n) { i -> (max(0, i - 2)..min(n - 1, i + 2)).any { roh[it] } }
    }
    val fluss = Schnitt(na * nb + 2); val quelle = na * nb; val senke = quelle + 1
    for (b in 0 until nb) for (a in 0 until na) {
        val fl = (lx[a + 1] - lx[a]) * (lz[b + 1] - lz[b]); val u = if (a == 0 || b == 0 || a == na - 1 || b == nb - 1) -1e4 else (anteil(lx[a], lx[a + 1], lz[b], lz[b + 1]) - 0.42) * fl * 4
        if (u > 0) fluss.kante(quelle, b * na + a, u, 0.0) else fluss.kante(b * na + a, senke, -u, 0.0)
        if (a + 1 < na) { val l = lz[b + 1] - lz[b]; val s = beleg(0, lx[a + 1], lz[b], lz[b + 1]); val c = l * (1.15 - s.count { it }.toDouble() / s.size) * 0.9; fluss.kante(b * na + a, b * na + a + 1, c, c) }
        if (b + 1 < nb) { val l = lx[a + 1] - lx[a]; val s = beleg(1, lz[b + 1], lx[a], lx[a + 1]); val c = l * (1.15 - s.count { it }.toDouble() / s.size) * 0.9; fluss.kante(b * na + a, (b + 1) * na + a, c, c) }
    }
    val drin = fluss.teilen(quelle, senke)
    // Zusammenhängendes Gebiet um die Kameras, Löcher füllen
    val start = kameras.mapNotNull { k -> val a = lx.indexOfLast { it <= k[0] }; val b = lz.indexOfLast { it <= k[2] }; if (a in 0 until na && b in 0 until nb && drin[b * na + a]) b * na + a else null }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
    fun flut(s: Int, ok: (Int) -> Boolean): BooleanArray { val r = BooleanArray(na * nb); val st = ArrayDeque(listOf(s)); r[s] = true; while (st.isNotEmpty()) { val q = st.removeLast(); val a = q % na; val b = q / na; for ((x, y) in listOf(a + 1 to b, a - 1 to b, a to b + 1, a to b - 1)) if (x in 0 until na && y in 0 until nb && !r[y * na + x] && ok(y * na + x)) { r[y * na + x] = true; st += y * na + x } }; return r }
    val gebiet = flut(start) { drin[it] }; val aussen = flut(0) { !gebiet[it] }; val g = BooleanArray(na * nb) { !aussen[it] }
    // Rand ablaufen, Gebiet liegt links
    val kanten = HashMap<Pair<Int, Int>, Pair<Int, Int>>(); fun ist(a: Int, b: Int) = a in 0 until na && b in 0 until nb && g[b * na + a]
    for (b in 0 until nb) for (a in 0 until na) if (ist(a, b)) { if (!ist(a, b - 1)) kanten[a to b] = a + 1 to b; if (!ist(a + 1, b)) kanten[a + 1 to b] = a + 1 to b + 1; if (!ist(a, b + 1)) kanten[a + 1 to b + 1] = a to b + 1; if (!ist(a - 1, b)) kanten[a to b + 1] = a to b }
    val anfang = kanten.keys.minWith(compareBy({ it.second }, { it.first })); val weg = ArrayList<Pair<Int, Int>>(); var p = anfang; do { weg += p; p = kanten[p] ?: return null } while (p != anfang && weg.size < 4000)
    var ecken = weg.filterIndexed { i, q -> val v = weg[(i - 1 + weg.size) % weg.size]; val n = weg[(i + 1) % weg.size]; !((v.first == q.first && q.first == n.first) || (v.second == q.second && q.second == n.second)) }.map { doubleArrayOf(lx[it.first], lz[it.second]) }
    ecken = glaetten(ecken); if (ecken.size < 4) return null
    val waende = ecken.indices.map { i -> Wand(ecken[i], ecken[(i + 1) % ecken.size]) }; val plan = Grundriss(ecken, waende, emptyList())
    for (w in waende) { val n = doubleArrayOf(-w.laengs[1], w.laengs[0]); val mx = (w.a[0] + w.b[0]) / 2; val mz = (w.a[1] + w.b[1]) / 2; w.innen = if (plan.innen(mx + n[0] * 0.03, mz + n[1] * 0.03)) n else doubleArrayOf(-n[0], -n[1]) }
    // Lücken: weder Wandfläche noch ein Möbel davor gesehen
    val luecken = ArrayList<Luecke>()
    for ((i, w) in waende.withIndex()) {
        val k = if (abs(w.laengs[1]) > 0.5) 0 else 1; val u0 = min(w.a[1 - k], w.b[1 - k]); val u1 = max(w.a[1 - k], w.b[1 - k]); val s = beleg(k, w.a[k], u0, u1).copyOf(); val vor = IntArray(s.size)
        for (q in punkte) { val d = w.abstand(q.x[0], q.x[2]); if (d in -0.25..0.95 && q.x[1] > 0.25) { val u = ((q.x[2 - 2 * k] - u0) / (u1 - u0) * s.size).toInt(); if (u in s.indices) vor[u]++ } }
        for (j in s.indices) if (vor[j] >= (if (wenige) 3 else 6)) s[j] = true
        if (w.a[1 - k] > w.b[1 - k]) s.reverse()
        var j = 0; while (j < s.size) { if (s[j]) { j++; continue }; var e = j; while (e < s.size && !s[e]) e++; val von = j * w.laenge / s.size; val bis = e * w.laenge / s.size; if (bis - von >= 0.45) luecken += Luecke(i, von, bis); j = e }
    }
    return Grundriss(ecken, waende, luecken)
}

/** Entfernt Absätze unter 18 cm, die nur aus Messungenauigkeit entstehen. */
private fun glaetten(e: List<DoubleArray>): List<DoubleArray> {
    var p = e.map { it.copyOf() }
    while (p.size > 4) {
        val n = p.size; val i = p.indices.minByOrNull { hypot(p[(it + 1) % n][0] - p[it][0], p[(it + 1) % n][1] - p[it][1]) }!!; val a = p[i]; val b = p[(i + 1) % n]; if (hypot(b[0] - a[0], b[1] - a[1]) >= 0.18) break
        // Kurze Kante löschen: die kürzere der beiden Nachbarwände rückt auf die Linie der längeren
        val v = p[(i - 1 + n) % n]; val w = p[(i + 2) % n]; val quer = if (abs(a[0] - b[0]) > abs(a[1] - b[1])) 0 else 1; val lv = hypot(a[0] - v[0], a[1] - v[1]); val lw = hypot(w[0] - b[0], w[1] - b[1])
        if (lv >= lw) w[quer] = a[quer] else v[quer] = b[quer]
        p = p.filterIndexed { k, _ -> k != i && k != (i + 1) % n }
        var weiter = true; while (weiter && p.size > 4) { weiter = false; for (k in p.indices) { val x = p[(k - 1 + p.size) % p.size]; val y = p[k]; val z = p[(k + 1) % p.size]; if ((abs(x[0] - y[0]) < 1e-9 && abs(y[0] - z[0]) < 1e-9) || (abs(x[1] - y[1]) < 1e-9 && abs(y[1] - z[1]) < 1e-9) || hypot(y[0] - z[0], y[1] - z[1]) < 1e-9) { p = p.filterIndexed { q, _ -> q != k }; weiter = true; break } } }
    }
    return p
}

/** Minimaler Schnitt (Dinic). */
internal class Schnitt(private val n: Int) {
    private val ziel = ArrayList<Int>(); private val rest = ArrayList<Double>(); private val aus = Array(n) { ArrayList<Int>() }
    fun kante(a: Int, b: Int, hin: Double, zurueck: Double) { aus[a] += ziel.size; ziel += b; rest += hin; aus[b] += ziel.size; ziel += a; rest += zurueck }
    fun teilen(s: Int, t: Int): BooleanArray {
        val r = DoubleArray(rest.size) { rest[it] }; val hoehe = IntArray(n); val zeiger = IntArray(n)
        fun stufen(): Boolean { hoehe.fill(-1); hoehe[s] = 0; val q = ArrayDeque(listOf(s)); while (q.isNotEmpty()) { val a = q.removeFirst(); for (k in aus[a]) if (r[k] > 1e-9 && hoehe[ziel[k]] < 0) { hoehe[ziel[k]] = hoehe[a] + 1; q += ziel[k] } }; return hoehe[t] >= 0 }
        fun schieben(a: Int, m: Double): Double { if (a == t) return m; while (zeiger[a] < aus[a].size) { val k = aus[a][zeiger[a]]; val b = ziel[k]; if (r[k] > 1e-9 && hoehe[b] == hoehe[a] + 1) { val f = schieben(b, min(m, r[k])); if (f > 1e-9) { r[k] -= f; r[k xor 1] += f; return f } }; zeiger[a]++ }; return 0.0 }
        while (stufen()) { zeiger.fill(0); while (schieben(s, 1e18) > 1e-9) { /* weiter */ } }
        stufen(); return BooleanArray(n) { hoehe[it] >= 0 }
    }
}
