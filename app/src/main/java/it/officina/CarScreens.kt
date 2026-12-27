package it.officina

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.heading
import android.Manifest
import android.annotation.SuppressLint
import android.app.SearchManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Contenuto che scorre, con l'azione principale sempre raggiungibile in basso. */
@Composable
fun Page(action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val p = palette
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = 16.dp, bottom = 24.dp), content = content)
            // Sfuma l'ultima riga quando sotto c'è altro: tagliata di netto sembrava la fine dell'elenco.
            if (scroll.canScrollForward) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(48.dp).background(Brush.verticalGradient(listOf(p.background.copy(alpha = 0f), p.background))))
        }
        if (action != null) Box(Modifier.padding(bottom = 12.dp)) { action() }
    }
}

private fun Context.has(permission: String) = ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission", "InlinedApi") // si arriva alla lista solo con il permesso concesso
@Composable
fun ConnectScreen(connecting: Boolean) {
    val context = LocalContext.current
    val error by Session.error.collectAsState()
    var check by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { check++ } // si torna dalle impostazioni
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { check++ }

    var licenses by remember { mutableStateOf(false) }
    if (licenses) {
        BackHandler { licenses = false }
        LicensesScreen { licenses = false }
        return
    }
    if (connecting) {
        Page({ Button(tr("Annulla", "Cancel")) { ObdService.disconnect(context) } }) { Heading(tr("Mi collego", "Connecting"), tr("Può servire qualche secondo", "This can take a few seconds")) }
        return
    }
    val allowed = remember(check) { Build.VERSION.SDK_INT < 31 || context.has(Manifest.permission.BLUETOOTH_CONNECT) }
    val adapter = remember { context.getSystemService(BluetoothManager::class.java)?.adapter }
    val last = remember { prefs(context).getString("adattatore", null) }
    val devices = remember(check) {
        if (!allowed || adapter?.isEnabled != true) emptyList()
        else adapter.bondedDevices.map { it.address to (it.name ?: it.address) }
            .sortedWith(compareByDescending<Pair<String, String>> { it.first == last }.thenBy { it.second })
    }
    val (likely, others) = devices.partition { it.first == last || Regex("obd|elm|v-?link", RegexOption.IGNORE_CASE).containsMatchIn(it.second) }
    var all by remember { mutableStateOf(false) }
    fun connect(address: String) {
        prefs(context).edit().putString("adattatore", address).apply()
        ObdService.connect(context, address)
    }
    val settings = { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }

    Page({
        if (!allowed) Button(tr("Consenti il Bluetooth", "Allow Bluetooth"), main = true) {
            ask.launch(if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
        } else Button(tr("Impostazioni Bluetooth", "Bluetooth settings"), onClick = settings)
    }) {
        Heading(
            tr("Scegli l'adattatore", "Choose the adapter"),
            when {
                !allowed -> tr("Serve il permesso Bluetooth per parlare con l'adattatore. Se non compare la richiesta, attivalo dalle impostazioni dell'app", "Bluetooth permission is needed to talk to the adapter. If no request appears, turn it on in the app settings")
                adapter == null -> tr("Questo telefono non ha il Bluetooth", "This phone has no Bluetooth")
                !adapter.isEnabled -> tr("Il Bluetooth è spento: accendilo dalle impostazioni", "Bluetooth is off: turn it on in the settings")
                devices.isEmpty() -> tr("Nessun dispositivo abbinato. Inserisci l'adattatore nell'auto, accendi il quadro e abbinalo dalle impostazioni, di solito con PIN 1234 o 0000", "No paired device. Plug the adapter into the car, switch the ignition on and pair it from the settings, usually with PIN 1234 or 0000")
                else -> tr("Inserito nell'auto e con il quadro acceso. Se non è in elenco, abbinalo dalle impostazioni", "Plugged into the car, with the ignition on. If it is not listed, pair it from the settings")
            },
        )
        error?.let { Text(it, Modifier.padding(bottom = 20.dp), palette.alert, style = Small) }
        likely.forEach { (address, name) -> Line(name, tr("Collega", "Connect")) { connect(address) } }
        // Il nome dei cloni varia: se non si riconosce, resta raggiungibile da qui.
        if (others.isNotEmpty() && !all) Line(tr("Altri dispositivi abbinati", "Other paired devices"), tr("Mostra", "Show")) { all = true }
        if (all) others.forEach { (address, name) -> Line(name, tr("Collega", "Connect")) { connect(address) } }
        Line(tr("Informazioni e licenze", "About and licences"), tr("Mostra", "Show")) { licenses = true }
    }
}

@Composable
private fun LicensesScreen(close: () -> Unit) {
    val context = LocalContext.current
    val texts = remember { context.assets.list("licenses").orEmpty().map { it.removeSuffix(".txt") to context.assets.open("licenses/$it").bufferedReader().use { r -> r.readText() } } }
    Page({ Button(tr("Chiudi", "Close"), onClick = close) }) {
        Heading("Officina ${BuildConfig.VERSION_NAME}", "github.com/Macchp3840/officina-obd")
        Text(
            tr(
                "Software libero, licenza GNU GPL 3.0, senza alcuna garanzia. Legge i dati che l'auto mette a disposizione: non sostituisce un meccanico. Non usarla mentre guidi.",
                "Free software under the GNU GPL 3.0, with no warranty. It reads the data your car makes available: it does not replace a mechanic. Don't use it while driving.",
            ),
            color = palette.primary, style = Small,
        )
        texts.forEach { (name, text) ->
            Text(name, Modifier.padding(top = 24.dp, bottom = 8.dp), palette.primary, style = Body)
            Text(text, color = palette.secondary, style = Tiny)
        }
    }
}

private class Range(val pid: Int, val from: Double, val to: Double, val normal: ClosedFloatingPointRange<Double>? = null)

/** Zone normali solo dove hanno senso per qualsiasi auto: acqua e batteria. */
private val SCALES = listOf(
    Range(BOOST, 0.0, 2.0),
    Range(COOLANT, 0.0, 130.0, -40.0..105.0),
    Range(FUEL, 0.0, 20.0),
    Range(BATTERY, 10.0, 16.0, 11.8..15.0),
)

private const val CHOSEN = "inVista"

/** I dati che si vedono in Dal vivo oltre a giri e velocità. Il tasto Eco c'è solo se l'auto ce l'ha: lo dice chi guida. */
private fun chosen(context: Context): Set<Int> = prefs(context).getStringSet(CHOSEN, null)?.mapNotNull(String::toIntOrNull)?.toSet()
    ?: (setOf(COOLANT, FUEL, BATTERY) + setOfNotNull(ECO.takeIf { Session.ecoSignal.value != null }))

fun choose(context: Context, pid: Int, on: Boolean): Set<Int> {
    val next = if (on) chosen(context) + pid else chosen(context) - pid
    prefs(context).edit().putStringSet(CHOSEN, next.map(Int::toString).toSet()).apply()
    return next
}

@Composable
fun LiveScreen(status: Status, openFaults: () -> Unit, openData: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val p = palette
    val values by Session.values.collectAsState()
    val readiness by Session.readiness.collectAsState()
    val make by Session.make.collectAsState()
    val since by Session.recordingSince.collectAsState()
    val eco by Session.eco.collectAsState()
    val signal by Session.ecoSignal.collectAsState()
    val ecoFailures by Session.ecoFailures.collectAsState()
    val error by Session.error.collectAsState()
    val shown = remember { chosen(context) }
    var info by remember { mutableStateOf<Sensor?>(null) }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Page({
        val start = since
        if (start != null) {
            var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
            LaunchedEffect(start) { while (true) { now = SystemClock.elapsedRealtime(); delay(1000) } }
            val s = ((now - start) / 1000).coerceAtLeast(0)
            Button(tr("Ferma la registrazione, %d:%02d", "Stop recording, %d:%02d").format(s / 60, s % 60), main = true) { ObdService.stopRecord(context) }
        } else Button(tr("Registra viaggio", "Record trip"), main = true, enabled = status == Status.On) { ObdService.record(context) }
    }) {
        Row(Modifier.fillMaxWidth()) {
            val silent = status == Status.Silent
            val r = readiness
            val car = listOfNotNull(makeName(make), r?.let { if (it.diesel) "diesel" else tr("benzina", "petrol") }).joinToString(", ")
            Text(
                if (silent) tr("L'auto non risponde, accendi il quadro", "The car does not answer, switch the ignition on")
                else if (makeName(make) != null) tr("Collegata: $car", "Connected: $car") else tr("Auto collegata", "Car connected"),
                Modifier.weight(1f), if (silent) p.alert else p.secondary, style = Small,
            )
            if (r != null && (r.faultCount > 0 || r.lampOn)) Text(
                when (r.faultCount) { 0 -> tr("Spia accesa", "Light on"); 1 -> tr("1 guasto", "1 fault"); else -> tr("${r.faultCount} guasti", "${r.faultCount} faults") },
                Modifier.clickable(role = Role.Button, onClick = openFaults), p.alert, style = Small,
            )
        }
        error?.let { Text(it, color = p.alert, style = Small) }
        val petrol = readiness?.diesel == false
        val speed = SENSOR_BY_PID.getValue(SPEED)
        Dial(
            values[RPM], values[SPEED], if (petrol) 8000 else 6000, if (petrol) 6500 else 5000,
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 284.dp).fillMaxWidth().padding(vertical = 8.dp).clip(CircleShape).clickable(role = Role.Button) { info = speed },
        )
        for (r in SCALES) if (r.pid in shown && (r.pid in values || values.isEmpty())) SENSOR_BY_PID.getValue(r.pid).let { s -> Scale(s, values[s.pid], r.from, r.to, r.normal) { info = s } }
        if (ECO in shown) {
            val name = tr("Tasto Eco", "Eco button")
            val answer = when (eco) { true -> tr("Acceso", "On"); false -> tr("Spento", "Off"); null -> tr("Non lo so", "Not known") }
            // Letto dall'auto non si tocca; a mano si dice com'è la spia sul cruscotto.
            if (signal != null && ecoFailures < MAX_ECO_FAILURES) Line(name, answer) else Line(tr("Tasto Eco, tocca per segnarlo", "Eco button, tap to set it"), answer) { Session.setEco(eco != true) }
        }
        for (s in SENSORS) if (s.pid in shown && s.pid != ECO && SCALES.none { it.pid == s.pid }) values[s.pid]?.let { Line(s.name, "${format(it, s.decimals)} ${s.unit}") { info = s } }
        Line(tr("Dati da vedere", "Data to show"), tr("Scegli", "Choose"), onClick = openData)
        Line(tr("Adattatore", "Adapter"), tr("Scollega", "Disconnect")) { ObdService.disconnect(context) }
    }

    info?.let { s ->
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text(s.name, style = Title) },
            // Dal quadrante si apre la velocità, ma lì ci sono anche i giri.
            text = { Text(about(s.pid) + if (s.pid == SPEED) "\n\n${SENSOR_BY_PID.getValue(RPM).name}. ${about(RPM)}" else "", style = Small) },
            confirmButton = { TextButton({ info = null }) { Text(tr("Chiudi", "Close"), style = Body) } },
        )
    }
}

