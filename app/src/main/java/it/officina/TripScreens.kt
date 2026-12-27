package it.officina

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val DAY get() = DateTimeFormatter.ofPattern("d MMMM yyyy", textLocale)
private val HOUR = DateTimeFormatter.ofPattern("HH:mm")

private fun minutes(seconds: Double) = if (seconds < 60) "${seconds.toInt()} s" else "${(seconds / 60).toInt()} min"

@Composable
fun TripsScreen(open: (File) -> Unit) {
    val context = LocalContext.current
    val since by Session.recordingSince.collectAsState()
    val trips by produceState<List<Pair<File, Trip>>?>(null, since) {
        value = withContext(Dispatchers.IO) {
            // Durante la registrazione il file più recente è ancora in scrittura.
            listTrips(tripsDir(context)).drop(if (since != null) 1 else 0).map { it to readTrip(it) }
        }
    }
    Page {
        val list = trips ?: return@Page
        Heading(tr("Viaggi", "Trips"), if (list.isEmpty()) tr("Nessun viaggio registrato: si parte dal pulsante in Dal vivo", "No recorded trips: start one from the button in Live") else if (since != null) tr("Quello in corso compare quando lo fermi", "The current one appears when you stop it") else tr("Restano solo su questo telefono", "They stay on this phone only"))
        fun total(eco: Boolean) = list.fold(Use(0.0, 0.0)) { sum, (_, trip) -> sum + trip.use(eco) }
        val (on, off) = remember(list) { total(true) to total(false) }
        EcoLines(on, off)
        list.forEach { (file, trip) ->
            val date = tripDate(file)!!
            Line("${DAY.format(date)}, ${HOUR.format(date)}", "${format(trip.km, 1)} km, " + (if (trip.max(FUEL) != null) tr("${format(trip.use().liters, 1)} litri", "${format(trip.use().liters, 1)} litres") else minutes(trip.duration))) { open(file) }
        }
    }
}

/** Confronto dei consumi: compare solo quando ci sono chilometri in tutti e due i modi. */
@Composable
private fun EcoLines(on: Use, off: Use) {
    val a = on.per100 ?: return
    val b = off.per100 ?: return
    Line(tr("Con Eco, ${format(on.km, 0)} km", "With Eco, ${format(on.km, 0)} km"), "${format(a, 1)} l/100 km")
    Line(tr("Senza Eco, ${format(off.km, 0)} km", "Without Eco, ${format(off.km, 0)} km"), "${format(b, 1)} l/100 km")
    Box(Modifier.height(20.dp))
}

@Composable
private fun Figures(vararg figures: Pair<String, String>) {
    Row(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
        figures.forEach { (n, l) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(n, color = palette.primary, style = Title)
                Text(l, color = palette.secondary, style = Tiny)
            }
        }
    }
}

