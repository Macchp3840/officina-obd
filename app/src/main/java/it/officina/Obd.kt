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

/** Che cos'è un valore, a che serve e quando è normale. */
fun about(pid: Int): String = when (pid) {
    RPM -> tr("Quante volte al minuto gira il motore. Al minimo di solito sta tra 700 e 900.", "How many times a minute the engine turns. At idle it is usually between 700 and 900.")
    SPEED -> tr("La velocità misurata dall'auto. Il contachilometri per legge può segnare di più, mai di meno, quindi qualche km/h di differenza è normale. Quando acceleri o freni, l'app resta indietro di un attimo.", "The speed measured by the car. By law the speedometer may show more, never less, so a few km/h of difference is normal. When you accelerate or brake, the app lags a moment behind.")
    BOOST -> tr("Quanta aria in più il turbo spinge nel motore. Ad andatura tranquilla è vicina a zero, sale quando acceleri.", "How much extra air the turbo pushes into the engine. It is close to zero at an easy pace and rises when you accelerate.")
    COOLANT -> tr("La temperatura del liquido che raffredda il motore. A caldo sta di solito tra 80 e 100 °C. Se diventa arancione il motore scotta: fermati appena puoi farlo in sicurezza.", "The temperature of the liquid that cools the engine. Once warm it is usually between 80 and 100 °C. If it turns orange the engine is too hot: stop as soon as it is safe.")
    BATTERY -> tr("La tensione della batteria, misurata dall'adattatore. A motore spento circa 12-12,7 V. A motore acceso di solito 13,5-14,8 V, ma su molte auto moderne scende per qualche momento.", "The battery voltage, measured by the adapter. About 12-12.7 V with the engine off. Usually 13.5-14.8 V with the engine running, but on many modern cars it drops for a while.")
    FUEL -> tr("Quanto carburante usa il motore in questo momento, in litri all'ora. Se lasci l'acceleratore con la marcia inserita va a zero.", "How much fuel the engine is using right now, in litres per hour. If you lift off the accelerator in gear, it goes to zero.")
    INJECTED -> tr("Quanto gasolio entra nel motore a ogni iniezione. All'app serve per calcolare il consumo.", "How much diesel enters the engine at each injection. The app uses it to work out fuel use.")
    0x49 -> tr("Quanto stai premendo l'acceleratore. Su molte auto non parte da zero nemmeno a piede alzato.", "How far you are pressing the accelerator. On many cars it does not start from zero even with your foot off.")
    MANIFOLD -> tr("La pressione totale dell'aria che entra nel motore, compresa quella dell'atmosfera, circa 100 kPa. All'app serve per calcolare il turbo.", "The total pressure of the air entering the engine, including the atmosphere, about 100 kPa. The app uses it to work out the boost.")
    0x23 -> tr("La pressione con cui il carburante arriva agli iniettori. Su un diesel va da circa 250 bar al minimo a oltre 1.000 sotto sforzo.", "The pressure at which fuel reaches the injectors. On a diesel it goes from about 250 bar at idle to over 1,000 under load.")
    MAF -> tr("Quanta aria entra nel motore ogni secondo. Cresce con i giri e con l'acceleratore.", "How much air enters the engine every second. It grows with revs and with the accelerator.")
    0x0F -> tr("La temperatura dell'aria che entra nel motore. In marcia è vicina a quella esterna, da fermo sale.", "The temperature of the air entering the engine. Close to the outside temperature on the move, higher when stopped.")
    0x5C -> tr("La temperatura dell'olio. Si scalda più lentamente dell'acqua: finché è bassa conviene guidare con calma.", "The oil temperature. It warms up more slowly than the coolant: while it is low, drive gently.")
    0x46 -> tr("La temperatura dell'aria fuori, misurata dall'auto.", "The air temperature outside, measured by the car.")
    0x3C -> tr("La temperatura dei gas nel catalizzatore. È normale che arrivi a diverse centinaia di gradi.", "The gas temperature in the catalyst. Several hundred degrees is normal.")
    0x2C -> tr("Quanto la centralina vuole aprire la valvola EGR, che rimanda nel motore una parte dei gas di scarico per inquinare meno.", "How far the control unit wants to open the EGR valve, which sends part of the exhaust gas back into the engine to pollute less.")
    0x11 -> tr("Quanto è aperta la valvola che lascia passare l'aria. Su un benzina segue l'acceleratore. Su un diesel resta quasi sempre aperta: non dice quanto stai accelerando.", "How far the valve that lets air in is open. On a petrol car it follows the accelerator. On a diesel it stays almost always open: it does not tell how hard you accelerate.")
    0x2F -> tr("Quanto carburante c'è nel serbatoio, secondo l'auto.", "How much fuel is in the tank, according to the car.")
    BAROMETER -> tr("La pressione dell'aria fuori, circa 101 kPa al livello del mare. All'app serve per calcolare il turbo.", "The air pressure outside, about 101 kPa at sea level. The app uses it to work out the boost.")
    0x42 -> tr("La tensione che arriva alla centralina motore. È normale che sia vicina a quella della batteria.", "The voltage that reaches the engine control unit. It should be close to the battery voltage.")
    ECO -> tr("Mostralo solo se la tua auto ha il tasto Eco. Serve a confrontare i consumi con e senza.", "Show it only if your car has an Eco button. It lets you compare fuel use with and without it.")
    else -> ""
}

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