@Composable
private fun Choice(name: String, value: String?, about: String, on: Boolean, set: (Boolean) -> Unit) {
    val p = palette
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = set).padding(vertical = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name + value?.let { ": $it" }.orEmpty(), color = p.primary, style = Body)
            Text(about, Modifier.padding(top = 4.dp), p.secondary, style = Small)
        }
        Switch(on, null, colors = SwitchDefaults.colors(
            checkedTrackColor = p.primary, checkedThumbColor = p.background, checkedBorderColor = p.primary,
            uncheckedTrackColor = p.raised, uncheckedThumbColor = p.secondary, uncheckedBorderColor = p.muted,
        ))
    }
}

/** Quali dati mostrare in Dal vivo, ognuno con la sua spiegazione. */
@Composable
fun DataScreen(close: () -> Unit, openEco: () -> Unit) {
    val context = LocalContext.current
    val values by Session.values.collectAsState()
    val since by Session.recordingSince.collectAsState()
    val signal by Session.ecoSignal.collectAsState()
    var shown by remember { mutableStateOf(chosen(context)) }
    var forget by remember { mutableStateOf(false) }
    Page({ Button(tr("Fatto", "Done"), main = true, onClick = close) }) {
        Heading(tr("Dati da vedere", "Data to show"), tr("Accendi quelli che vuoi in Dal vivo. L'elenco cambia da auto ad auto: ci sono solo i dati che la tua fornisce", "Turn on the ones you want in Live. The list changes from car to car: it only has the data yours provides"))
        for (s in SENSORS) if (s.pid != RPM && s.pid != SPEED && s.pid != ECO && (s.pid in values || s.pid in shown))
            Choice(s.name, values[s.pid]?.let { "${format(it, s.decimals)} ${s.unit}" }, about(s.pid), s.pid in shown) { shown = choose(context, s.pid, it) }
        Choice(tr("Tasto Eco", "Eco button"), null, about(ECO), ECO in shown) { shown = choose(context, ECO, it) }
        if (ECO in shown) {
            // La prova legge i messaggi a 11 bit: sulle altre auto non si propone.
            if (signal != null) Line(tr("L'app lo riconosce da sola", "The app recognises it by itself"), tr("Dimentica", "Forget")) { forget = true }
            else if (since == null && Session.elm?.protocol == 6) Line(tr("Farlo riconoscere all'app", "Let the app recognise it"), tr("Prova guidata", "Guided test"), onClick = openEco)
        }
    }
    if (forget) Confirm(
        tr("Dimenticare il tasto Eco?", "Forget the Eco button?"),
        tr("L'app non saprà più da sola quando l'Eco è acceso. Per farglielo imparare di nuovo servono circa 10 minuti in auto.", "The app will no longer know by itself when Eco is on. Teaching it again takes about 10 minutes in the car."),
        tr("Dimentica", "Forget"), { forget = false },
    ) { Session.setEcoSignal(context, null) }
}