@Composable
fun TripScreen(file: File, close: () -> Unit) {
    val context = LocalContext.current
    val p = palette
    var version by remember { mutableIntStateOf(0) } // dopo una correzione si rilegge
    val trip by produceState<Trip?>(null, file, version) { value = withContext(Dispatchers.IO) { if (file.exists()) readTrip(file) else Trip(DoubleArray(0), emptyMap()) } }
    var pid by remember { mutableIntStateOf(SPEED) }
    var confirm by remember { mutableStateOf(false) }
    var fixEco by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val date = tripDate(file) ?: return

    Page({
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(tr("Elimina", "Delete"), Modifier.weight(1f)) { confirm = true }
            Button(tr("Esporta", "Export"), Modifier.weight(1f)) { export(context, file) }
        }
    }) {
        Box(Modifier.clickable(role = Role.Button, onClick = close).semantics { contentDescription = tr("Torna ai viaggi", "Back to trips") }.size(48.dp), Alignment.CenterStart) {
            Icon(painterResource(R.drawable.ic_back), null, Modifier.size(24.dp), p.secondary)
        }
        val t = trip ?: return@Page
        Heading(DAY.format(date), tr("Dalle ${HOUR.format(date)} alle ${HOUR.format(date.plusSeconds(t.duration.toLong()))}", "From ${HOUR.format(date)} to ${HOUR.format(date.plusSeconds(t.duration.toLong()))}"))
        if (t.seconds.size < 2) {
            Text(tr("Il viaggio è troppo breve per un grafico", "The trip is too short for a chart"), color = p.secondary, style = Small)
            return@Page
        }
        Figures(format(t.km, 1) to "km", format(t.duration / 60, 0) to tr("minuti", "minutes"), (t.max(SPEED)?.let { format(it, 0) } ?: "–") to tr("km/h massima", "km/h top speed"))
        if (t.max(FUEL) != null) {
            val use = t.use()
            val eco = t.ecoShare?.let { "${format(it * 100, 0)}%" } ?: "–"
            Figures(format(use.liters, 2) to tr("litri", "litres"), (use.per100?.let { format(it, 1) } ?: "–") to tr("litri/100 km", "litres/100 km"), eco to tr("in Eco", "in Eco"))
            EcoLines(t.use(true), t.use(false))
            if (ECO in t.series) Line(tr("Tasto Eco in questo viaggio", "Eco button on this trip"), tr("Correggi", "Correct")) { fixEco = true }
            problem?.let { Text(it, color = p.alert, style = Small) }
            Box(Modifier.height(16.dp))
        } else Text(tr("Quest'auto non dichiara il consumo", "This car does not report fuel use"), color = p.secondary, style = Small)
        // Le prime versioni salvavano una pressione impossibile e il turbo sotto zero che ne veniva fuori (vedi [falseManifold]).
        val sensors = SENSORS.filter { s -> val max = t.max(s.pid); s.pid != ECO && max != null && (s.pid != BOOST || max > 0) && (s.pid != MANIFOLD || max >= LOWEST_DIESEL) }
        val sensor = sensors.firstOrNull { it.pid == pid } ?: sensors.firstOrNull() ?: return@Page
        Chart(t, sensor, date)
        sensors.forEach { s -> Line(s.name, "max ${format(t.max(s.pid)!!, s.decimals)} ${s.unit}", selected = s.pid == sensor.pid) { pid = s.pid } }
    }

    if (fixEco) AlertDialog(
        onDismissRequest = { fixEco = false },
        title = { Text(tr("Com'era il tasto Eco?", "How was the Eco button?"), style = Title) },
        text = {
            Column {
                Text(tr("Vale per tutto il viaggio e sostituisce quello registrato. Litri e chilometri non cambiano.", "This applies to the whole trip and replaces what was recorded. Litres and kilometres don't change."), Modifier.padding(bottom = 12.dp), style = Small)
                for ((name, eco) in listOf(tr("Sempre acceso", "Always on") to true, tr("Sempre spento", "Always off") to false, tr("Non lo so", "I don't know") to null))
                    Line(name, "") { fixEco = false; problem = runCatching { setTripEco(file, eco) }.exceptionOrNull()?.message; version++ }
            }
        },
        confirmButton = { TextButton({ fixEco = false }) { Text(tr("Annulla", "Cancel"), style = Body) } },
    )
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(tr("Eliminare il viaggio?", "Delete the trip?"), style = Title) },
        text = { Text(tr("I dati si perdono. Per tenerne una copia usa prima Esporta.", "The data will be lost. To keep a copy, use Export first."), style = Small) },
        confirmButton = { TextButton({ file.delete(); close() }) { Text(tr("Elimina", "Delete"), color = p.alert, style = Body) } },
        dismissButton = { TextButton({ confirm = false }) { Text(tr("Annulla", "Cancel"), style = Body) } },
    )
}

private const val COLUMNS = 300

