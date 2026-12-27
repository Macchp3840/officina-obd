package it.officina

import java.io.InputStream
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.sin

/** Finta auto con finto ELM327, solo per i test: non entra mai nell'app. */
class FakeCar(var rpmFixed: Int? = null, private val off: Boolean = false, private val can29: Boolean = false, private val vin: String? = "VF1" + "0".repeat(14)) {
    /** Il tasto Eco. */
    var eco = false
    private var filter = ""
    /** Comando a cui l'adattatore risponde "?". */
    var refuse = ""
    /** L'adattatore si riavvia al prossimo comando, come per un calo di tensione. */
    var restart = false
    private var raw = false
    private var listening = false
    private var tick = 0
    private var protocol = '0'
    private var header = "7DF"
    /** PID a cui l'auto non risponde. */
    var missing = emptySet<Int>()
    var speedFixed: Int? = null
    var refuseClear = false
    /** Pressione del collettore fissa, come quella falsa vista su un'auto vera. */
    var manifoldFixed: Int? = null
    /** Risposta alla 2401 in mbar; null = la centralina non la conosce. */
    var turbo: Int? = null
    /** Le altre centraline: indirizzo di risposta e messaggi, già divisi in frame. */
    var units = mapOf("760" to "760075902FF5101008A\r", "772" to "772037F1911\r")
    /** L'adattatore risponde ma non si azzera. */
    var ignoreReset = false
    /** Ogni comando arrivato all'auto, con l'indirizzo a cui era diretto. */
    val asked = mutableListOf<String>()
    private val pending = ArrayDeque<Byte>()
    private val start = System.nanoTime()
    var cleared = false

    val input = object : InputStream() {
        override fun available() = synchronized(pending) { pending.size }
        override fun read(): Int = synchronized(pending) { pending.removeFirstOrNull()?.toInt()?.and(0xFF) ?: -1 }
    }
    val output = object : OutputStream() {
        private val line = StringBuilder()
        override fun write(b: Int) {
            if (listening) { // qualsiasi carattere ferma l'ascolto e va perso
                listening = false
                say("STOPPED\r\r>")
                return
            }
            if (b.toChar() != '\r') {
                line.append(b.toChar())
                return
            }
            if (line.toString() == "ATMA") {
                line.clear()
                if (restart) { restart = false; reset(); say("\r\rLV RESET\r\r>"); return }
                // Un gruppo intero riempie la memoria dell'adattatore, un messaggio solo no.
                val frames = List(6) { broadcast() }.flatten().filter { it.startsWith(filter) }.joinToString("") { "$it\r" }
                if (filter.length == 1 && frames.isNotEmpty()) say(frames + "BUFFER FULL\r\r>") else { listening = true; say(frames) }
                return
            }
            val reply = reply(line.toString()).let { if (can29) it.replace("7E8", "18DAF110").replace("7E9", "18DAF118") else it } + "\r\r>"
            line.clear()
            say(reply)
        }
    }

    private fun reset() { if (!ignoreReset) { filter = ""; header = "7DF"; raw = false } }

    private fun say(text: String) = synchronized(pending) { text.forEach { pending += it.code.toByte() } }

    /** Quello che le centraline si dicono da sole: giri e contatori che cambiano, più un bit che segue il tasto Eco. */
    private fun broadcast(): List<String> {
        tick++
        // 217 è un contatore lento: in un ascolto solo sembra fermo.
        return listOf("217%02X".format((System.nanoTime() - start) / 60_000_000 % 256), "186%04X0000000000".format(tick * 37 % 65536), "5D7%04X%06X00".format(tick % 7, tick), "35C5AF0", "65B00800000%02X000000".format(if (eco) 0x41 else 0x40))
    }

    private fun wave(min: Double, max: Double, period: Double): Double {
        val t = (System.nanoTime() - start) / 1e9
        return min + (max - min) * abs(sin(t * Math.PI / period))
    }

    private fun one(v: Double) = "%02X".format(v.toInt().coerceIn(0, 255))
    private fun two(v: Double) = "%04X".format(v.toInt().coerceIn(0, 65535))
    private fun frame(data: String) = "7E8%02X%s".format(data.length / 2, data).padEnd(19, 'A')

    /** Un messaggio oltre i 7 byte, diviso in più frame. */
    private fun long(data: String) = "7E81%03X%s".format(data.length / 2, data.take(12)) +
        data.drop(12).chunked(14).mapIndexed { i, d -> "\r7E82%X%s".format((i + 1) % 16, d.padEnd(14, '0')) }.joinToString("")

