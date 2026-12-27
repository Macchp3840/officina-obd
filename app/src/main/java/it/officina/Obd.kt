package it.officina

/** Un valore leggibile dall'auto. [pid] negativo = calcolato dall'app. [fast] = riletto a ogni giro. */
class Sensor(
    val pid: Int,
    private val it: String,
    private val en: String,
    private val unitIt: String,
    private val unitEn: String = unitIt,
    val decimals: Int = 0,
    val fast: Boolean = false,
    private val bytes: Int = 1,
    private val formula: (IntArray) -> Double = { it[0].toDouble() },
) {
    val name get() = tr(it, en)
    val unit get() = tr(unitIt, unitEn)

    /** Intestazione nei viaggi salvati; [columns] in tutte le lingue, per rileggerli dopo aver cambiato lingua. */
    val column get() = "$name ($unit)"
    val columns get() = setOf("$it ($unitIt)", "$en ($unitEn)")

    fun decode(data: IntArray): Double? = if (data.size < bytes) null else formula(data)
}

private fun word(d: IntArray) = d[0] * 256.0 + d[1]

const val RPM = 0x0C
const val SPEED = 0x0D
const val COOLANT = 0x05
const val MANIFOLD = 0x0B
const val BAROMETER = 0x33
const val MAF = 0x10
/** Letto se l'auto lo dichiara, altrimenti calcolato (vedi [calculated]). */
const val FUEL = 0x5E
const val BOOST = -1
const val BATTERY = -2
const val INJECTED = -3
/** 1 = guida in modalità Eco, segnata a mano. */
const val ECO = -4

/** Formule dello standard SAE J1979. */
val SENSORS = listOf(
    Sensor(RPM, "Giri motore", "Engine speed", "giri/min", "rpm", fast = true, bytes = 2) { word(it) / 4 },
    Sensor(SPEED, "Velocità", "Speed", "km/h", fast = true),
    Sensor(BOOST, "Pressione turbo", "Boost pressure", "bar", decimals = 2, fast = true),
    Sensor(COOLANT, "Temperatura motore", "Engine temperature", "°C") { it[0] - 40.0 },
    Sensor(BATTERY, "Batteria", "Battery", "V", decimals = 1),
    Sensor(FUEL, "Consumo istantaneo", "Fuel flow", "l/h", decimals = 2, fast = true, bytes = 2) { word(it) / 20 },
    Sensor(INJECTED, "Gasolio iniettato", "Injected diesel", "mg/colpo", "mg/stroke", decimals = 1, fast = true),
    Sensor(0x49, "Pedale acceleratore", "Accelerator pedal", "%", fast = true) { it[0] / 2.55 },
    Sensor(MANIFOLD, "Pressione collettore", "Manifold pressure", "kPa", fast = true),
    Sensor(0x23, "Pressione rail", "Rail pressure", "bar", bytes = 2) { word(it) / 10 },
    Sensor(MAF, "Aria aspirata", "Air flow", "g/s", decimals = 1, bytes = 2) { word(it) / 100 },
    Sensor(0x0F, "Temperatura aspirazione", "Intake temperature", "°C") { it[0] - 40.0 },
    Sensor(0x5C, "Temperatura olio", "Oil temperature", "°C") { it[0] - 40.0 },
    Sensor(0x46, "Temperatura esterna", "Outside temperature", "°C") { it[0] - 40.0 },
    Sensor(0x3C, "Temperatura catalizzatore", "Catalyst temperature", "°C", bytes = 2) { word(it) / 10 - 40 },
    Sensor(0x2C, "Apertura EGR richiesta", "Requested EGR opening", "%") { it[0] / 2.55 },
    Sensor(0x11, "Farfalla", "Throttle", "%") { it[0] / 2.55 },
    Sensor(0x2F, "Livello carburante", "Fuel level", "%") { it[0] / 2.55 },
    Sensor(BAROMETER, "Pressione atmosferica", "Atmospheric pressure", "kPa"),
    Sensor(0x42, "Tensione centralina", "Control unit voltage", "V", decimals = 1, bytes = 2) { word(it) / 1000 },
    Sensor(ECO, "Guida in Eco", "Driving in Eco", "1 = sì", "1 = yes"),
)
val SENSOR_BY_PID = SENSORS.associateBy { it.pid }

