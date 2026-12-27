package it.officina

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { OfficinaTheme { App() } }
    }
}

private val TABS get() = listOf(tr("Dal vivo", "Live") to R.drawable.ic_live, tr("Guasti", "Faults") to R.drawable.ic_faults, tr("Revisione", "Inspection") to R.drawable.ic_check, tr("Viaggi", "Trips") to R.drawable.ic_trips)
private const val FAULTS = 1
private const val TRIPS = 3

@Composable
private fun App() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openTrip by rememberSaveable { mutableStateOf<String?>(null) }
    var ecoTest by rememberSaveable { mutableStateOf(false) }
    var data by rememberSaveable { mutableStateOf(false) }
    val status by Session.status.collectAsState()
    val p = palette

    BackHandler(enabled = tab != 0 || openTrip != null || ecoTest || data) { if (openTrip != null) openTrip = null else if (ecoTest) ecoTest = false else if (data) data = false else tab = 0 }

    Column(Modifier.fillMaxSize().background(p.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
            val trip = openTrip
            when {
                tab == TRIPS && trip != null -> TripScreen(File(trip)) { openTrip = null }
                tab == TRIPS -> TripsScreen { openTrip = it.path }
                status == Status.Off || status == Status.Connecting -> ConnectScreen(status == Status.Connecting)
                tab == 0 && ecoTest -> EcoScreen { ecoTest = false; data = false }
                tab == 0 && data -> DataScreen({ data = false }) { ecoTest = true }
                tab == 0 -> LiveScreen(status, { tab = FAULTS }, { data = true })
                tab == FAULTS -> FaultsScreen()
                else -> ReadinessScreen()
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            TABS.forEachIndexed { i, (name, icon) ->
                val color = if (i == tab) p.primary else p.muted
                Column(
                    Modifier.weight(1f).selectable(i == tab, role = Role.Tab) { tab = i; openTrip = null; ecoTest = false; data = false }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(painterResource(icon), null, Modifier.size(20.dp), color)
                    Text(name, Modifier.padding(top = 4.dp), color, style = Tiny)
                }
            }
        }
    }
}