    /** Valori grezzi, come li manderebbe la centralina. */
    private fun value(pid: Int): String? = if (pid in missing) null else when (pid) {
        0x04 -> one(wave(20.0, 90.0, 9.0) * 2.55)
        0x05 -> one(88.0 + 40)
        0x0B -> one(manifoldFixed?.toDouble() ?: wave(98.0, 230.0, 9.0))
        0x0C -> two((rpmFixed?.toDouble() ?: wave(850.0, 3400.0, 9.0)) * 4)
        0x0D -> one(speedFixed?.toDouble() ?: if (rpmFixed == 0) 0.0 else wave(0.0, 95.0, 20.0))
        0x0F -> one(31.0 + 40)
        0x10 -> two(wave(8.0, 70.0, 9.0) * 100)
        0x21 -> two(if (cleared) 0.0 else 12.0)
        0x23 -> two(wave(250.0, 1400.0, 9.0) * 10)
        0x2C -> one(wave(0.0, 40.0, 14.0) * 2.55)
        0x31 -> two(if (cleared) 0.0 else 4210.0)
        0x33 -> one(100.0)
        0x46 -> one(9.0 + 40)
        0x49 -> one(wave(0.0, 70.0, 9.0) * 2.55)
        else -> null
    }

    private fun bitmap(base: Int): String {
        var bits = 0L
        for (i in 0 until 32) {
            val pid = base + i + 1
            if (value(pid) != null || pid == 0x01 || pid == 0x20 || pid == 0x40) bits = bits or (1L shl (31 - i))
        }
        return "%08X".format(bits)
    }

    private fun reply(cmd: String): String = when {
        !cmd.startsWith("AT") && false.also { asked += "$header $cmd" } -> null
        cmd == refuse -> "?"
        restart -> "\r\rLV RESET".also { restart = false; reset() }
        cmd == "ATZ" -> "\r\rELM327 v1.5".also { reset() }
        cmd.startsWith("ATCAF") -> "OK".also { raw = cmd == "ATCAF0" }
        // Senza formattazione il primo byte è la lunghezza e il secondo il servizio: 0104 cancellerebbe i guasti.
        raw && !cmd.startsWith("AT") -> "NO DATA".also { if (cmd.startsWith("04", 2)) cleared = true }
        cmd.startsWith("ATCF") -> "OK".also { filter = cmd.substring(4, 5) }
        cmd.startsWith("ATCRA") -> "OK".also { filter = cmd.drop(5) }
        cmd == "ATAR" -> "OK".also { filter = "" }
        cmd == "1902AF" -> units[filter]?.takeIf { filter.toInt(16) == header.toInt(16) + 0x20 }
        filter.isNotEmpty() && !cmd.startsWith("AT") -> "NO DATA" // con un filtro rimasto acceso le risposte non arrivano
        cmd == "ATRV" -> if (rpmFixed == 0) "12.4V" else "14.1V"
        cmd.startsWith("AT") -> "OK".also { if (cmd[3] == 'P') protocol = cmd.last() else if (cmd.startsWith("ATSH")) header = cmd.drop(4) }
        off || protocol != (if (can29) '7' else '6') -> null
        // Solo le letture Renault vanno al motore, e solo quelle: così i test scoprono un indirizzo sbagliato.
        cmd.startsWith("22") != (header == "7E0") -> null
        cmd == "222401" -> turbo?.let { frame("622401%04X".format(it)) } ?: "7E8037F2231"
        cmd == "222809" -> frame("622809" + two((if (rpmFixed == 0) 0.0 else wave(5.0, 32.0, 9.0)) * 100))
        cmd == "0902" -> vin?.let { v -> long("490201" + v.map { "%02X".format(it.code) }.joinToString("")) }
        cmd == "03" -> if (cleared) frame("4300") else
            // Quattro codici: il messaggio non entra in un solo frame, come succede davvero.
            "7E8100A430404012380\r7E821029924630000\r7E9024300"
        cmd == "07" -> if (cleared) frame("4700") else frame("47010670")
        cmd == "04" -> if (rpmFixed == 0 && !refuseClear) { cleared = true; frame("44") } else "7E8037F0422"
        cmd == "0101" -> if (cleared) frame("4101000EEBEB") else frame("4101840EEB20")
        cmd == "020200" -> if (cleared) frame("4202000000") else frame("4202000401")
        cmd.startsWith("02") && !cleared -> {
            val pid = cmd.substring(2, 4).toInt(16)
            if (pid % 0x20 == 0) frame("42%02X00%s".format(pid, bitmap(pid))) else value(pid)?.let { frame("42%02X00%s".format(pid, it)) }
        }
        cmd.startsWith("01") && cmd.length == 4 -> {
            val pid = cmd.substring(2, 4).toInt(16)
            if (pid % 0x20 == 0) frame("41%02X%s".format(pid, bitmap(pid))) else value(pid)?.let { frame("41%02X%s".format(pid, it)) }
        }
        else -> null
    } ?: "NO DATA"
}