@Composable
fun FaultsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val readiness by Session.readiness.collectAsState()
    val codes by produceState(emptyMap<String, Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) { readCodes(context.assets.open("codici.tsv")) }
    }
    var faults by remember { mutableStateOf<Faults?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(true) }
    var confirm by remember { mutableStateOf(false) }
    val make by Session.make.collectAsState()
    var units by remember { mutableStateOf<List<UnitReport>?>(null) }
    var unitsProblem by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf<Int?>(null) }

    suspend fun loadUnits() {
        busy = true
        unitsProblem = null
        units = null
        Session.ask { readUnits(make) { asking = it } }.onSuccess { units = it }.onFailure { unitsProblem = it.message }
        asking = null
        busy = false
    }

    suspend fun load() {
        busy = true
        problem = null
        Session.ask { readFaults() }.onSuccess { faults = it }.onFailure { faults = null; problem = it.message }
        Session.loadReadiness()
        busy = false
    }
    LaunchedEffect(Unit) { load() }

    val confirmed = faults?.confirmed
    val pending = faults?.pending.orEmpty().filter { f -> confirmed.orEmpty().none { it.code == f.code } }
    val found = confirmed.orEmpty().isNotEmpty() || pending.isNotEmpty()

    Page({
        if (!busy && (found || readiness?.lampOn == true)) Button(tr("Cancella guasti del motore", "Clear engine faults")) { confirm = true }
        else Button(if (busy) tr("Leggo la centralina", "Reading the control unit") else tr("Leggi di nuovo", "Read again"), enabled = !busy) { scope.launch { load() } }
    }) {
        val waiting = when (pending.size) { 0 -> null; 1 -> tr("un guasto in attesa", "one pending fault"); else -> tr("${pending.size} guasti in attesa", "${pending.size} pending faults") }
        when {
            busy && faults == null -> Heading(tr("Leggo i guasti", "Reading faults"), tr("Chiedo al motore se ha registrato problemi", "Asking the engine whether it recorded any problem"))
            confirmed == null -> Heading(tr("Lettura non riuscita", "Reading failed"), problem ?: tr("L'auto non ha risposto. Accendi il quadro e riprova", "The car did not answer. Switch the ignition on and try again"))
            else -> Heading(
                if (confirmed.isEmpty() && faults?.partial == true) tr("Lettura incompleta", "Incomplete reading") else when (confirmed.size) { 0 -> tr("Nessun guasto al motore", "No engine faults"); 1 -> tr("1 guasto al motore", "1 engine fault"); else -> tr("${confirmed.size} guasti al motore", "${confirmed.size} engine faults") },
                listOfNotNull(
                    when (readiness?.lampOn) { true -> tr("Spia motore accesa", "Engine light on"); false -> tr("Spia motore spenta", "Engine light off"); null -> tr("Stato della spia non letto", "Engine light state not read") },
                    if (faults?.pending == null) tr("guasti in attesa non letti", "pending faults not read") else waiting,
                ).joinToString(", "),
            )
        }
        if (busy.not()) problem?.let { if (confirmed != null) Text(it, Modifier.padding(bottom = 20.dp), palette.alert, style = Small) }
        if (faults?.partial == true) Text(tr("Una centralina non ha risposto per intero: potrebbero esserci altri guasti. Leggi di nuovo.", "One control unit did not answer in full: there may be more faults. Read again."), Modifier.padding(bottom = 20.dp), palette.alert, style = Small)
        val freeze = faults?.freeze
        confirmed.orEmpty().forEach { f -> FaultItem(f, true, codes[f.code]) { if (freeze?.code == f.code) FreezeBox(freeze) } }
        pending.forEach { FaultItem(it, false, codes[it.code]) {} }
        if (freeze != null && confirmed.orEmpty().none { it.code == freeze.code }) FreezeBox(freeze)
        if (confirmed == null) return@Page

        Text(tr("Che cosa ho controllato", "What I checked"), Modifier.padding(top = 28.dp, bottom = 8.dp).semantics { heading() }, palette.primary, style = Body)
        Explained(
            tr("Motore ed emissioni", "Engine and emissions"), if (faults?.partial == true) tr("Incompleto", "Incomplete") else tr("Letto", "Read"),
            tr("Iniezione, accensione, turbo, sensori del motore e scarico. È la parte che accende la spia motore.", "Injection, ignition, turbo, engine sensors and exhaust. This is the part that turns on the engine light."),
        )
        if (Session.elm?.hasUnits(make) != true) Explained(
            tr("ABS, airbag, servosterzo e altro", "ABS, airbag, power steering and more"), tr("Non letti", "Not read"),
            tr("Ogni marca li legge a modo suo. Per ora Officina li conosce solo su molte Renault e Dacia: se si accende una loro spia, serve un'officina vera.", "Each make reads them in its own way. For now Officina only knows them on many Renault and Dacia cars: if one of their lights comes on, you need a real workshop."),
        ) else {
            units?.forEach { u ->
                val list = u.faults
                Line(u.unit.name, when {
                    u.reply == Reply.Partial -> tr("Lettura incompleta", "Incomplete reading")
                    u.reply == Reply.Refused -> tr("Non lo dice", "Won't say")
                    u.reply == Reply.Silent -> tr("Non risponde", "No answer")
                    list.isEmpty() -> tr("Nessun guasto", "No faults")
                    list.size == 1 -> tr("1 guasto", "1 fault")
                    else -> tr("${list.size} guasti", "${list.size} faults")
                }, alert = list.isNotEmpty() || u.reply == Reply.Partial)
                list.forEach { (f, now) -> FaultItem(f, now, codes[f.code.substringBefore('-')], own = true) {} }
            }
            if (units.orEmpty().any { it.reply == Reply.Partial }) Text(
                tr("Dove la lettura è incompleta potrebbero esserci guasti che non vedo. Ricontrolla.", "Where the reading is incomplete there may be faults I can't see. Check again."),
                Modifier.padding(top = 12.dp), palette.alert, style = Small,
            )
            if (units != null) Text(
                tr("\"Non risponde\" e \"Non lo dice\" non sono guasti: quella centralina manca su quest'auto, oppure vuole uno strumento Renault.", "\"No answer\" and \"Won't say\" are not faults: that control unit is missing on this car, or wants a Renault tool."),
                Modifier.padding(vertical = 12.dp), palette.secondary, style = Tiny,
            ) else {
                val i = asking
                Explained(
                    tr("ABS, airbag, servosterzo e altro", "ABS, airbag, power steering and more"), if (i == null) tr("Non ancora letti", "Not read yet") else tr("${i + 1} di ${UNITS.size}", "${i + 1} of ${UNITS.size}"),
                    if (i != null) tr("Chiedo a: ${UNITS[i].name}", "Asking: ${UNITS[i].name}") else tr("Solo lettura, ad auto ferma e motore spento, con il quadro acceso.", "Read only, with the car stopped, the engine off and the ignition on."),
                )
                if (i != null) Progress((i + 1f) / UNITS.size)
            }
            unitsProblem?.let { Text(it, Modifier.padding(bottom = 12.dp), palette.alert, style = Small) }
            if (asking == null) Button(if (units == null) tr("Controlla anche queste", "Check these too") else tr("Ricontrolla", "Check again"), enabled = !busy) { scope.launch { loadUnits() } }
        }
    }

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(tr("Cancellare i guasti del motore?", "Clear the engine faults?"), style = Title) },
        text = {
            Text(tr("Vale solo per motore ed emissioni, non per ABS, airbag e altre centraline.\n\nSi spegne l'avviso, non si ripara il guasto: se c'è ancora, tornerà. Si perdono anche i dati del motore salvati con il guasto, e i controlli per la revisione ripartono da zero: si completano guidando.\n\nSe l'auto ha perso potenza, fa rumori o la spia lampeggia, falla vedere prima di cancellare. I codici servono al meccanico: fai uno screenshot.", "This only covers engine and emissions, not ABS, airbag and other control units.\n\nIt turns the warning off, it does not repair the fault: if it is still there, it will come back. You also lose the engine data saved with the fault, and the inspection checks start over: they complete as you drive.\n\nIf the car has lost power, makes noises or the light is flashing, have it looked at before clearing. The mechanic needs the codes: take a screenshot."), style = Small)
        },
        confirmButton = {
            TextButton({
                confirm = false
                scope.launch {
                    busy = true
                    val result = Session.ask { clearFaults() }
                    load()
                    problem = result.fold({ it }, { it.message })
                }
            }) { Text(tr("Cancella", "Clear"), color = palette.alert, style = Body) }
        },
        dismissButton = { TextButton({ confirm = false }) { Text(tr("Annulla", "Cancel"), style = Body) } },
    )
}