data class Fault(val code: String, val ecu: String)

/** Da codici.tsv: codice -> (italiano, inglese). L'italiano può essere vuoto. */
fun readCodes(input: java.io.InputStream): Map<String, Pair<String, String>> = input.bufferedReader().useLines { lines ->
    lines.map { it.split('\t') }.associate { it[0] to (it[1] to it[2]) }
}

/**
 * [pending]: visti di recente ma non ancora confermati. null = l'auto non ha risposto a quella domanda.
 * [partial]: manca la risposta di una centralina, quindi un elenco vuoto non vuol dire "nessun guasto".
 */
data class Faults(val confirmed: List<Fault>?, val pending: List<Fault>?, val freeze: Freeze?, val partial: Boolean = false)

/** Fotografia dei sensori nel momento in cui è comparso il guasto. */
data class Freeze(val code: String, val values: Map<Int, Double>)

data class Monitor(val name: String, val ready: Boolean)

data class Readiness(
    val diesel: Boolean,
    val lampOn: Boolean,
    val faultCount: Int,
    val monitors: List<Monitor>,
    val kmSinceClear: Int?,
    val kmWithLamp: Int?,
)

fun faultCode(a: Int, b: Int) = "PCBU"[a shr 6].toString() + "%d%X%02X".format(a shr 4 and 3, a and 0xF, b)

private fun hex(n: Int) = "%02X".format(n)

/** I PID dichiarati dall'auto. [service] "01" = dal vivo, "02" = fotografia del guasto. */
fun Elm327.supportedPids(service: String = "01"): Set<Int> {
    val frame = if (service == "02") "00" else ""
    val found = mutableSetOf<Int>()
    var base = 0
    while (base <= 0xC0) {
        val replies = ask(service + hex(base) + frame).values.filter { it.getOrNull(1) == base }.map { it.drop(2 + frame.length / 2) }.filter { it.size >= 4 }
        for (r in replies) for (i in 0 until 32) if (r[i / 8] shr (7 - i % 8) and 1 == 1) found += base + i + 1
        base += 0x20
        if (base !in found) break
    }
    return found
}

/**
 * Trova il protocollo dell'auto e torna i suoi PID, vuoto se tace. Solo CAN a 500 kb, prima 11 bit e poi 29.
 * shortcut: niente 250 kb né protocolli prima del CAN; provare una velocità sbagliata disturba la rete dell'auto,
 * quindi prima di aggiungerli serve riconoscere la velocità in solo ascolto.
 */
fun Elm327.findCar(): Set<Int> {
    for (p in protocol?.let(::listOf) ?: listOf(6, 7)) {
        use(p)
        val pids = supportedPids()
        if (pids.isNotEmpty()) { protocol = p; return pids }
    }
    return emptySet()
}

/** I dati di un PID dopo l'intestazione: dalla centralina motore, da un'altra solo con [any] e se il motore tace. */
private fun Elm327.data(pid: Int, any: Boolean = false): IntArray? {
    val replies = ask("01" + hex(pid)).filterValues { it.getOrNull(1) == pid }
    val reply = replies.entries.firstOrNull { it.key in ENGINE } ?: replies.entries.firstOrNull().takeIf { any }
    return reply?.value?.let { it.copyOfRange(2, it.size) }
}

/** Qualche auto cambia scala a collettore e aria (PID 4F e 50): meglio non mostrarli che mostrarli sbagliati. */
fun Elm327.rescaled(pids: Set<Int>): Set<Int> = setOfNotNull(
    MANIFOLD.takeIf { 0x4F in pids && insist { data(0x4F, any = true) }?.getOrNull(3) != 0 },
    MAF.takeIf { 0x50 in pids && insist { data(0x50, any = true) }?.getOrNull(0) != 0 },
)

/** Per le domande fatte una volta sola al collegamento: una risposta persa toglierebbe un dato per tutto il viaggio. */
fun <T : Any> insist(ask: () -> T?): T? {
    repeat(2) { ask()?.let { return it } }
    return ask()
}

