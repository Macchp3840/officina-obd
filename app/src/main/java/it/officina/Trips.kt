package it.officina

import java.io.BufferedWriter
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

fun tripDate(file: File): LocalDateTime? = runCatching { LocalDateTime.parse(file.nameWithoutExtension, NAME) }.getOrNull()

fun listTrips(dir: File): List<File> =
    dir.listFiles { f -> f.extension == "csv" }.orEmpty().filter { tripDate(it) != null }.sortedByDescending { it.name }

/** Un viaggio = un CSV che Excel e LibreOffice aprono da soli: ";" e virgola decimale in italiano, "," e punto in inglese. */
class TripWriter(dir: File, private val sensors: List<Sensor>, now: LocalDateTime = LocalDateTime.now()) {
    val file = File(dir.apply { mkdirs() }, NAME.format(now) + ".csv")
    private val out: BufferedWriter = file.bufferedWriter()

    private val italian = italianPhone // la lingua può cambiare a metà viaggio, il file no
    private val separator = if (italian) ";" else ","

    init {
        out.append((listOf(tr("Secondi", "Seconds")) + sensors.map { it.column }).joinToString(separator)).append('\n').flush()
    }

    fun row(ms: Long, values: Map<Int, Double>) {
        val cells = sensors.map { s -> values[s.pid]?.let { "%.${s.decimals}f".format(java.util.Locale.ROOT, it) }.orEmpty() }
        out.append((listOf("%.1f".format(java.util.Locale.ROOT, ms / 1000.0)) + cells).joinToString(separator).let { if (italian) it.replace('.', ',') else it }).append('\n')
        out.flush() // riga per riga: se il telefono si spegne si perde al massimo l'ultima
    }

    fun close() = out.close()
}

class Use(val km: Double, val liters: Double) {
    /** Litri per 100 km; sotto il chilometro il numero non significa niente. */
    val per100 get() = if (km >= 1) liters / km * 100 else null
    operator fun plus(o: Use) = Use(km + o.km, liters + o.liters)
}

/** [series]: per ogni sensore un valore a riga, NaN dove manca. */
class Trip(val seconds: DoubleArray, val series: Map<Int, DoubleArray>) {
    val duration get() = seconds.lastOrNull() ?: 0.0

    fun max(pid: Int): Double? = series[pid]?.filterNot { it.isNaN() }?.maxOrNull()

    /** Strada e carburante dove si conoscono entrambi, volendo solo la parte in Eco o quella senza. */
    fun use(eco: Boolean? = null): Use {
        val v = series[SPEED] ?: return Use(0.0, 0.0)
        val f = series[FUEL] ?: return Use(0.0, 0.0)
        val wanted = eco?.let { if (it) 1.0 else 0.0 }
        var km = 0.0
        var liters = 0.0
        for (i in 1 until seconds.size) {
            val dt = seconds[i] - seconds[i - 1]
            if (dt > 10 || (v[i] + v[i - 1] + f[i] + f[i - 1]).isNaN() || wanted != null && series[ECO]?.get(i) != wanted) continue
            km += (v[i] + v[i - 1]) / 2 * dt / 3600
            liters += (f[i] + f[i - 1]) / 2 * dt / 3600
        }
        return Use(km, liters)
    }

    /** Quota di strada in Eco dove si sa se era acceso, da 0 a 1; null se non si sa mai. */
    val ecoShare: Double?
        get() {
            val on = use(true).km
            val known = on + use(false).km
            return if (known > 0) on / known else null
        }

    /** Distanza dalla velocità. I buchi oltre 10 s (connessione persa) non si contano. */
    val km: Double
        get() {
            val v = series[SPEED] ?: return 0.0
            return (1 until seconds.size).sumOf { i ->
                val dt = seconds[i] - seconds[i - 1]
                if (dt > 10 || v[i].isNaN() || v[i - 1].isNaN()) 0.0 else (v[i] + v[i - 1]) / 2 * dt / 3600
            }
        }
}

/** Riduce una serie a [n] colonne tenendo minimo e massimo di ognuna, così i picchi restano visibili. */
fun Trip.columns(pid: Int, n: Int): List<ClosedFloatingPointRange<Double>?> {
    val out = arrayOfNulls<ClosedFloatingPointRange<Double>>(n)
    val v = series[pid] ?: return out.asList()
    for (i in v.indices) {
        if (v[i].isNaN()) continue
        val c = if (duration > 0) (seconds[i] / duration * (n - 1)).toInt() else 0
        out[c] = out[c]?.let { minOf(it.start, v[i])..maxOf(it.endInclusive, v[i]) } ?: v[i]..v[i]
    }
    return out.asList()
}

/**
 * Corregge a mano l'Eco di un viaggio intero; null = non si sa. Scrive un file accanto e poi lo scambia, così se qualcosa
 * va storto il viaggio resta com'era.
 */
fun setTripEco(file: File, eco: Boolean?) {
    val lines = file.readLines()
    val separator = if (';' in lines.first()) ';' else ','
    val header = lines.first().split(separator)
    val column = header.indexOfFirst { it in SENSOR_BY_PID.getValue(ECO).columns }
    if (column < 0) return
    val value = when (eco) { true -> "1"; false -> "0"; null -> "" }
    val copy = File(file.path + ".nuovo")
    val text = (lines.take(1) + lines.drop(1).map { l ->
        val cells = l.split(separator)
        if (cells.size == header.size) cells.toMutableList().also { it[column] = value }.joinToString("$separator") else l
    }).joinToString("\n", postfix = "\n")
    try {
        // Prima sul disco e poi lo scambio: con uno spegnimento in mezzo resta il viaggio di prima.
        copy.outputStream().use { it.write(text.toByteArray()); it.fd.sync() }
        if (!copy.renameTo(file)) throw java.io.IOException()
    } catch (e: java.io.IOException) {
        copy.delete()
        throw java.io.IOException(tr("Non riesco a salvare la correzione", "I can't save the correction"), e)
    }
}

fun readTrip(file: File): Trip = file.useLines { lines ->
    val rest = lines.iterator()
    val first = if (rest.hasNext()) rest.next() else return@useLines Trip(DoubleArray(0), emptyMap())
    val separator = if (';' in first) ';' else ','
    val header = first.split(separator)
    // Una riga più corta è quella scritta a metà quando il telefono si è spento.
    val body = rest.asSequence().map { it.split(separator) }.filter { it.size == header.size }
        .map { r -> r.map { it.replace(',', '.').toDoubleOrNull() ?: Double.NaN } }.filter { !it[0].isNaN() }.toList()
    val series = SENSORS.mapNotNull { s ->
        val i = header.indexOfFirst { it in s.columns }
        if (i < 0) null else s.pid to DoubleArray(body.size) { body[it][i] }
    }.toMap()
    Trip(DoubleArray(body.size) { body[it][0] }, series)
}
