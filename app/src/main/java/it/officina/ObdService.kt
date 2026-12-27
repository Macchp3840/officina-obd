package it.officina

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** Silent = l'adattatore c'è ma l'auto tace: di solito il quadro è spento. */
enum class Status { Off, Connecting, Silent, On }

/** Stato condiviso tra servizio e schermate. */
object Session {
    val status: StateFlow<Status> get() = _status
    val error: StateFlow<String?> get() = _error
    val values: StateFlow<Map<Int, Double>> get() = _values
    val recordingSince: StateFlow<Long?> get() = _recordingSince
    val readiness: StateFlow<Readiness?> get() = _readiness
    /** Tasto Eco acceso, segnato a mano o letto dall'auto; null = non si sa, e nel viaggio resta vuoto. */
    val eco: StateFlow<Boolean?> get() = _eco
    /** Le prime tre lettere del telaio dell'auto collegata (vedi [makeName]). */
    val make: StateFlow<String?> get() = _make

    internal val _status = MutableStateFlow(Status.Off)
    internal val _error = MutableStateFlow<String?>(null)
    internal val _values = MutableStateFlow<Map<Int, Double>>(emptyMap())
    internal val _recordingSince = MutableStateFlow<Long?>(null)
    internal val _readiness = MutableStateFlow<Readiness?>(null)
    internal val _eco = MutableStateFlow<Boolean?>(null)
    internal val _make = MutableStateFlow<String?>(null)

    /** Dove si legge il tasto Eco, se la prova guidata l'ha trovato. shortcut: uno solo, da legare al telaio se si usano più auto. */
    val ecoSignal: StateFlow<EcoSignal?> get() = _ecoSignal
    internal val _ecoSignal = MutableStateFlow<EcoSignal?>(null)
    /** Ascolti dell'Eco che hanno fatto cadere il collegamento: da [MAX_ECO_FAILURES] in poi si segna a mano. */
    internal val ecoFailures = MutableStateFlow(0)

    /** null = dimentica: si torna a segnarla a mano. */
    fun setEcoSignal(context: Context, signal: EcoSignal?) {
        _ecoSignal.value = signal
        _eco.value = null
        ecoFailures.value = 0
        prefs(context).edit().putString("segnaleEco", signal?.toString()).apply()
    }

    /** Vale solo per questo collegamento: ricordarlo farebbe segnare viaggi sbagliati. */
    fun setEco(on: Boolean?) { _eco.value = on }

    internal val lock = Mutex() // un solo comando alla volta verso l'adattatore
    internal var elm: Elm327? = null

    /** Esegue una richiesta dell'utente tra una lettura e l'altra dei sensori. */
    suspend fun <T> ask(block: Elm327.() -> T): Result<T> = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching { (elm ?: throw IOException(tr("Adattatore non collegato", "Adapter not connected"))).block() }
        }
    }

    suspend fun loadReadiness(): Result<Readiness?> = ask { readReadiness() }.onSuccess { _readiness.value = it }
}

internal const val MAX_ECO_FAILURES = 2

fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("officina", Context.MODE_PRIVATE)

fun tripsDir(context: Context) = File(context.filesDir, "viaggi")