/**
 * Cerca la lettura del gasolio iniettato, 2809 = totale di pre, principale e post iniezione, dall'elenco pubblico
 * MeganeClubUkraine/k9k_pids (MIT) per il 1.5 dCi, motore K9K. La 2806 è solo la principale: darebbe consumi più bassi del vero, quindi non si usa.
 * Su un'altra marca lo stesso numero può voler dire altro, quindi ci si ferma se il telaio non è Renault.
 * Se l'auto non dichiara il telaio si prova lo stesso: è una lettura, e [injected] scarta i valori assurdi.
 */
fun Elm327.findInjection() {
    injection = false
    if (protocol != 6) return
    val vin = ask("0902").values.firstOrNull { it.size >= 20 }
    if (vin != null && vin.slice(3..5) != listOf('V'.code, 'F'.code, '1'.code)) return
    injection = insist { injected() } != null
}

private fun Elm327.injected(): Double? =
    ask("222809").values.firstOrNull { it.size == 5 && it[1] == 0x28 && it[2] == 0x09 }
        ?.let { (it[3] * 256 + it[4]) / 100.0 }?.takeIf { it < 100 }

fun Elm327.read(sensor: Sensor): Double? {
    if (sensor.pid == BATTERY) return voltage()
    if (sensor.pid == INJECTED) return if (injection) injected() else null
    return data(sensor.pid, any = true)?.let(sensor::decode)
}

/** Turbo = pressione assoluta nel collettore meno quella atmosferica (1013 hPa se l'auto non la dà). */
fun boost(values: Map<Int, Double>): Double? = values[MANIFOLD]?.let { (it - (values[BAROMETER] ?: 101.3)) / 100 }

/**
 * Litri l'ora quando l'auto non li dichiara. Diesel Renault: mg per iniezione, 2 iniezioni a giro (4 cilindri, 4 tempi),
 * gasolio 0,835 kg/l. Benzina: aria aspirata a miscela 14,7 e 0,745 kg/l. Un diesel lavora con aria in eccesso variabile,
 * quindi dalla sola aria non si ricava niente di serio.
 */
fun fuel(values: Map<Int, Double>, petrol: Boolean): Double? {
    val mg = values[INJECTED]
    val rpm = values[RPM]
    if (mg != null && rpm != null) return mg * rpm * 2 * 60 / 1e6 / 0.835
    return if (petrol) values[MAF]?.let { it * 3600 / 14.7 / 745 } else null
}

/** I valori che l'app ricava dagli altri. */
fun calculated(values: Map<Int, Double>, petrol: Boolean): Map<Int, Double> = buildMap {
    boost(values)?.let { put(BOOST, it) }
    if (FUEL !in values) fuel(values, petrol)?.let { put(FUEL, it) }
}

private class Codes(val list: List<Fault>, val partial: Boolean)

private fun Elm327.codes(service: String): Codes? {
    val raw = send(service)
    val messages = parseFrames(raw)
    val replies = messages.filterValues { it[0] == service.toInt(16) + 0x40 }.toSortedMap()
    if (replies.isEmpty()) return null
    val list = replies.flatMap { (ecu, d) ->
        d.drop(2).chunked(2).filter { it.size == 2 && (it[0] != 0 || it[1] != 0) }.map { Fault(faultCode(it[0], it[1]), ecu) }
    }.distinct()
    // 11 e 12 = "non ho questa funzione": è una risposta completa, non una che manca.
    val without = messages.filterValues { it[0] == 0x7F && it.getOrNull(2) in 0x11..0x12 }.keys
    val partial = heard(raw) - without != replies.keys || replies.keys.none { it in ENGINE } || "ERROR" in raw || "BUFFER" in raw
    return Codes(list, partial)
}

fun Elm327.readFaults(): Faults {
    val confirmed = codes("03")
    val pending = codes("07")
    return Faults(confirmed?.list, pending?.list, readFreeze(), confirmed?.partial == true || pending?.partial == true)
}

private fun Elm327.readFreeze(): Freeze? {
    val d = ask("020200").values.firstOrNull { it.size >= 5 } ?: return null
    if (d[3] == 0 && d[4] == 0) return null
    val values = supportedPids("02").mapNotNull { SENSOR_BY_PID[it] }.mapNotNull { s ->
        ask("02" + hex(s.pid) + "00").values.firstOrNull { it.getOrNull(1) == s.pid && it.size > 3 }
            ?.let { s.decode(it.copyOfRange(3, it.size)) }?.let { s.pid to it }
    }.toMap()
    return Freeze(faultCode(d[3], d[4]), values)
}

