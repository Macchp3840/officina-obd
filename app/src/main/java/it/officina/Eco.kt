package it.officina

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Riconoscere il tasto Eco. Nessun elenco pubblico dice dove si legge, quindi lo si cerca: si ascoltano i
 * messaggi che le centraline si scambiano da sole, con Eco spento e acceso, e si tiene il bit che segue il tasto.
 * [bit] si conta dal primo del primo byte, [on] è il suo valore con Eco acceso.
 */
data class EcoSignal(val id: String, val bit: Int, val on: Boolean) {
    override fun toString() = "$id:$bit:$on"

    companion object {
        fun parse(s: String?): EcoSignal? = s?.split(':')?.takeIf { it.size == 3 }?.let { (id, bit, on) -> EcoSignal(id, bit.toInt(), on == "true") }
    }
}

private val BROADCAST = Regex("([0-7][0-9A-F]{2})((?:[0-9A-F]{2}){1,8})")

/** Per ogni messaggio ascoltato i suoi bit, con '?' dove il valore è cambiato durante l'ascolto. */
fun steadyBits(raw: String): Map<String, String> =
    lines(raw).mapNotNull { BROADCAST.matchEntire(it)?.destructured }.groupBy({ (id) -> id }, { (_, data) -> data }).mapValues { (_, all) ->
        val longest = all.maxOf { it.length } // una riga tagliata a metà è più corta
        all.filter { it.length == longest }.map { hex -> hex.map { it.digitToInt(16).toString(2).padStart(4, '0') }.joinToString("") }
            .reduce(::merge)
    }

private fun merge(a: String, b: String) = if (a.length != b.length) maxOf(a, b, compareBy { it.length }) else String(CharArray(a.length) { if (a[it] == b[it]) a[it] else '?' })

/**
 * Fotografa i messaggi in giro, tutti o solo [ids], uno alla volta perché l'adattatore non regge la rete intera.
 * Ripassa [passes] volte a distanza di secondi: contatori e misure lente sembrano fermi in un ascolto solo.
 * Non trasmette niente all'auto. Alla fine riporta l'adattatore alle letture normali.
 */
fun Elm327.snapshot(ids: Collection<String>? = null, passes: Int = 2, quietMs: Long = 400, progress: (Float) -> Unit = {}, go: () -> Boolean = { true }): Map<String, String> {
    check(protocol == 6) { tr("La prova Eco funziona solo sulle auto con messaggi a 11 bit", "The Eco test only works on cars with 11-bit messages") }
    try {
        set("ATCAF0")
        val wanted = ids ?: buildSet {
            set("ATCM700")
            for (group in 0..7) {
                progress(group / 8f * SEARCH)
                set("ATCF${group}00")
                var nothingNew = 0
                for (turn in 0 until 15) {
                    val before = size
                    addAll(steadyBits(listen(quietMs, 500)).keys)
                    nothingNew = if (size == before) nothingNew + 1 else 0
                    if (nothingNew == 3 || !go()) break
                }
            }
        }
        val from = if (ids == null) SEARCH else 0f
        val list = wanted.distinct().sorted()
        return buildMap {
            repeat(passes) { pass ->
                val start = System.nanoTime()
                for ((i, id) in list.withIndex()) {
                    if (!go()) return@buildMap
                    progress(from + (1 - from) * (pass * list.size + i) / (passes * list.size))
                    set("ATCRA$id")
                    // Alcuni messaggi passano una volta al secondo: tre volte la pausa bastano a sentirli.
                    steadyBits(listen(quietMs * 3, 4))[id]?.let { put(id, get(id)?.let { before -> merge(before, it) } ?: it) }
                }
                val pause = quietMs * 5 - (System.nanoTime() - start) / 1_000_000
                if (pass < passes - 1 && pause > 0) Thread.sleep(pause)
            }
        }
    } finally {
        init()
        use(6)
    }
}

/** Quanta parte del primo ascolto se ne va a scoprire quali messaggi esistono. */
private const val SEARCH = 0.3f