/** [own]: sta già sotto il nome della sua centralina. */
@Composable
private fun FaultItem(fault: Fault, confirmed: Boolean, text: Pair<String, String>?, own: Boolean = false, detail: @Composable () -> Unit) {
    val context = LocalContext.current
    val p = palette
    Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row {
            Text(fault.code, Modifier.weight(1f), if (confirmed) p.alert else p.secondary, style = Small)
            // Le centraline diverse da quella motore si nominano solo quando compaiono.
            Text((if (confirmed) tr("Confermato", "Confirmed") else tr("In attesa", "Pending")) + if (own || fault.ecu in ENGINE) "" else tr(", centralina ${fault.ecu}", ", control unit ${fault.ecu}"), color = p.secondary, style = Small)
        }
        val (italian, english) = text ?: ("" to "")
        val explained = tr(italian, english)
        Text(explained.ifEmpty { english.ifEmpty { tr("Codice specifico del costruttore, spiegazione non disponibile", "Manufacturer-specific code, no explanation available") } }, color = p.primary, style = Body)
        if (explained.isEmpty()) Text(
            tr("Cerca sul web", "Search the web"),
            Modifier.clickable(role = Role.Button) {
                val query = tr("${fault.code} codice errore auto", "${fault.code} car trouble code")
                runCatching { context.startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)) }
                    .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))) } }
            }.padding(vertical = 12.dp),
            p.secondary, style = Small,
        )
        detail()
    }
}