/** Cancella errori e spia, un solo tentativo. Torna null se tutte le centraline confermano, altrimenti il motivo. */
fun Elm327.clearFaults(): String? {
    // Senza una lettura certa dei giri non si cancella: a motore acceso molte centraline rifiutano o si confondono.
    val rpm = read(SENSOR_BY_PID.getValue(RPM)) ?: return tr("L'auto non risponde. Accendi il quadro senza avviare il motore.", "The car does not answer. Switch the ignition on without starting the engine.")
    if (rpm > 0) return tr("Spegni il motore e lascia acceso solo il quadro, poi riprova.", "Turn the engine off, leave only the ignition on, then try again.")
    // Con lo Stop&Start il motore è spento anche in coda: serve l'auto ferma.
    val speed = read(SENSOR_BY_PID.getValue(SPEED)) ?: return tr("Non riesco a leggere la velocità, quindi non cancello. Riprova.", "I can't read the speed, so I won't clear anything. Try again.")
    if (speed > 0) return tr("L'auto è in movimento. Fermati e riprova.", "The car is moving. Stop and try again.")
    val replies = parseFrames(send("04"))
    val working = replies.filterValues { it[0] == 0x7F && it.getOrNull(2) == 0x78 }.keys
    val refused = replies.filterValues { it[0] != 0x44 }.keys - working
    return when {
        working.isNotEmpty() -> tr("La centralina ci sta ancora lavorando. Aspetta qualche secondo, poi leggi di nuovo i guasti.", "The control unit is still working on it. Wait a few seconds, then read the faults again.")
        replies.keys.none { it in ENGINE } -> tr("Nessuna conferma dalla centralina motore. Controlla qui sotto se i guasti ci sono ancora.", "No confirmation from the engine control unit. Check below whether the faults are still there.")
        refused.isNotEmpty() -> tr("Cancellazione rifiutata dalla centralina ${refused.joinToString()}.", "Control unit ${refused.joinToString()} refused to clear the faults.")
        else -> null
    }
}

private val COMMON get() = listOf(tr("Mancate accensioni", "Misfires"), tr("Sistema carburante", "Fuel system"), tr("Componenti elettronici", "Electronic components"))
private val DIESEL get() = mapOf(
    0 to tr("Catalizzatore NMHC", "NMHC catalyst"), 1 to tr("Trattamento NOx", "NOx aftertreatment"), 3 to tr("Pressione turbo", "Boost pressure"),
    5 to tr("Sensori gas di scarico", "Exhaust gas sensors"), 6 to tr("Filtro antiparticolato (FAP)", "Particulate filter (DPF)"), 7 to "EGR",
)
private val PETROL get() = mapOf(
    0 to tr("Catalizzatore", "Catalyst"), 1 to tr("Catalizzatore riscaldato", "Heated catalyst"), 2 to tr("Vapori carburante", "Fuel vapours (EVAP)"), 3 to tr("Aria secondaria", "Secondary air"),
    5 to tr("Sonda lambda", "Oxygen sensor"), 6 to tr("Riscaldatore sonda lambda", "Oxygen sensor heater"), 7 to "EGR",
)

fun decodeReadiness(d: IntArray): Readiness {
    val (a, b, c, e) = d
    val diesel = b and 8 != 0
    val monitors = COMMON.mapIndexedNotNull { i, name ->
        if (b shr i and 1 == 1) Monitor(name, b shr (i + 4) and 1 == 0) else null
    } + (if (diesel) DIESEL else PETROL).mapNotNull { (i, name) ->
        if (c shr i and 1 == 1) Monitor(name, e shr i and 1 == 0) else null
    }
    return Readiness(diesel, a and 0x80 != 0, a and 0x7F, monitors, null, null)
}

fun Elm327.readReadiness(): Readiness? {
    val d = data(0x01)?.takeIf { it.size >= 4 } ?: return null
    fun km(pid: Int) = data(pid)?.takeIf { it.size >= 2 }?.let { it[0] * 256 + it[1] }
    return decodeReadiness(d).copy(kmSinceClear = km(0x31), kmWithLamp = km(0x21))
}