data class Monitor(val name: String, val ready: Boolean, val about: String)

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

/** I primi tre caratteri del telaio, che dicono solo la marca. Il resto non serve e non si tiene. */
fun Elm327.makeCode(): String? =
    ask("0902").values.firstOrNull { it.size >= 20 }?.slice(3..5)?.map(Int::toChar)?.joinToString("")

const val RENAULT = "VF1"

/** Solo marche diffuse in Europa; le altre restano senza nome. */
fun makeName(code: String?): String? = when (code) {
    RENAULT -> "Renault"; "UU1" -> "Dacia"; "VF3" -> "Peugeot"; "VF7" -> "Citroën"
    "ZFA" -> "Fiat"; "ZAR" -> "Alfa Romeo"; "ZLA" -> "Lancia"
    "WVW" -> "Volkswagen"; "WAU" -> "Audi"; "TMB" -> "Škoda"; "VSS" -> "SEAT"
    "WBA" -> "BMW"; "WMW" -> "MINI"; "WDB", "WDD" -> "Mercedes-Benz"; "W0L" -> "Opel"; "WF0" -> "Ford"
    else -> null
}

/**
 * Cerca le due letture Renault del 1.5 dCi, motore K9K, dall'elenco pubblico MeganeClubUkraine/k9k_pids (MIT):
 * 2809 = gasolio iniettato totale (pre, principale e post; la 2806 è solo la principale e darebbe consumi troppo bassi),
 * 2401 = pressione del turbo.
 * Su un'altra marca lo stesso numero può voler dire altro, quindi ci si ferma se il telaio non è Renault.
 * Se l'auto non dichiara il telaio si prova lo stesso: è una lettura, e i valori assurdi si scartano.
 */
fun Elm327.findRenault(make: String?, fuel: Boolean) {
    injection = false
    pressure = false
    if (protocol != 6 || make != null && make != RENAULT) return
    if (fuel) injection = insist { injected() } != null
    pressure = insist { turboPressure() } != null
}

private fun Elm327.renault(id: Int): Int? =
    ask("22" + "%04X".format(id)).values.firstOrNull { it.size == 5 && it[1] == id shr 8 && it[2] == id and 0xFF }?.let { it[3] * 256 + it[4] }

private fun Elm327.injected(): Double? = renault(0x2809)?.let { it / 100.0 }?.takeIf { it < 100 }

/** Pressione assoluta in kPa. Da spento vale quella dell'aria: molto meno o molto più è un'altra grandezza. */
private fun Elm327.turboPressure(): Double? = renault(0x2401)?.let { it / 10.0 }?.takeIf { it in LOWEST_DIESEL..400.0 }

/**
 * Un diesel aspira sempre a pressione vicina a quella esterna. Qualcuno dichiara la pressione del collettore (PID 0B) ma
 * risponde un numero fisso e impossibile, visto su un'auto vera: 50 kPa anche in piena accelerazione.
 */
const val LOWEST_DIESEL = 60.0

fun Elm327.falseManifold(pids: Set<Int>): Boolean =
    MANIFOLD in pids && (insist { data(MANIFOLD, any = true) }?.firstOrNull() ?: 0) < LOWEST_DIESEL