private val FREEZE = listOf(RPM, COOLANT, SPEED, BOOST, 0x23)

@Composable
private fun FreezeBox(freeze: Freeze) {
    val p = palette
    val values = freeze.values + listOfNotNull(boost(freeze.values)?.let { BOOST to it })
    val cells = FREEZE.mapNotNull { pid -> values[pid]?.let { SENSOR_BY_PID.getValue(pid) to it } }
    if (cells.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(p.card, RoundedCornerShape(12.dp)).padding(16.dp, 12.dp)) {
        Text(tr("Quando è comparso ${freeze.code}", "When ${freeze.code} appeared"), color = p.secondary, style = Small)
        cells.chunked(3).forEach { row ->
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
                row.forEach { (s, v) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text("${format(v, s.decimals)} ${s.unit.takeIf { it.length < 3 }.orEmpty()}", color = p.primary, style = Body)
                        Text(when (s.pid) { RPM -> tr("giri/min", "rpm"); COOLANT -> tr("motore", "engine"); SPEED -> "km/h"; BOOST -> tr("bar turbo", "bar boost"); else -> "bar rail" }, color = p.secondary, style = Tiny)
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ReadinessScreen() {
    val scope = rememberCoroutineScope()
    val readiness by Session.readiness.collectAsState()
    var busy by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    suspend fun load() {
        busy = true
        failed = Session.loadReadiness().getOrNull() == null
        busy = false
    }
    LaunchedEffect(Unit) { load() }

    Page({ Button(if (busy) tr("Leggo la centralina", "Reading the control unit") else tr("Leggi di nuovo", "Read again"), enabled = !busy) { scope.launch { load() } } }) {
        val r = readiness
        if (r == null || failed) {
            if (busy) Heading(tr("Leggo le prove", "Reading the tests"), tr("Interrogo la centralina motore", "Asking the engine control unit"))
            else Heading(tr("Lettura non riuscita", "Reading failed"), tr("L'auto non ha risposto. Accendi il quadro e riprova", "The car did not answer. Switch the ignition on and try again"))
            return@Page
        }
        val missing = r.monitors.count { !it.ready }
        val faulty = r.lampOn || r.faultCount > 0
        Heading(
            if (faulty || missing > 0) tr("Non ancora pronta", "Not ready yet") else if (r.monitors.isEmpty()) tr("Prove non dichiarate", "Tests not reported") else tr("Nessun ostacolo", "Nothing in the way"),
            listOfNotNull(
                if (faulty) tr("Ci sono guasti da risolvere", "There are faults to fix") else null,
                when (missing) { 0 -> null; 1 -> tr("una prova da finire", "one test to finish"); else -> tr("$missing prove da finire", "$missing tests to finish") },
            ).joinToString(tr(" e ", " and ")).replaceFirstChar(Char::uppercase).ifEmpty { if (r.monitors.isEmpty()) tr("La centralina non dice quali prove ha finito", "The control unit does not say which tests it has finished") else tr("La centralina non segnala guasti e ha finito le prove", "The control unit reports no faults and has finished its tests") },
        )
        Text(
            tr("Mentre guidi, la centralina motore prova da sola i pezzi che tengono puliti i gas di scarico. Qui vedi se ha trovato problemi e quali prove ha già finito.", "As you drive, the engine control unit tests by itself the parts that keep the exhaust clean. Here you see whether it found problems and which tests it has finished."),
            Modifier.padding(bottom = 20.dp), palette.primary, style = Small,
        )
        Line(tr("Spia motore", "Engine light"), if (r.lampOn) tr("Accesa", "On") else tr("Spenta", "Off"), r.lampOn)
        Line(tr("Guasti confermati", "Confirmed faults"), "${r.faultCount}", r.faultCount > 0)
        r.kmWithLamp?.let { if (it > 0) Line(tr("Percorsi con la spia accesa", "Driven with the light on"), "${format(it.toDouble(), 0)} km", true) }
        r.kmSinceClear?.let { Line(tr("Strada fatta dall'ultima cancellazione dei guasti", "Driven since the faults were last cleared"), "${format(it.toDouble(), 0)} km") }
        Row(Modifier.padding(top = 24.dp, bottom = 8.dp)) {
            Text(tr("Prove della centralina", "Control unit tests"), Modifier.weight(1f), palette.secondary, style = Small)
            Text(tr("${r.monitors.size - missing} di ${r.monitors.size}", "${r.monitors.size - missing} of ${r.monitors.size}"), color = palette.secondary, style = Small)
        }
        r.monitors.forEach { Explained(it.name, if (it.ready) tr("Prova finita", "Test done") else tr("Da finire", "Not finished"), it.about, !it.ready) }
        Text(
            tr("\"Prova finita\" vuol dire che la centralina ha fatto il controllo, non che il pezzo è nuovo. Le prove da finire si completano guidando, di solito in qualche giorno. Freni, luci, gomme e fumi li verifica solo il centro revisioni.", "\"Test done\" means the control unit ran the check, not that the part is new. Unfinished tests complete as you drive, usually within a few days. Brakes, lights, tyres and emissions are only checked by the test centre."),
            Modifier.padding(top = 20.dp), palette.secondary, style = Small,
        )
    }
}
