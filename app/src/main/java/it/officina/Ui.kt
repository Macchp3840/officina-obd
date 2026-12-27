package it.officina

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Cockpit buio: tutto neutro, [alert] solo per ciò che è fuori norma. [alertDim] = zona anomala non raggiunta. */
class Palette(
    val background: Color, val card: Color, val raised: Color, val line: Color,
    val primary: Color, val secondary: Color, val muted: Color, val off: Color, val alert: Color, val alertDim: Color,
)

private val Dark = Palette(
    Color(0xFF141415), Color(0xFF1B1B1D), Color(0xFF2A2A2D), Color(0x17EDEDED),
    Color(0xFFEDEDED), Color(0xFFA9A9AE), Color(0xFF8C8C92), Color(0xFF424247), Color(0xFFF5A623), Color(0xFF6B4A14),
)
private val Light = Palette(
    Color(0xFFFAFAFA), Color(0xFFFFFFFF), Color(0xFFECECEE), Color(0x1A171717),
    Color(0xFF171717), Color(0xFF525252), Color(0xFF6B6B6B), Color(0xFFC9C9CC), Color(0xFFA84A00), Color(0xFFE3B98F),
)
private val LocalPalette = staticCompositionLocalOf { Dark }
val palette: Palette @Composable get() = LocalPalette.current

val B612 = FontFamily(Font(R.font.b612))
private fun style(size: Int, line: Int) = TextStyle(fontFamily = B612, fontSize = size.sp, lineHeight = line.sp)
val Title = style(28, 32)
val Figure = style(20, 24)
val Body = style(16, 22)
val Small = style(14, 20)
val Tiny = style(12, 16)

@Composable
fun OfficinaTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) Dark else Light
    // Material serve solo per finestre di conferma e tocco: prende gli stessi colori.
    val scheme = if (dark) darkColorScheme(primary = p.primary, surfaceContainerHigh = p.card, onSurface = p.primary, onSurfaceVariant = p.secondary)
    else lightColorScheme(primary = p.primary, surfaceContainerHigh = p.card, onSurface = p.primary, onSurfaceVariant = p.secondary)
    CompositionLocalProvider(LocalPalette provides p) { MaterialTheme(colorScheme = scheme, content = content) }
}

fun format(value: Double, decimals: Int): String = "%,.${decimals}f".format(textLocale, value)

@Composable
fun Heading(title: String, subtitle: String) {
    Text(title, Modifier.semantics { heading() }, palette.primary, style = Title)
    Text(subtitle, Modifier.padding(top = 4.dp, bottom = 20.dp), palette.secondary, style = Small)
}

@Composable
fun Button(text: String, modifier: Modifier = Modifier, main: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = palette
    Box(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
            .background(if (main && enabled) p.primary else p.raised)
            .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        Alignment.Center,
    ) {
        Text(text, color = if (!enabled) p.muted else if (main) p.background else p.primary, style = Body, textAlign = TextAlign.Center)
    }
}

/** Riga di elenco: nome a sinistra, valore a destra, filetto sopra. */
@Composable
fun Line(name: String, value: String, alert: Boolean = false, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val p = palette
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(if (selected) Color.Transparent else p.line))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (selected) p.raised else Color.Transparent)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = if (onClick != null) 48.dp else 40.dp).padding(horizontal = if (selected) 12.dp else 0.dp, vertical = 8.dp)
                .semantics(mergeDescendants = true) {},
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Text(name, Modifier.weight(1f), if (selected) p.primary else p.secondary, style = Small)
            Text(value, color = if (alert) p.alert else p.primary, style = Small)
        }
    }
}

private val Ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
private fun animated(value: Double?, rest: Float): Float {
    val v by animateFloatAsState(value?.toFloat() ?: rest, tween(400, easing = Ease), label = "valore")
    return v
}

