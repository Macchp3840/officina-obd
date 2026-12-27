package it.officina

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
fun Elm327.snapshot(ids: Collection<String>? = null, passes: Int = 2, quietMs: Long = 400, go: () -> Boolean = { true }): Map<String, String> {
    check(protocol == 6) { tr("La prova Eco funziona solo sulle auto con messaggi a 11 bit", "The Eco test only works on cars with 11-bit messages") }
    try {
        set("ATCAF0")
        val wanted = ids ?: buildSet {
            set("ATCM700")
            for (group in 0..7) {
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
        return buildMap {
            repeat(passes) { pass ->
                val start = System.nanoTime()
                for (id in wanted.distinct().sorted()) {
                    if (!go()) return@buildMap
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
    step == 0 -> tr("Ferma l'auto in un posto sicuro e tira il freno a mano. La spia ECO sul cruscotto deve essere spenta.", "Park somewhere safe and pull the handbrake. The ECO light on the dashboard must be off.")
    step % 2 == 1 -> tr("Premi il tasto Eco: la spia ECO deve accendersi.", "Press the Eco button: the ECO light must come on.")
    else -> tr("Premi di nuovo il tasto: la spia ECO deve spegnersi.", "Press the button again: the ECO light must go off.")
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

    fun listen() = scope.launch {
        busy = true
        problem = null
        Session.ask {
            // Si controlla a ogni passo: la prova chiede di guardare il cruscotto e premere tasti.
            if (read(SENSOR_BY_PID.getValue(SPEED)) != 0.0) tr("La prova si fa solo ad auto ferma, e la velocità non risulta zero.", "This test only runs with the car stopped, and the speed does not read zero.") else {
                val eco = step % 2 == 1
                val bits = snapshot(when (step) { 0 -> null; 1 -> off.keys; else -> candidates.map { it.id } }, if (step < 2) 2 else 4, go = go::get)
                if (step == 0) off = bits
                else candidates = if (step == 1) ecoCandidates(off, bits) else candidates.confirmedBy(bits, eco)
                if (go.get()) when {
                    off.isEmpty() -> end = tr("Non si può", "Not possible") to tr("Dalla presa di quest'auto non passano i messaggi tra le centraline. L'Eco si segna a mano in Dal vivo.", "This car's socket does not carry the messages between control units. Mark Eco by hand in Live.")
                    step > 0 && candidates.isEmpty() -> end = tr("Non trovato", "Not found") to tr("Nessun messaggio segue il tasto Eco. Puoi ripetere la prova, oppure segnarlo a mano in Dal vivo.", "No message follows the Eco button. You can repeat the test, or mark it by hand in Live.")
                    // Si finisce sempre con Eco acceso, così l'ultima verifica ha un valore certo da ritrovare.
                    !eco || step + 1 < ENOUGH || step + 1 < MOST && candidates.distinctBy { it.id }.size > 1 -> step++
                    else -> {
                        // Ultima verifica: deve funzionare anche in mezzo alle letture normali.
                        // Tra più messaggi vince quello in cui cambiano meno bit: una misura che varia con l'Eco ne muove tanti.
                        val signal = candidates.groupBy { it.id }.values.sortedBy { it.size }.flatten().firstOrNull { readEco(it) == true }
                        end = if (signal != null && supportedPids().isNotEmpty()) {
                            Session.setEcoSignal(context, signal)
                            tr("Trovato", "Found") to tr("Il tasto Eco si legge nel messaggio ${signal.id}. Controlla che in Dal vivo segua la spia ECO, e in marcia fallo guardare a un passeggero. Se sbaglia, tocca Dimentica.", "The Eco button shows in message ${signal.id}. Check in Live that it follows the ECO light, and let a passenger check it while driving. If it gets it wrong, tap Forget.")
                        } else tr("Trovato, ma non basta", "Found, but not usable") to tr("Il segnale c'è, però l'adattatore non riesce ad ascoltarlo insieme agli altri dati. L'Eco si segna a mano in Dal vivo.", "The signal is there, but the adapter can't listen to it along with the other data. Mark Eco by hand in Live.")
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
        else Button(if (busy) tr("Ascolto, lascia tutto così", "Listening, leave everything as is") else if (step % 2 == 1) tr("La spia è accesa, ascolta", "The light is on, listen") else tr("La spia è spenta, ascolta", "The light is off, listen"), main = true, enabled = !busy) { listen() }
    }) {
        if (result != null) {
            Heading(result.first, result.second)
            return@Page
        }
        Heading(tr("Riconosci l'Eco", "Recognise Eco"), if (step < ENOUGH) tr("Passo ${step + 1} di $ENOUGH", "Step ${step + 1} of $ENOUGH") else tr("Passo ${step + 1}, seguono il tasto più messaggi: ne serve ancora qualcuno", "Step ${step + 1}, several messages follow the button: a few more are needed"))
        Text(if (busy) tr("Può servire un minuto. Non toccare il tasto Eco e non muovere l'auto.", "This can take a minute. Don't touch the Eco button and don't move the car.") else instruction(step), color = palette.primary, style = Body)
        problem?.let { Text(it, Modifier.padding(top = 20.dp), palette.alert, style = Small) }
        Text(tr("L'app ascolta i messaggi che le centraline si scambiano già da sole, senza dare comandi all'auto.", "The app listens to messages the control units already exchange, without giving the car any command."), Modifier.padding(top = 20.dp), palette.secondary, style = Small)
    }
}