/** I bit fermi in entrambe le fotografie ma con valore opposto. */
fun ecoCandidates(off: Map<String, String>, on: Map<String, String>): List<EcoSignal> = off.flatMap { (id, a) ->
    val b = on[id]?.takeIf { it.length == a.length } ?: return@flatMap emptyList()
    a.indices.filter { a[it] != '?' && b[it] != '?' && a[it] != b[it] }.map { EcoSignal(id, it, b[it] == '1') }
}

private fun EcoSignal.read(bits: Map<String, String>): Boolean? = when (bits[id]?.getOrNull(bit)) { '1' -> on; '0' -> !on; else -> null }

fun List<EcoSignal>.confirmedBy(bits: Map<String, String>, eco: Boolean) = filter { it.read(bits) == eco }

/** Eco acceso o spento adesso, null se il messaggio non si è sentito. Ascolta un istante e torna alle letture normali. */
fun Elm327.readEco(signal: EcoSignal): Boolean? {
    set("ATCAF0")
    set("ATCRA${signal.id}")
    val eco = signal.read(steadyBits(listen(1200, 1)))
    set("ATAR")
    set("ATCAF1")
    return eco
}

/**
 * Dal sesto passo ci si ferma appena resta un messaggio solo: fermandosi prima, un bit a caso può sembrare quello giusto.
 * Dopo l'ottavo più messaggi seguono davvero il tasto.
 */
private const val ENOUGH = 6
private const val MOST = 8

private fun instruction(step: Int) = when {
    step == 0 -> tr("1. Ferma l'auto all'aperto, in folle e con il freno a mano tirato.\n2. Lascia il motore acceso e disattiva lo Stop&Start, se c'è.\n3. Controlla che la spia ECO sul cruscotto sia spenta.", "1. Stop the car outdoors, in neutral, with the handbrake on.\n2. Keep the engine running and turn Stop&Start off, if there is one.\n3. Check that the ECO light on the dashboard is off.")
    step % 2 == 1 -> tr("Premi il tasto Eco. Quando la spia ECO si accende, tocca il pulsante qui sotto.", "Press the Eco button. When the ECO light comes on, tap the button below.")
    else -> tr("Premi di nuovo il tasto Eco. Quando la spia ECO si spegne, tocca il pulsante qui sotto.", "Press the Eco button again. When the ECO light goes off, tap the button below.")
}

