package it.officina

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Tutto ciò che può uscire verso l'adattatore e l'auto. Sicurezza: solo impostazioni dell'adattatore (AT), letture
 * dello standard OBD2 (servizi 01, 02, 03, 07, 09), due letture Renault (servizio 22: gasolio iniettato e pressione del
 * turbo), la domanda "che guasti hai?" alle altre centraline Renault (servizio 19, senza aprire sessioni) e l'unica
 * scrittura voluta, 04 = cancella guasti emissioni. Il PID 04 (carico motore) è escluso apposta: è l'unica lettura che,
 * perso il primo byte, diventerebbe quella cancellazione.
 * Restano fuori i servizi che comandano attuatori, cambiano configurazioni o riprogrammano centraline.
 */
/** Guasti confermati, presenti o in attesa di una centralina, con il loro stato. */
const val UNIT_FAULTS = "1902AF"
/** Indirizzi delle centraline in [UNITS]; il motore no, per lui c'è il servizio 03. */
private const val OTHERS = "(740|742|743|744|745|752)"

private val ALLOWED = Regex("AT(Z|E0|L0|S0|H1|[ST]P[67]|SH7DF|SH7E0|(SH|FCSH)$OTHERS|FCSD300000|FCSM[01]|RV|CAF[01]|CM700|CF[0-7]00|CRA[0-7][0-9A-F]{2}|AR)|01(?!04)[0-9A-F]{2}|02(?!04)[0-9A-F]{2}00|03|07|0902|222809|222401|$UNIT_FAULTS|04")

/** Dialogo con l'adattatore: si scrive un comando di testo, si legge fino al ">" . Non è thread-safe. */
class Elm327(private val input: InputStream, private val output: OutputStream) {

    /**
     * Vero finché manca il ">" del comando precedente. Scrivere adesso interromperebbe l'adattatore, che scarta i primi
     * caratteri: all'auto arriverebbe un comando diverso da quello controllato ("0104" potrebbe diventare "04").
     */
    private var waiting = false
    private var header = "7DF"

    /**
     * Vero finché l'adattatore non conferma ATCAF1, cioè che è lui a mettere la lunghezza davanti ai messaggi. Senza, i
     * byte partono così come sono e una lettura può essere capita dall'auto come un altro servizio.
     */
    private var unformatted = true

    /** 6 = CAN 11 bit, 7 = CAN 29 bit, null finché l'auto non ha risposto. */
    var protocol: Int? = null

    /** Errori di rete di fila: succede con la velocità sbagliata, e su alcune auto a quadro spento. */
    var canErrors = 0
        private set

    /** L'auto accetta la lettura Renault del gasolio iniettato (vedi [findRenault]). */
    var injection = false

    /** L'auto accetta la lettura Renault della pressione del turbo. */
    var pressure = false

    /** Prepara l'adattatore. Lancia IOException se non risponde come un ELM327. */
    fun init() {
        header = "7DF" // ATZ riporta l'adattatore ai valori di fabbrica
        if (!send("ATZ").contains("ELM")) send("ATZ") // la prima risposta può essere il resto di un comando interrotto
        for (cmd in listOf("ATE0", "ATL0", "ATS0", "ATH1", "ATCAF1")) set(cmd)
    }

    /**
     * Impostazione dell'adattatore: se non risponde OK non si scrive più niente e bisogna ricollegarsi, meglio che parlare
     * all'auto nel modo sbagliato.
     */
    fun set(cmd: String) {
        val reply = send(cmd)
        if (reply.contains("OK")) return
        waiting = true
        throw IOException(tr("L'adattatore non accetta il comando $cmd (risposta: ${reply.trim()})", "The adapter rejects the command $cmd (reply: ${reply.trim()})"))
    }

    /** TP non riscrive ogni volta la memoria dell'adattatore; SP per i cloni che non lo conoscono. */
    fun use(protocol: Int) {
        if (!send("ATTP$protocol").contains("OK")) set("ATSP$protocol")
    }

    private fun drain() = buildString { while (input.available() > 0) append(input.read().toChar()) }

    private fun restarted(reply: CharSequence) = reply.contains("ELM") || reply.contains("RESET")

    /**
     * Un calo di tensione all'avviamento può riavviare l'adattatore: lo tradiscono il suo messaggio d'apertura o un ">" non
     * richiesto. Ha perso le impostazioni, quindi si resta fermi (waiting) finché non ci si ricollega.
     */
    private fun checkAlive(restarted: Boolean) {
        if (restarted) throw IOException(tr("L'adattatore si è riavviato", "The adapter restarted"))
    }

