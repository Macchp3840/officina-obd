package it.officina

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDateTime
import java.util.Locale

class TripsTest {
    @Before fun italian() = Locale.setDefault(Locale.ITALY)
    @After fun restore() = Locale.setDefault(before)
    private val before = Locale.getDefault()

    @get:Rule val tmp = TemporaryFolder()
    private val when_ = LocalDateTime.of(2026, 12, 27, 14, 30, 5)

    @Test fun `un viaggio scritto si rilegge uguale`() {
        val w = TripWriter(tmp.root, listOf(SPEED, BATTERY).map(SENSOR_BY_PID::getValue), when_)
        w.row(0, mapOf(SPEED to 60.0, BATTERY to 14.1))
        w.row(5000, mapOf(SPEED to 60.0))          // batteria mancante
        w.row(10000, mapOf(SPEED to 60.0, BATTERY to 13.9))
        w.row(100000, mapOf(SPEED to 60.0))        // buco di 90 s: non conta nei chilometri
        w.close()
        w.file.appendText("100,5")                 // riga tagliata a metà

        assertEquals("Secondi;Velocità (km/h);Batteria (V)", w.file.readLines()[0])
        assertEquals("0,0;60;14,1", w.file.readLines()[1])
        val t = readTrip(listTrips(tmp.root).single())
        assertEquals(when_, tripDate(w.file))
        assertEquals(100.0, t.duration, 0.01)
        assertEquals(10.0 / 60, t.km, 0.001)
        assertEquals(14.1, t.max(BATTERY)!!, 0.01)
        assertTrue(t.series.getValue(BATTERY)[1].isNaN())
    }

    @Test fun `consumo da A a B, con e senza Eco`() {
        val w = TripWriter(tmp.root, listOf(SPEED, FUEL, ECO).map(SENSOR_BY_PID::getValue), when_)
        // Un'ora a 60 km/h: metà in Eco a 2,4 l/h, metà senza a 3,6 l/h.
        for (s in 0..3600 step 5) w.row(s * 1000L, mapOf(SPEED to 60.0, FUEL to if (s <= 1800) 2.4 else 3.6, ECO to if (s <= 1800) 1.0 else 0.0))
        w.close()
        val t = readTrip(w.file)
        assertEquals(3.0, t.use().liters, 0.01)
        assertEquals(5.0, t.use().per100!!, 0.01)
        assertEquals(4.0, t.use(true).per100!!, 0.01)
        assertEquals(6.0, t.use(false).per100!!, 0.02)
        assertEquals(30.0, t.use(true).km, 0.01)
        assertEquals(0.5, t.ecoShare!!, 0.001)
    }

    @Test fun `Eco non rilevata non conta come spenta`() {
        val w = TripWriter(tmp.root, listOf(SPEED, FUEL, ECO).map(SENSOR_BY_PID::getValue), when_)
        for (s in 0..100 step 5) w.row(s * 1000L, mapOf(SPEED to 60.0, FUEL to 3.0) + if (s > 50) mapOf(ECO to 1.0) else emptyMap())
        w.close()
        assertEquals(1.0, readTrip(w.file).ecoShare!!, 0.0)
        val never = TripWriter(tmp.root, listOf(SPEED, FUEL).map(SENSOR_BY_PID::getValue), when_.plusHours(1))
        for (s in 0..100 step 5) never.row(s * 1000L, mapOf(SPEED to 60.0, FUEL to 3.0))
        never.close()
        assertEquals(null, readTrip(never.file).ecoShare)
    }

    @Test fun `l'Eco di un viaggio si corregge senza toccare il resto`() {
        for (locale in listOf(Locale.ITALY, Locale.UK)) {
            Locale.setDefault(locale)
            val w = TripWriter(tmp.root, listOf(SPEED, FUEL, ECO).map(SENSOR_BY_PID::getValue), when_)
            for (s in 0..100 step 5) w.row(s * 1000L, mapOf(SPEED to 60.0, FUEL to 3.5, ECO to if (s < 50) 0.0 else 1.0))
            w.close()
            w.file.appendText("100") // riga tagliata a metà
            val before = readTrip(w.file)
            setTripEco(w.file, true)
            assertEquals(1.0, readTrip(w.file).ecoShare!!, 0.0)
            assertEquals(before.use().liters, readTrip(w.file).use().liters, 0.0)
            assertEquals(before.km, readTrip(w.file).km, 0.0)
            assertEquals(before.seconds.toList(), readTrip(w.file).seconds.toList())
            setTripEco(w.file, null)
            assertEquals(null, readTrip(w.file).ecoShare)
            setTripEco(w.file, false)
            assertEquals(0.0, readTrip(w.file).ecoShare!!, 0.0)
            assertEquals(1, tmp.root.listFiles()!!.size)
        }
    }

    @Test fun `senza dato di consumo non inventa litri`() {
        val w = TripWriter(tmp.root, listOf(SPEED).map(SENSOR_BY_PID::getValue), when_)
        w.row(0, mapOf(SPEED to 60.0)); w.row(5000, mapOf(SPEED to 60.0)); w.close()
        val t = readTrip(w.file)
        assertEquals(null, t.max(FUEL))
        assertEquals(null, t.use().per100)
    }

    @Test fun `un viaggio si rilegge anche dopo aver cambiato lingua`() {
        for ((written, read) in listOf(Locale.ITALY to Locale.UK, Locale.UK to Locale.ITALY)) {
            Locale.setDefault(written)
            val w = TripWriter(tmp.root, listOf(RPM, SPEED, FUEL, ECO).map(SENSOR_BY_PID::getValue), when_)
            for (s in 0..120 step 5) w.row(s * 1000L, mapOf(RPM to 1500.0, SPEED to 90.0, FUEL to 4.5, ECO to 1.0))
            w.close()
            if (written == Locale.UK) assertEquals(listOf("Seconds,Engine speed (rpm),Speed (km/h),Fuel flow (l/h),Driving in Eco (1 = yes)", "0.0,1500,90,4.50,1"), w.file.readLines().take(2))
            Locale.setDefault(read)
            val t = readTrip(w.file)
            assertEquals(5.0, t.use(true).per100!!, 0.01)
            assertEquals(1500.0, t.max(RPM)!!, 0.0)
        }
    }

    @Test fun `file vuoto o estraneo`() {
        tmp.newFile("2026-12-27_10-00-00.csv"); tmp.newFile("note.csv")
        val trips = listTrips(tmp.root)
        assertEquals(1, trips.size)
        assertEquals(0.0, readTrip(trips[0]).km, 0.0)
    }
}

class ColumnsTest {
    @Test fun `la riduzione del grafico conserva i picchi`() {
        val n = 10_000
        val t = Trip(DoubleArray(n) { it.toDouble() }, mapOf(SPEED to DoubleArray(n) { if (it == 5003) 130.0 else if (it in 2000..3000) Double.NaN else 50.0 }))
        val c = t.columns(SPEED, 100)
        assertEquals(100, c.size)
        assertEquals(130.0, c.filterNotNull().maxOf { it.endInclusive }, 0.0)
        assertTrue(c[25] == null && c[99] != null)
    }
}