/** Andamento di un sensore; tenendo il dito sul grafico si legge il valore in quel momento. */
@Composable
private fun Chart(trip: Trip, sensor: Sensor, start: LocalDateTime) {
    val p = palette
    val text = rememberTextMeasurer()
    val columns = remember(trip, sensor) { trip.columns(sensor.pid, COLUMNS) }
    val low = remember(columns) { columns.filterNotNull().minOf { it.start } }
    val high = remember(columns) { columns.filterNotNull().maxOf { it.endInclusive } }
    var touch by remember(trip) { mutableStateOf<Float?>(null) } // da 0 a 1 lungo il viaggio

    val at = touch?.let { t ->
        val c = (t * (COLUMNS - 1)).toInt()
        val time = HOUR.format(start.plusSeconds((trip.duration * t).toLong()))
        // Sotto i 300 campioni alcune colonne sono vuote: vale la più vicina.
        val v = columns.indices.filter { columns[it] != null }.minBy { kotlin.math.abs(it - c) }.let { columns[it]!!.endInclusive }
        "$time, ${format(v, sensor.decimals)} ${sensor.unit}"
    }
    Text(at ?: "${sensor.name}, ${sensor.unit}", Modifier.padding(top = 16.dp), p.secondary, style = Small)
    Canvas(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).height(196.dp)
            .semantics { contentDescription = tr("Grafico: ${sensor.name}, da ${format(low, sensor.decimals)} a ${format(high, sensor.decimals)} ${sensor.unit}", "Chart: ${sensor.name}, from ${format(low, sensor.decimals)} to ${format(high, sensor.decimals)} ${sensor.unit}") }
            .pointerInput(trip) {
                val width = size.width - 44.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    touch = (down.position.x / width).coerceIn(0f, 1f)
                    horizontalDrag(down.id) { touch = (it.position.x / width).coerceIn(0f, 1f); it.consume() }
                    touch = null
                }
            },
    ) {
        val w = size.width - 44.dp.toPx() // a destra restano le etichette
        val top = 8.dp.toPx()
        val h = 160.dp.toPx()
        val span = (high - low).takeIf { it > 0 } ?: 1.0
        fun y(v: Double) = top + h - ((v - low) / span * h).toFloat()
        for (v in if (high > low) listOf(low, (low + high) / 2, high) else listOf(low)) {
            drawLine(p.line, Offset(0f, y(v)), Offset(w, y(v)), 1.dp.toPx())
            val t = text.measure(format(v, sensor.decimals), Tiny.copy(color = p.muted), maxLines = 1)
            drawText(t, topLeft = Offset(size.width - t.size.width, y(v) - t.size.height / 2f))
        }
        val path = Path()
        var empty = 0
        var started = false
        // Con pochi campioni le colonne vuote sono normali; un buco vero (oltre 10 s) interrompe la linea.
        val gap = maxOf(10 / trip.duration * COLUMNS, 1.0)
        columns.forEachIndexed { i, c ->
            if (c == null) { empty++; return@forEachIndexed }
            val x = w * i / (COLUMNS - 1)
            if (started && empty <= gap) path.lineTo(x, y(c.start)) else path.moveTo(x, y(c.start))
            path.lineTo(x, y(c.endInclusive))
            started = true
            empty = 0
        }
        drawPath(path, p.primary, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        val ticks = 50
        for (i in 0..ticks) {
            val x = 1.dp.toPx() + (w - 2.dp.toPx()) * i / ticks
            drawLine(p.off, Offset(x, top + h + 4.dp.toPx()), Offset(x, top + h + (if (i % 10 == 0) 12 else 8).dp.toPx()), 2.dp.toPx())
        }
        touch?.let { drawLine(p.secondary, Offset(w * it, top), Offset(w * it, top + h), 1.dp.toPx()) }
    }
}

private fun export(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.file", file)
    val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, tr("Esporta viaggio", "Export trip")))
}