@Composable
fun EcoScreen(close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val go = remember { AtomicBoolean(true) }
    DisposableEffect(Unit) { onDispose { go.set(false) } } // chi esce a metà non lascia l'adattatore occupato
    var step by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf<Pair<String, String>?>(null) }
    var off by remember { mutableStateOf(emptyMap<String, String>()) }
    var candidates by remember { mutableStateOf(emptyList<EcoSignal>()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableFloatStateOf(0f) }

    fun listen() = scope.launch {
        busy = true
        done = 0f
        problem = null
        Session.ask {
            // Si controlla a ogni passo: la prova chiede di guardare il cruscotto e premere tasti.
            if (read(SENSOR_BY_PID.getValue(SPEED)) != 0.0) tr("La prova si fa solo ad auto ferma, e la velocità non risulta zero.", "This test only runs with the car stopped, and the speed does not read zero.") else {
                val eco = step % 2 == 1
                val bits = snapshot(when (step) { 0 -> null; 1 -> off.keys; else -> candidates.map { it.id } }, if (step < 2) 2 else 4, progress = { done = it }, go = go::get)
                if (step == 0) off = bits
                else candidates = if (step == 1) ecoCandidates(off, bits) else candidates.confirmedBy(bits, eco)
                if (go.get()) when {
                    off.isEmpty() -> end = tr("Non si può", "Not possible") to tr("Su quest'auto il segnale del tasto Eco non arriva alla presa di diagnosi. Puoi segnarlo a mano in Dal vivo.", "On this car the Eco button signal does not reach the diagnostic socket. You can mark it by hand in Live.")
                    step > 0 && candidates.isEmpty() -> end = tr("Non trovato", "Not found") to tr("Nessun segnale cambia insieme al tasto Eco. Se durante l'ascolto hai toccato qualcosa, ripeti la prova. Altrimenti segnalo a mano in Dal vivo.", "No signal changes together with the Eco button. If you touched anything while the app was listening, repeat the test. Otherwise mark it by hand in Live.")
                    // Si finisce sempre con Eco acceso, così l'ultima verifica ha un valore certo da ritrovare.
                    !eco || step + 1 < ENOUGH || step + 1 < MOST && candidates.distinctBy { it.id }.size > 1 -> step++
                    else -> {
                        // Ultima verifica: deve funzionare anche in mezzo alle letture normali.
                        // Tra più messaggi vince quello in cui cambiano meno bit: una misura che varia con l'Eco ne muove tanti.
                        val signal = candidates.groupBy { it.id }.values.sortedBy { it.size }.flatten().firstOrNull { readEco(it) == true }
                        end = if (signal != null && supportedPids().isNotEmpty()) {
                            Session.setEcoSignal(context, signal)
                            choose(context, ECO, true)
                            tr("Trovato", "Found") to tr("Da ora l'app sa da sola se l'Eco è acceso. In Dal vivo può cambiare qualche secondo dopo la spia: è normale.\n\nSegnale trovato: messaggio ${signal.id}.", "From now on the app knows by itself whether Eco is on. In Live it can change a few seconds after the light: this is normal.\n\nSignal found: message ${signal.id}.")
                        } else tr("Trovato, ma non basta", "Found, but not usable") to tr("Il segnale c'è, ma questo adattatore non riesce a seguirlo mentre legge gli altri dati. Puoi segnarlo a mano in Dal vivo.", "The signal is there, but this adapter can't follow it while reading the other data. You can mark it by hand in Live.")
                    }
                }
                null
            }
        }.onSuccess { problem = it }.onFailure { problem = tr("Prova interrotta: ${it.message}", "Test interrupted: ${it.message}") }
        busy = false
    }

    val result = end
    Page({
        if (result != null) Button(tr("Torna a Dal vivo", "Back to Live"), main = true, onClick = close)
        else Button(
            if (busy) tr("Ascolto, ${(done * 100).toInt()}%", "Listening, ${(done * 100).toInt()}%")
            else if (step % 2 == 1) tr("La spia ECO è accesa", "The ECO light is on")
            else if (step == 0) tr("È tutto pronto, la spia è spenta", "All set, the light is off") else tr("La spia ECO è spenta", "The ECO light is off"),
            main = true, enabled = !busy,
        ) { listen() }
    }) {
        if (result != null) {
            Heading(result.first, result.second)
            return@Page
        }
        Heading(tr("Trova il tasto Eco", "Find the Eco button"), if (step < ENOUGH) tr("Passo ${step + 1} di $ENOUGH", "Step ${step + 1} of $ENOUGH") else tr("Passo ${step + 1}, un controllo in più per essere sicuri", "Step ${step + 1}, one more check to be sure"))
        if (step == 0 && !busy) Text(tr("L'app cerca il segnale del tasto Eco tra quelli che l'auto si scambia da sola. Ti farà premere il tasto più volte e ogni volta ascolterà. Ci vogliono circa 10 minuti, una volta sola.", "The app looks for the Eco button signal among those the car exchanges by itself. It will ask you to press the button several times, and listen each time. It takes about 10 minutes, only once."), Modifier.padding(bottom = 20.dp), palette.secondary, style = Small)
        Text(if (busy) tr("Sto ascoltando. Non toccare niente: tasti, luci, clima, volante e pedali restano fermi.", "Listening. Don't touch anything: leave buttons, lights, climate, steering wheel and pedals alone.") else instruction(step), color = palette.primary, style = Body)
        if (busy) Progress(done)
        // Prima passo per passo, poi quanto manca alla fine della prova.
        else if (step in 1 until ENOUGH) Progress(step / ENOUGH.toFloat())
        problem?.let { Text(it, Modifier.padding(top = 20.dp), palette.alert, style = Small) }
        Text(tr("L'app ascolta soltanto: non dà nessun comando all'auto.", "The app only listens: it gives the car no command."), Modifier.padding(top = 20.dp), palette.secondary, style = Small)
    }
}