    /** [unit]: la centralina a cui chiedere i guasti con [UNIT_FAULTS], l'unica domanda che esce verso quelle. */
    fun send(cmd: String, timeoutMs: Long = 10_000, unit: String? = null): String {
        require((cmd == UNIT_FAULTS) == (unit != null))
        require(ALLOWED.matches(cmd)) { tr("Comando non ammesso: $cmd", "Command not allowed: $cmd") }
        if (cmd == "ATZ" || cmd == "ATCAF0") unformatted = true
        if (!cmd.startsWith("AT")) {
            if (unformatted) throw IOException(tr("L'adattatore non è pronto per parlare all'auto", "The adapter is not ready to talk to the car"))
            // Le letture Renault vanno solo alla centralina motore, tutto il resto a tutte come vuole lo standard.
            val to = unit ?: if (cmd.startsWith("22")) "7E0" else "7DF"
            if (to != header) set("ATSH$to")
        }
        if (waiting) throw IOException(tr("L'adattatore è fermo sul comando precedente", "The adapter is stuck on the previous command"))
        val leftovers = drain()
        waiting = true
        if (cmd != "ATZ") checkAlive(leftovers.contains('>') || restarted(leftovers))
        output.write("$cmd\r".toByteArray(Charsets.US_ASCII))
        output.flush()
        val reply = StringBuilder()
        val deadline = System.nanoTime() + timeoutMs * 1_000_000
        // La lettura Bluetooth si blocca per sempre se l'adattatore si pianta: per questo si guarda available().
        while (System.nanoTime() < deadline) {
            if (input.available() <= 0) {
                Thread.sleep(2)
                continue
            }
            when (val b = input.read()) {
                -1 -> throw IOException(tr("Connessione chiusa dall'adattatore", "The adapter closed the connection"))
                0 -> Unit // gli ELM327 possono infilare byte nulli
                '>'.code -> {
                    if (cmd != "ATZ") checkAlive(restarted(reply))
                    waiting = false
                    if (cmd == "ATCAF1" && reply.contains("OK")) unformatted = false
                    // Si segue qui, non dove si chiede: così nessun comando può partire verso l'indirizzo di prima.
                    if (cmd.startsWith("ATSH")) header = if (reply.contains("OK")) cmd.drop(4) else ""
                    return reply.toString()
                }
                else -> reply.append(b.toChar())
            }
        }
        throw IOException(tr("L'adattatore non risponde", "The adapter does not answer"))
    }

    /**
     * Ascolta i messaggi che le centraline si scambiano, senza trasmettere sulla rete dell'auto. Finisce dopo [ms] o
     * [frames] righe. Un carattere qualsiasi ferma l'ascolto: è l'unico caso in cui si scrive prima del ">".
     */
    fun listen(ms: Long, frames: Int): String {
        if (waiting) throw IOException(tr("L'adattatore è fermo sul comando precedente", "The adapter is stuck on the previous command"))
        val leftovers = drain()
        waiting = true
        checkAlive(leftovers.contains('>') || restarted(leftovers))
        output.write("ATMA\r".toByteArray(Charsets.US_ASCII))
        output.flush()
        val reply = StringBuilder()
        var rows = 0
        var stopped = false
        var deadline = System.nanoTime() + ms * 1_000_000
        while (true) {
            if (System.nanoTime() > deadline || !stopped && rows >= frames) {
                if (stopped) throw IOException(tr("L'adattatore non smette di ascoltare", "The adapter will not stop listening"))
                output.write(' '.code) // se non venisse scartato, uno spazio davanti al comando dopo non cambia niente
                output.flush()
                stopped = true
                deadline = System.nanoTime() + 2_000_000_000
            }
            if (input.available() <= 0) {
                Thread.sleep(2)
                continue
            }
            when (val b = input.read()) {
                -1 -> throw IOException(tr("Connessione chiusa dall'adattatore", "The adapter closed the connection"))
                0 -> Unit
                '>'.code -> {
                    Thread.sleep(50) // qualche clone manda un secondo ">" dopo lo stop
                    checkAlive(restarted(reply.append(drain())))
                    waiting = false
                    return reply.toString()
                }
                else -> { if (b == 13) rows++; reply.append(b.toChar()) }
            }
        }
    }

    /** Richiesta OBD: le risposte positive, per centralina (vedi [ENGINE]). Vuoto se nessuno risponde. */
    fun ask(request: String): Map<String, IntArray> {
        val service = request.take(2).toInt(16) + 0x40
        val raw = send(request)
        canErrors = if ("CAN ERROR" in raw) canErrors + 1 else 0
        return parseFrames(raw).filterValues { it.firstOrNull() == service }.toSortedMap()
    }

    /** Tensione della batteria misurata dall'adattatore, es. "12.4V". */
    fun voltage(): Double? = Regex("""\d+\.\d+""").find(send("ATRV"))?.value?.toDoubleOrNull()
}

/** Intestazione a 11 bit ("7E8") o a 29 bit ("18DAF110"), poi da 2 a 8 byte. */
private val FRAME = Regex("(7E[89A-F]|18DAF1[0-9A-F]{2})((?:[0-9A-F]{2}){2,8})")

/** Le intestazioni con cui di norma risponde la centralina motore. */
val ENGINE = setOf("7E8", "18DAF110")

internal fun lines(raw: String) = raw.split('\r', '\n').map { l -> l.filterNot(Char::isWhitespace) }

/** Le centraline che si sono fatte sentire, anche con un messaggio incompleto. */
fun heard(raw: String): Set<String> = lines(raw).mapNotNull { FRAME.matchEntire(it)?.groupValues?.get(1) }.toSet()

/** Ricompone i messaggi ISO-TP per centralina. Un messaggio incompleto viene scartato, mai mostrato a metà. */
fun parseFrames(raw: String, frame: Regex = FRAME): Map<String, IntArray> {
    class Message(val length: Int, val data: MutableList<Int>, var next: Int = 1)

    val messages = LinkedHashMap<String, Message>()
    for (line in lines(raw)) {
        val (ecu, bytes) = frame.matchEntire(line)?.destructured ?: continue
        val b = bytes.chunked(2).map { it.toInt(16) }
        when (b[0] shr 4) {
            0 -> messages[ecu] = Message(b[0] and 0xF, b.drop(1).toMutableList())
            1 -> messages[ecu] = Message((b[0] and 0xF shl 8) or b[1], b.drop(2).toMutableList())
            2 -> messages[ecu]?.let {
                if (b[0] and 0xF == it.next and 0xF) {
                    it.data += b.drop(1)
                    it.next++
                } else {
                    messages.remove(ecu)
                }
            }
        }
    }
    return messages.filterValues { it.length > 0 && it.data.size >= it.length }
        .mapValues { (_, m) -> m.data.take(m.length).toIntArray() }
}