/** Il quadrante: tacche da 100 giri che si accendono fino al valore, velocità al centro. [redLine] indicativa. */
@Composable
fun Dial(rpm: Double?, speed: Double?, maxRpm: Int, redLine: Int, modifier: Modifier = Modifier) {
    val p = palette
    val text = rememberTextMeasurer()
    val now = animated(rpm, 0f).coerceIn(0f, maxRpm.toFloat())
    val speedText = speed?.let { format(it, 0) } ?: "–"
    val rpmText = rpm?.let { format(it, 0) } ?: "–"
    Canvas(modifier.aspectRatio(1f).clearAndSetSemantics { contentDescription = tr("$speedText chilometri orari, $rpmText giri al minuto", "$speedText kilometres per hour, $rpmText revolutions per minute") }) {
        val u = size.width / 300
        fun at(r: Float, degrees: Float) = Math.toRadians(degrees.toDouble()).let { Offset((150 + r * cos(it).toFloat()) * u, (150 + r * sin(it).toFloat()) * u) }
        drawCircle(p.card, 149 * u)
        drawCircle(p.line, 149 * u, style = Stroke(1.dp.toPx()))
        for (i in 0..maxRpm / 100) {
            val a = 150f + 240f * i * 100 / maxRpm
            val red = i * 100 >= redLine
            val lit = rpm != null && i * 100 <= now
            val color = if (lit) (if (red) p.alert else p.primary) else if (red) p.alertDim else p.off
            drawLine(color, at(138f, a), at(if (i % 10 == 0) 118f else if (i % 5 == 0) 124f else 128f, a), (if (i % 10 == 0) 3 else 2) * u)
        }
        for (i in 0..maxRpm / 1000) label(text, "$i", at(101f, 150f + 240f * i * 1000 / maxRpm), 16 * u, if (i * 1000 >= redLine) p.alert else p.secondary)
        if (rpm != null) {
            val a = 150f + 240 * now / maxRpm
            val needle = Path().apply {
                at(144f, a).let { moveTo(it.x, it.y) }
                at(84f, a - 3).let { lineTo(it.x, it.y) }
                at(84f, a + 3).let { lineTo(it.x, it.y) }
                close()
            }
            drawPath(needle, p.primary)
        }
        label(text, speedText, Offset(150 * u, 146 * u), 78 * u, p.primary)
        label(text, "km/h", Offset(150 * u, 194 * u), 15 * u, p.secondary)
        label(text, rpmText, Offset(150 * u, 249 * u), 20 * u, p.primary)
        label(text, tr("giri/min", "rpm"), Offset(150 * u, 271 * u), 14 * u, p.secondary)
    }
}

/** Testo centrato in [center]; [px] segue la grandezza del disegno, non quella dei caratteri di sistema. */
private fun DrawScope.label(measurer: TextMeasurer, text: String, center: Offset, px: Float, color: Color) {
    val t = measurer.measure(text, TextStyle(fontFamily = B612, fontSize = px.toSp(), color = color), maxLines = 1)
    drawText(t, topLeft = Offset(center.x - t.size.width / 2f, center.y - t.size.height / 2f))
}

/** Scala di tacche: stesso segno del quadrante. [normal] = intervallo regolare, null se non esiste una soglia. */
@Composable
fun Scale(sensor: Sensor, value: Double?, from: Double, to: Double, normal: ClosedFloatingPointRange<Double>? = null, onClick: () -> Unit) {
    val p = palette
    val now = animated(value, from.toFloat())
    val wrong = value != null && normal != null && value !in normal
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(sensor.name, Modifier.weight(1f), p.secondary, style = Small)
            Text(value?.let { format(it, sensor.decimals) } ?: "–", color = if (wrong) p.alert else p.primary, style = Figure)
            Text(" ${sensor.unit}", color = p.secondary, style = Small)
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(10.dp)) {
            val n = (size.width / 6.dp.toPx()).toInt()
            for (i in 0..n) {
                val at = from + (to - from) * i / n
                val lit = value != null && at <= now
                val color = if (lit) (if (wrong) p.alert else p.primary) else if (normal != null && at !in normal) p.alertDim else p.off
                val x = 1.dp.toPx() + (size.width - 2.dp.toPx()) * i / n
                drawLine(color, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            }
        }
    }
}

/** Avanzamento da 0 a 1, con le stesse tacche delle scale. */
@Composable
fun Progress(done: Float) {
    val p = palette
    val now = animated(done.toDouble(), 0f)
    Canvas(Modifier.fillMaxWidth().padding(top = 20.dp).height(10.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(done, 0f..1f) }) {
        val n = (size.width / 6.dp.toPx()).toInt()
        for (i in 0..n) {
            val x = 1.dp.toPx() + (size.width - 2.dp.toPx()) * i / n
            drawLine(if (i <= now * n && now > 0) p.primary else p.off, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
        }
    }
}

/** Voce con la spiegazione sotto. */
@Composable
fun Explained(name: String, value: String, about: String, alert: Boolean = false) {
    Line(name, value, alert)
    Text(about, Modifier.padding(bottom = 12.dp), palette.secondary, style = Tiny)
}

/** Conferma con due scelte; [yes] in arancione perché non si torna indietro. */
@Composable
fun Confirm(title: String, text: String, yes: String, close: () -> Unit, action: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text(title, style = Title) },
    text = { Text(text, style = Small) },
    confirmButton = { TextButton({ close(); action() }) { Text(yes, color = palette.alert, style = Body) } },
    dismissButton = { TextButton(close) { Text(tr("Annulla", "Cancel"), style = Body) } },
)