@SuppressLint("MissingPermission") // il permesso Bluetooth si chiede in MainActivity prima di avviare il servizio
class ObdService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var socket: BluetoothSocket? = null
    private var started = false
    @Volatile private var alive = true
    // Non ripartono quando ci si ricollega: con il Bluetooth che va e viene l'auto spenta verrebbe interrogata senza fine.
    private var lastAnswer = 0L
    private var lastRunning = 0L
    // Letture facoltative che hanno fatto cadere il collegamento: dopo due volte si va avanti senza.
    private var injectionFailures = 0
    private var lastEcoRead = 0L

    private val tripLock = Any()
    private var trip: TripWriter? = null
    private var tripStart = 0L
    private var sensors = emptyList<Sensor>()
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "obd:viaggio").apply { setReferenceCounted(false) }
    }

    override fun onCreate() {
        super.onCreate()
        Session.ecoFailures.value = 0
        Session._eco.value = null
        Session._ecoSignal.value = EcoSignal.parse(prefs(this).getString("segnaleEco", null))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            CONNECT -> {
                notifyForeground()
                if (!started) {
                    started = true
                    lastAnswer = SystemClock.elapsedRealtime()
                    lastRunning = lastAnswer
                    val address = intent.getStringExtra(ADDRESS)!!
                    scope.launch { run(address) }
                }
            }
            RECORD -> startTrip()
            STOP_RECORD -> stopTrip()
            DISCONNECT -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        publish {
            alive = false
            Session.elm = null
            Session._make.value = null
            Session._values.value = emptyMap()
            Session._readiness.value = null
            Session._status.value = Status.Off
        }
        runCatching { socket?.close() } // dopo alive = false: così un collegamento in corso non ne apre un altro
        stopTrip()
    }

    /** Aggiorna lo stato solo finché il servizio è vivo: una lettura in corso può finire dopo lo scollegamento. */
    private fun publish(change: () -> Unit) = synchronized(Session) { if (alive) change() }

    private suspend fun run(address: String) = try {
        stayConnected(address)
    } finally {
        runCatching { socket?.close() }
    }

    /** Il motivo per smettere di interrogare l'auto, null se si può continuare. */
    private fun reasonToStop(): String? {
        val now = SystemClock.elapsedRealtime()
        return when {
            now - lastAnswer > SILENCE_MS -> tr("L'auto non rispondeva da due minuti: mi sono scollegato per non consumare la batteria.", "The car had been silent for two minutes, so I disconnected to spare the battery.")
            now - lastRunning > PARKED_MS -> tr("Motore spento da dieci minuti: mi sono scollegato per non consumare la batteria.", "The engine had been off for ten minutes, so I disconnected to spare the battery.")
            else -> null
        }
    }

    private suspend fun stayConnected(address: String) {
        Session._error.value = null
        var failures = 0
        var connectedOnce = false
        while (true) {
            publish { Session._status.value = Status.Connecting }
            try {
                val elm = open(address).apply { init() }
                publish { Session.elm = elm }
                connectedOnce = true
                failures = 0
                poll(elm)
                stopSelf()
                return
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive() // scollegato dall'utente: non è un errore
                publish { Session.elm = null; Session._make.value = null; Session._values.value = emptyMap() }
                runCatching { socket?.close() }
                // Due ricollegamenti, ma solo se era già collegato: copre un salto del Bluetooth durante un viaggio.
                val stop = reasonToStop()
                if (!connectedOnce || ++failures >= 3 || stop != null) {
                    Session._error.value = stop ?: tr("Collegamento non riuscito. Controlla che l'adattatore sia inserito e che nessun'altra app lo stia usando.\n(${e.message})", "Could not connect. Check that the adapter is plugged in and that no other app is using it.\n(${e.message})")
                    stopSelf()
                    return
                }
                delay(2000)
            }
        }
    }

    private fun open(address: String): Elm327 {
        val adapter = getSystemService(BluetoothManager::class.java).adapter
        if (adapter?.isEnabled != true) throw IOException(tr("Il Bluetooth è spento", "Bluetooth is off"))
        val device = adapter.getRemoteDevice(address)
        return try {
            connect(device.createRfcommSocketToServiceRecord(SERIAL))
        } catch (e: IOException) {
            connect(device.createInsecureRfcommSocketToServiceRecord(SERIAL)) // alcuni cloni accettano solo questa
        }
    }

    private fun connect(s: BluetoothSocket): Elm327 {
        socket = s
        try {
            if (!alive) throw IOException(tr("Annullato", "Cancelled"))
            s.connect()
            if (!alive) throw IOException(tr("Annullato", "Cancelled"))
        } catch (e: IOException) {
            runCatching { s.close() }
            throw e
        }
        return Elm327(s.inputStream, s.outputStream)
    }

    /** Finisce quando l'auto tace o resta spenta: insistere terrebbe sveglie le centraline e scaricherebbe la batteria. */
    private suspend fun poll(elm: Elm327) {
        while (true) {
            // Tre giri di soli errori prima di aver mai sentito l'auto: forse la velocità è sbagliata, e insistere disturba.
            val stop = if (elm.protocol == null && elm.canErrors >= 6) tr("Non riesco a parlare con la rete dell'auto. Se il quadro era spento, accendilo e ricollega. Se era acceso, quest'auto usa una rete che Officina non conosce.", "I can't talk to the car's network. If the ignition was off, switch it on and reconnect. If it was on, this car uses a network Officina does not know.")
            else reasonToStop()
            if (stop != null) {
                publish { Session._error.value = stop }
                return
            }
            val found = Session.lock.withLock { elm.findCar() }
            if (found.isEmpty()) {
                publish { Session._status.value = Status.Silent }
                delay(2000)
                continue
            }
            val readiness = Session.lock.withLock { insist { elm.readReadiness() } }
            val make = Session.lock.withLock { insist { elm.makeCode() } }
            publish { Session._readiness.value = readiness; Session._make.value = make }
            val rescaled = Session.lock.withLock { elm.rescaled(found) }
            val petrol = readiness?.diesel == false
            if (readiness?.diesel == true && injectionFailures < 2) try {
                Session.lock.withLock { elm.findRenault(make, fuel = FUEL !in found) }
            } catch (e: IOException) {
                injectionFailures++
                throw e
            }
            val injection = elm.injection
            val fake = readiness?.diesel == true && !elm.pressure && Session.lock.withLock { elm.falseManifold(found) }
            val pids = found - rescaled - setOfNotNull(MANIFOLD.takeIf { fake }) + setOfNotNull(MANIFOLD.takeIf { elm.pressure })
            val read = SENSORS.filter { it.pid in pids || it.pid == BATTERY || it.pid == INJECTED && injection }
            sensors = SENSORS.filter {
                it in read || it.pid == ECO || it.pid == BOOST && MANIFOLD in pids || it.pid == FUEL && (injection || petrol && MAF in pids)
            }
            readUntilSilent(elm, read, petrol)
        }
    }

    /** Legge i sensori veloci a ogni giro e uno lento alla volta. Esce quando l'auto smette di rispondere. */
    private suspend fun readUntilSilent(elm: Elm327, read: List<Sensor>, petrol: Boolean) {
        // Le letture Renault vanno a un altro indirizzo: vicine tra loro, l'adattatore lo cambia due volte a giro e non quattro.
        val (fast, slow) = read.sortedBy { it.pid == INJECTED || it.pid == MANIFOLD && elm.pressure }.partition { it.fast || it.pid == MAF && petrol }
        val made = listOf(BOOST, FUEL).filter { pid -> read.none { it.pid == pid } }.toSet()
        var turn = 0
        var lastEco = 0L
        var heard = SystemClock.elapsedRealtime()
        // Il primo giro legge tutto, così il cruscotto parte pieno.
        var batch = fast + slow
        while (true) {
            var answered = false
            for (s in batch) {
                val v = Session.lock.withLock { currentCoroutineContext().ensureActive(); elm.read(s) }
                if (v != null && s.pid != BATTERY) answered = true // la batteria la misura l'adattatore, non l'auto
                publish {
                    val now = Session._values.value - made
                    val next = if (v == null) now - s.pid else now + (s.pid to v)
                    Session._values.value = next + calculated(next, petrol)
                }
            }
            val now = SystemClock.elapsedRealtime()
            if (answered) {
                heard = now
                lastAnswer = now
                publish { Session._status.value = Status.On }
                if (Session.ecoSignal.value != null && Session.ecoFailures.value < MAX_ECO_FAILURES && now - lastEcoRead > 15_000) Session.setEco(null)
                writeRow(now)
                val values = Session.values.value
                // Giri non dichiarati = motore acceso: meglio restare collegati che tagliare un viaggio. A quadro spento l'auto tace e basta quello.
                if (values[RPM] != 0.0 || (values[SPEED] ?: 0.0) > 0) lastRunning = now
                if (reasonToStop() != null) return
                Session.ecoSignal.value?.takeIf { elm.protocol == 6 && Session.ecoFailures.value < MAX_ECO_FAILURES && now - lastEco > 5000 }?.let { signal ->
                    lastEco = now
                    val on = try {
                        Session.lock.withLock { currentCoroutineContext().ensureActive(); elm.readEco(signal) }
                    } catch (e: IOException) {
                        if (++Session.ecoFailures.value >= MAX_ECO_FAILURES) Session.setEco(null)
                        throw e
                    }
                    if (on != null) {
                        lastEcoRead = now
                        Session.setEco(on)
                    }
                }
            } else if (now - heard > 5000) {
                // Il viaggio resta aperto: può essere una sosta breve. Lo chiude lo scollegamento dopo due minuti.
                publish { Session._values.value = emptyMap(); Session._status.value = Status.Silent }
                return
            }
            batch = if (slow.isEmpty()) fast else fast + slow[turn++ % slow.size]
        }
    }

    private fun writeRow(now: Long) = synchronized(tripLock) {
        try {
            val eco = Session.eco.value?.let { mapOf(ECO to if (it) 1.0 else 0.0) }.orEmpty() // se non si sa resta vuoto
            trip?.row(now - tripStart, Session.values.value + eco)
        } catch (e: IOException) {
            stopTrip()
            publish { Session._error.value = tr("Registrazione fermata: non riesco a scrivere, forse la memoria del telefono è piena.", "Recording stopped: I can't write, the phone storage may be full.") }
        }
    }

    private fun startTrip() = synchronized(tripLock) {
        if (trip != null || Session.status.value != Status.On) return
        trip = try {
            TripWriter(tripsDir(this), sensors)
        } catch (e: IOException) {
            publish { Session._error.value = tr("Registrazione non partita: non riesco a scrivere, forse la memoria del telefono è piena.", "Recording did not start: I can't write, the phone storage may be full.") }
            return
        }
        Session._error.value = null
        tripStart = SystemClock.elapsedRealtime()
        wakeLock.acquire(12 * 60 * 60 * 1000L) // a schermo spento il processore si addormenterebbe
        Session._recordingSince.value = tripStart
        notifyForeground()
    }

    private fun stopTrip() = synchronized(tripLock) {
        val t = trip ?: return
        trip = null
        runCatching { t.close() }
        if (wakeLock.isHeld) wakeLock.release()
        Session._recordingSince.value = null
        if (Session.status.value != Status.Off && started) notifyForeground()
    }

    private fun notifyForeground() {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, tr("Collegamento all'auto", "Car connection"), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, intent(this, DISCONNECT), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (Session.recordingSince.value != null) tr("Registro il viaggio", "Recording the trip") else tr("Collegato all'adattatore", "Connected to the adapter"))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, tr("Scollega", "Disconnect"), stop)
            .build()
        ServiceCompat.startForeground(this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
    }

    companion object {
        private const val SILENCE_MS = 120_000L
        private const val PARKED_MS = 600_000L
        private const val CONNECT = "connect"
        private const val RECORD = "record"
        private const val STOP_RECORD = "stopRecord"
        private const val DISCONNECT = "disconnect"
        private const val ADDRESS = "address"
        private const val CHANNEL = "collegamento"
        private val SERIAL = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        private fun intent(c: Context, action: String) = Intent(c, ObdService::class.java).setAction(action)

        fun connect(c: Context, address: String) =
            ContextCompat.startForegroundService(c, intent(c, CONNECT).putExtra(ADDRESS, address))
        fun record(c: Context) { c.startService(intent(c, RECORD)) }
        fun stopRecord(c: Context) { c.startService(intent(c, STOP_RECORD)) }
        fun disconnect(c: Context) { c.stopService(Intent(c, ObdService::class.java)) }
    }
}