fun Elm327.read(sensor: Sensor): Double? {
    if (sensor.pid == BATTERY) return voltage()
    if (sensor.pid == INJECTED) return if (injection) injected() else null
    if (sensor.pid == MANIFOLD && pressure) return turboPressure()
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

/** Una centralina diversa da quella motore: indirizzo a cui si chiede e da cui risponde. */
class CarUnit(val name: String, val ask: String, val reply: String)

/** Dall'elenco del progetto ddt4all (GPL-3.0): su tutte le Renault e Dacia che contiene gli indirizzi sono questi. */
val UNITS get() = listOf(
    CarUnit(tr("ABS e stabilità", "ABS and stability"), "740", "760"),
    CarUnit("Airbag", "752", "772"),
    CarUnit(tr("Servosterzo", "Power steering"), "742", "762"),
    CarUnit(tr("Luci, porte e tergicristalli", "Lights, doors and wipers"), "745", "765"),
    CarUnit(tr("Cruscotto", "Dashboard"), "743", "763"),
    CarUnit(tr("Climatizzatore", "Climate control"), "744", "764"),
)

/** Su altre marche, o con indirizzi a 29 bit, dietro questi numeri c'è altro: non si chiede niente. Senza telaio la tradisce il motore Renault. */
fun Elm327.hasUnits(make: String?) = protocol == 6 && (make == RENAULT || make == "UU1" || make == null && (injection || pressure))

/** Refused = ha detto di no; Partial = ha risposto a metà, quindi potrebbero esserci guasti che non si vedono. */
enum class Reply { Complete, Refused, Partial, Silent }

class UnitReport(val unit: CarUnit, val reply: Reply, val faults: List<Pair<Fault, Boolean>>)

/**
 * Chiede i guasti alle altre centraline, una volta a testa. Sola lettura, a motore spento e auto ferma, senza aprire una
 * sessione di diagnosi: chi la pretende risponde di no, e va bene così.
 */
fun Elm327.readUnits(make: String?, progress: (Int) -> Unit = {}): List<UnitReport> {
    require(hasUnits(make))
    stillAndOff(tr("quindi non chiedo niente alle altre centraline", "so I won't ask the other control units"))?.let { throw java.io.IOException(it) }
    try {
        return UNITS.mapIndexed { i, u ->
            progress(i)
            // Un elenco lungo arriva a pezzi: il via libera deve andare a chi ha risposto, non all'indirizzo di fabbrica.
            for (cmd in listOf("ATCRA${u.reply}", "ATFCSH${u.ask}", "ATFCSD300000", "ATFCSM1"))
                if (!send(cmd).contains("OK")) throw java.io.IOException(tr("Questo adattatore non sa interrogare le altre centraline. Il motore si legge lo stesso.", "This adapter can't question the other control units. The engine can still be read."))
            val raw = send(UNIT_FAULTS, unit = u.ask)
            val d = parseFrames(raw, Regex("(${u.reply})((?:[0-9A-F]{2}){2,8})"))[u.reply]
            val list = d?.let { unitFaults(it, u.reply) }
            UnitReport(u, when {
                // Più guasti ci sono, più la risposta è lunga e facile da perdere: nel dubbio non si rassicura nessuno.
                "BUFFER" in raw || "ERROR" in raw -> Reply.Partial
                list != null -> Reply.Complete
                d != null && d.size >= 3 && d[0] == 0x7F && d[1] == 0x19 && d[2] != 0x78 -> Reply.Refused // 78 = sto ancora lavorando
                u.reply in raw -> Reply.Partial
                else -> Reply.Silent
            }, list.orEmpty())
        }
    } finally {
        init() // toglie filtro e via libera, e riporta le domande a tutti
        use(6)
        // Di nuovo a mano, se l'adattatore avesse ignorato il ripristino: resterebbe a parlare col climatizzatore.
        set("ATSH7DF")
        set("ATAR")
        send("ATFCSM0")
    }
}

/** Da "59 02 maschera" e poi quattro byte a guasto. Vero = presente o confermato, falso = in attesa. null se non è un elenco intero. */
internal fun unitFaults(d: IntArray, ecu: String): List<Pair<Fault, Boolean>>? {
    if (d.size < 3 || d[0] != 0x59 || d[1] != 2 || (d.size - 3) % 4 != 0) return null
    return d.drop(3).chunked(4).filter { it[3] and 0x0D != 0 && it.take(3).any { b -> b != 0 } }
        .map { (a, b, c, state) -> Fault(faultCode(a, b) + "-%02X".format(c), ecu) to (state and 0x09 != 0) }.distinct()
}

/** null se l'auto è ferma a motore spento, altrimenti il motivo per fermarsi. Senza una lettura certa non si procede. */
private fun Elm327.stillAndOff(so: String): String? {
    val rpm = read(SENSOR_BY_PID.getValue(RPM)) ?: return tr("L'auto non risponde. Accendi il quadro senza avviare il motore.", "The car does not answer. Switch the ignition on without starting the engine.")
    if (rpm > 0) return tr("Spegni il motore e lascia acceso solo il quadro, poi riprova.", "Turn the engine off, leave only the ignition on, then try again.")
    // Con lo Stop&Start il motore è spento anche in coda: serve l'auto ferma.
    val speed = read(SENSOR_BY_PID.getValue(SPEED)) ?: return tr("Non riesco a leggere la velocità, $so. Riprova.", "I can't read the speed, $so. Try again.")
    return if (speed > 0) tr("L'auto è in movimento. Fermati e riprova.", "The car is moving. Stop and try again.") else null
}

/** Cancella errori e spia, un solo tentativo. Torna null se tutte le centraline confermano, altrimenti il motivo. */
fun Elm327.clearFaults(): String? {
    // A motore acceso molte centraline rifiutano la cancellazione o si confondono.
    stillAndOff(tr("quindi non cancello", "so I won't clear anything"))?.let { return it }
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

private class Check(val name: String, val about: String)

private val COMMON get() = listOf(
    Check(tr("Accensione dei cilindri", "Cylinder firing"), tr("Che ogni cilindro bruci il carburante a ogni giro.", "That every cylinder burns its fuel at every turn.")),
    Check(tr("Sistema carburante", "Fuel system"), tr("Che al motore arrivi la giusta quantità di carburante.", "That the engine gets the right amount of fuel.")),
    Check(tr("Sensori e cavi del motore", "Engine sensors and wiring"), tr("Che i sensori collegati alla centralina motore rispondano con valori credibili.", "That the sensors wired to the engine control unit give believable values.")),
)
private val EGR get() = Check(tr("Valvola EGR", "EGR valve"), tr("Rimanda nel motore una parte dei gas di scarico, per inquinare meno.", "Sends part of the exhaust gas back into the engine, to pollute less."))
private val DIESEL get() = mapOf(
    0 to Check(tr("Catalizzatore", "Catalyst"), tr("Elimina il carburante non bruciato dai gas di scarico.", "Removes unburnt fuel from the exhaust gas.")),
    1 to Check(tr("Riduzione degli NOx", "NOx reduction"), tr("Riduce gli ossidi di azoto, tipici dei diesel.", "Cuts nitrogen oxides, typical of diesels.")),
    3 to Check(tr("Pressione del turbo", "Boost pressure"), tr("Che il turbo dia la pressione che la centralina chiede.", "That the turbo delivers the pressure the control unit asks for.")),
    5 to Check(tr("Sensori dei gas di scarico", "Exhaust gas sensors"), tr("Misurano che cosa esce dallo scarico.", "They measure what comes out of the exhaust.")),
    6 to Check(tr("Filtro antiparticolato (FAP)", "Particulate filter (DPF)"), tr("Trattiene la fuliggine e la brucia quando si riempie.", "Traps soot and burns it off when it fills up.")),
    7 to EGR,
)
private val PETROL get() = mapOf(
    0 to Check(tr("Catalizzatore", "Catalyst"), tr("Ripulisce i gas di scarico.", "Cleans the exhaust gas.")),
    1 to Check(tr("Catalizzatore riscaldato", "Heated catalyst"), tr("Che si scaldi in fretta dopo l'avviamento.", "That it warms up quickly after starting.")),
    2 to Check(tr("Vapori del serbatoio (EVAP)", "Fuel tank vapours (EVAP)"), tr("Che i vapori di benzina non escano nell'aria.", "That petrol vapours don't escape into the air.")),
    3 to Check(tr("Aria secondaria", "Secondary air"), tr("Aria soffiata nello scarico a motore freddo, per inquinare meno.", "Air blown into the exhaust when the engine is cold, to pollute less.")),
    5 to Check(tr("Sonda lambda", "Oxygen sensor"), tr("Misura l'ossigeno nello scarico per regolare il carburante.", "Measures oxygen in the exhaust to adjust the fuel.")),
    6 to Check(tr("Riscaldatore della sonda lambda", "Oxygen sensor heater"), tr("Scalda la sonda, che da fredda non misura bene.", "Warms the sensor, which reads badly when cold.")),
    7 to EGR,
)

fun decodeReadiness(d: IntArray): Readiness {
    val (a, b, c, e) = d
    val diesel = b and 8 != 0
    val monitors = COMMON.mapIndexedNotNull { i, c ->
        if (b shr i and 1 == 1) Monitor(c.name, b shr (i + 4) and 1 == 0, c.about) else null
    } + (if (diesel) DIESEL else PETROL).mapNotNull { (i, check) ->
        if (c shr i and 1 == 1) Monitor(check.name, e shr i and 1 == 0, check.about) else null
    }
    return Readiness(diesel, a and 0x80 != 0, a and 0x7F, monitors, null, null)
}

fun Elm327.readReadiness(): Readiness? {
    val d = data(0x01)?.takeIf { it.size >= 4 } ?: return null
    fun km(pid: Int) = data(pid)?.takeIf { it.size >= 2 }?.let { it[0] * 256 + it[1] }
    return decodeReadiness(d).copy(kmSinceClear = km(0x31), kmWithLamp = km(0x21))
}
