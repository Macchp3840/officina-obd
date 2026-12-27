package it.officina

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale

class ObdTest {
    @Before fun italian() = Locale.setDefault(Locale.ITALY)
    @After fun restore() = Locale.setDefault(before)
    private val before = Locale.getDefault()

    private val fake = FakeCar()
    private var elm = Elm327(fake.input, fake.output).apply { init(); findCar() }

    @Test fun `le formule dei sensori danno i valori dello standard`() {
        fun d(pid: Int, vararg b: Int) = SENSOR_BY_PID.getValue(pid).decode(b)!!
        assertEquals(1726.0, d(RPM, 0x1A, 0xF8), 0.01)
        assertEquals(83.0, d(COOLANT, 0x7B), 0.01)
        assertEquals(100.0, d(0x49, 0xFF), 0.01)
        assertEquals(350.0, d(0x23, 0x0D, 0xAC), 0.01)
        assertNull("un byte su due non basta", SENSOR_BY_PID.getValue(RPM).decode(intArrayOf(0x1A)))
        assertEquals(1.3, boost(mapOf(MANIFOLD to 230.0, BAROMETER to 100.0))!!, 0.001)
    }

    @Test fun `i codici errore si leggono nelle quattro famiglie`() {
        assertEquals("P0401", faultCode(0x04, 0x01))
        assertEquals("P2463", faultCode(0x24, 0x63))
        assertEquals("P0A1F", faultCode(0x0A, 0x1F))
        assertEquals("C1234", faultCode(0x52, 0x34))
        assertEquals("U0100", faultCode(0xC1, 0x00))
    }

    @Test fun `messaggi lunghi e centraline mescolate`() {
        val m = parseFrames("7E8100A430404012380\r7E9024300AAAAAAAAAA\r7E821029924630000\r")
        assertArrayEquals(intArrayOf(0x43, 4, 4, 1, 0x23, 0x80, 2, 0x99, 0x24, 0x63), m["7E8"])
        assertArrayEquals(intArrayOf(0x43, 0), m["7E9"])
    }

    @Test fun `auto con CAN a 29 bit`() {
        val car = FakeCar(can29 = true)
        val e = Elm327(car.input, car.output).apply { init() }
        assertTrue(e.findCar().contains(RPM))
        assertEquals(listOf("P0401", "P2380", "P0299", "P2463"), e.readFaults().confirmed!!.map { it.code })
        assertTrue(e.readFaults().confirmed!!.all { it.ecu in ENGINE })
        val m = parseFrames("18DAF110037F0422\r18DAF1180144AAAAAAAAAAAA\r")
        assertEquals(setOf("18DAF110", "18DAF118"), m.keys)
        val off = FakeCar(off = true)
        assertTrue(Elm327(off.input, off.output).apply { init() }.findCar().isEmpty())
    }

    @Test fun `un messaggio a cui manca un pezzo viene scartato`() {
        assertTrue(parseFrames("7E8100A430404012380\r").isEmpty())
        assertTrue(parseFrames("7E8100A430404012380\r7E822029924630000\r").isEmpty())
        for (s in listOf("NO DATA", "UNABLE TO CONNECT", "CAN ERROR", "?", "7E804410C1AF8<RX ERROR", ""))
            assertTrue(s, parseFrames(s).isEmpty())
    }

    @Test fun `lettura e cancellazione errori`() {
        val f = elm.readFaults()
        assertEquals(listOf("P0401", "P2380", "P0299", "P2463"), f.confirmed!!.map { it.code })
        assertEquals(listOf("P0670"), f.pending!!.map { it.code })
        assertEquals("P0401", f.freeze!!.code)
        assertEquals(88.0, f.freeze!!.values.getValue(COOLANT), 0.01)

        assertNotNull("a motore acceso non deve cancellare", elm.clearFaults())
        assertTrue(!fake.cleared)
        fake.rpmFixed = 0
        assertNull(elm.clearFaults())
        assertEquals(Faults(emptyList(), emptyList(), null), elm.readFaults())
    }

    @Test fun `verso l'auto escono solo letture e la cancellazione`() {
        // Attuatori, configurazione, accesso protetto, riprogrammazione, riavvio centraline, frame liberi.
        for (cmd in listOf("0104", "020400", "222806", "2F1234", "2E1234", "3101", "2701", "3400", "1101", "1003", "08", "0100;04", "04 ", "ATSH7E1", "ATSH745", "ATSP0", "ATTP8", "222802", "22F190", "22280", "100322", "0904", "ATMA", "", "0101\r04"))
            assertThrows(cmd, IllegalArgumentException::class.java) { elm.send(cmd) }
    }

    @Test fun `non cancella in movimento e distingue il rifiuto`() {
        fake.rpmFixed = 0
        fake.speedFixed = 30
        assertTrue(elm.clearFaults()!!.contains("movimento"))
        fake.speedFixed = 0
        fake.refuseClear = true
        assertTrue(elm.clearFaults()!!.contains("rifiutata"))
        assertTrue(!fake.cleared)
    }

    @Test fun `auto muta non vuol dire nessun errore`() {
        val off = FakeCar(off = true)
        val mute = Elm327(off.input, off.output).apply { init() }
        assertEquals(Faults(null, null, null), mute.readFaults())
        assertNull(mute.readReadiness())
        assertNotNull(mute.clearFaults())
    }

    @Test fun `sensori disponibili e lettura dal vivo`() {
        val pids = elm.supportedPids()
        assertTrue(pids.containsAll(listOf(RPM, SPEED, COOLANT, 0x23, 0x49)))
        assertTrue(0x5C !in pids)
        assertEquals(88.0, elm.read(SENSOR_BY_PID.getValue(COOLANT))!!, 0.01)
        assertEquals(14.1, elm.voltage()!!, 0.01)
    }

    @Test fun `controlli per la revisione`() {
        val r = elm.readReadiness()!!
        assertTrue(r.lampOn)
        assertEquals(4, r.faultCount)
        assertEquals(4210, r.kmSinceClear)
        assertEquals(listOf("Sensori gas di scarico"), r.monitors.filter { !it.ready }.map { it.name })
        assertTrue(r.monitors.any { it.name == "Filtro antiparticolato (FAP)" && it.ready })
    }

    @Test fun `adattatore scollegato o che non capisce`() {
        val empty = object : InputStream() { override fun available() = 0; override fun read() = -1 }
        assertThrows(IOException::class.java) { Elm327(empty, ByteArrayOutputStream()).send("ATZ", 20) }
        assertThrows(IOException::class.java) { Elm327(NoData(), ByteArrayOutputStream()).init() }
    }

    @Test fun `elenco codici leggibile`() {
        val lines = File("src/main/assets/codici.tsv").readLines().map { it.split('\t') }
        assertTrue(lines.size > 9000 && lines.all { it.size == 3 && it[0].length == 5 && it[2].isNotEmpty() })
        assertEquals("EGR: flusso insufficiente", lines.first { it[0] == "P0401" }[1])
    }

    /** Adattatore che risponde quello che si vuole a un comando preciso, e tiene nota di cosa ha ricevuto. */
    private class Script(private vararg val replies: Pair<String, String>) {
        val sent = mutableListOf<String>()
        private var pending = ""
        private val line = StringBuilder()
        val elm = Elm327(
            object : InputStream() {
                override fun available() = pending.length
                override fun read(): Int = pending[0].code.also { pending = pending.drop(1) }
            },
            object : java.io.OutputStream() {
                override fun write(b: Int) {
                    if (b != 13) { line.append(b.toChar()); return }
                    sent += line.toString()
                    pending = (replies.toMap()[line.toString()] ?: if (line.toString() == "ATZ") "ELM327 v1.5" else if (line.startsWith("AT")) "OK" else "NO DATA") + "\r\r>"
                    line.clear()
                }
            },
        ).apply { init() }
    }

    @Test fun `ascolto interrotto a metà, nessuna lettura diventa una cancellazione`() {
        fake.eco = true
        for (cmd in listOf("ATCAF1", "ATAR", "ATCRA65B")) {
            fake.refuse = ""
            elm = Elm327(fake.input, fake.output).apply { init(); findCar() }
            fake.refuse = cmd
            assertThrows(cmd, IOException::class.java) { elm.readEco(EcoSignal("65B", 39, true)) }
            // Da qui in poi non deve uscire più niente, qualunque sensore si chieda.
            for (s in SENSORS.filter { it.pid > 0 }) assertThrows(IOException::class.java) { elm.read(s) }
            assertThrows(IOException::class.java) { elm.send("04") }
            assertTrue(cmd, !fake.cleared)
        }
        // E senza conferma di ATCAF1 il collegamento non parte nemmeno.
        fake.refuse = "ATCAF1"
        assertThrows(IOException::class.java) { Elm327(fake.input, fake.output).init() }
    }

    @Test fun `adattatore riavviato da un calo di tensione si riconosce`() {
        fake.restart = true
        assertThrows(IOException::class.java) { elm.read(SENSOR_BY_PID.getValue(COOLANT)) }
        assertThrows(IOException::class.java) { elm.read(SENSOR_BY_PID.getValue(COOLANT)) }
        // Anche se succede mentre si ascolta il tasto Eco.
        elm = Elm327(fake.input, fake.output).apply { init(); findCar(); set("ATCAF0"); set("ATCRA65B") }
        fake.restart = true
        assertThrows(IOException::class.java) { elm.listen(200, 1) }
        assertThrows(IOException::class.java) { elm.set("ATCAF1") }
        elm = Elm327(fake.input, fake.output).apply { init(); findCar() } // ricollegandosi torna tutto
        assertEquals(88.0, elm.read(SENSOR_BY_PID.getValue(COOLANT))!!, 0.01)
    }

    @Test fun `dopo un comando senza risposta non scrive più niente`() {
        val out = ByteArrayOutputStream()
        val e = Elm327(object : InputStream() { override fun available() = 0; override fun read() = -1 }, out)
        assertThrows(IOException::class.java) { e.send("ATRV", 20) }
        val before = out.size()
        assertThrows(IOException::class.java) { e.send("ATRV", 20) }
        assertThrows(IOException::class.java) { e.send("04", 20) }
        assertEquals(before, out.size())
    }

    @Test fun `senza velocità non cancella`() {
        fake.rpmFixed = 0
        fake.missing = setOf(SPEED)
        assertTrue(elm.clearFaults()!!.contains("velocità"))
        assertTrue(!fake.cleared)
    }

    @Test fun `centralina motore muta o a metà non vuol dire nessun guasto`() {
        for (reply in listOf("7E8100A430404012380\r7E9024300", "7E8037F0322\r7E9024300", "7E9024300")) {
            val f = Script("03" to reply).elm.readFaults()
            assertEquals(reply, emptyList<Fault>(), f.confirmed)
            assertTrue(reply, f.partial)
        }
        // Chi dice di non avere la funzione ha comunque risposto.
        assertTrue(!Script("03" to "7E8024300\r7E9037F0311").elm.readFaults().partial)
        assertTrue(!elm.readFaults().partial)
    }

    @Test fun `cancellazione ancora in corso non è un rifiuto`() {
        val s = Script("010C" to "7E804410C0000", "010D" to "7E803410D00", "04" to "7E8037F0478")
        assertTrue(s.elm.clearFaults()!!.contains("lavorando"))
        assertEquals(1, s.sent.count { it == "04" })
    }

    @Test fun `la revisione ascolta solo il motore e solo la risposta giusta`() {
        assertNull(Script("0101" to "7E906410100000000").elm.readReadiness())
        assertNull(Script("0101" to "7E8064100FFFFFFFF").elm.readReadiness())
        assertEquals(0, Script("0101" to "18DAF10E06410181000000\r18DAF11006410100000000").elm.readReadiness()!!.faultCount)
    }

    @Test fun `rete sbagliata si riconosce dagli errori di fila`() {
        val s = Script("0100" to "CAN ERROR")
        repeat(3) { assertTrue(s.elm.findCar().isEmpty()) }
        assertEquals(6, s.elm.canErrors)
        assertNull(s.elm.protocol)
        assertTrue(s.sent.none { it.startsWith("ATSP") })
    }

    @Test fun `gasolio iniettato solo su Renault e poi si torna a parlare a tutte`() {
        elm.findInjection()
        assertTrue(elm.injection)
        assertTrue(elm.read(SENSOR_BY_PID.getValue(INJECTED))!! in 5.0..32.0)
        assertEquals(88.0, elm.read(SENSOR_BY_PID.getValue(COOLANT))!!, 0.01) // la finta auto tace se l'indirizzo è sbagliato

        val other = FakeCar(vin = "WVW" + "0".repeat(14))
        val e = Elm327(other.input, other.output).apply { init(); findCar(); findInjection() }
        assertTrue(!e.injection)
        val unknown = FakeCar(vin = null)
        assertTrue(Elm327(unknown.input, unknown.output).apply { init(); findCar(); findInjection() }.injection)
    }

    @Test fun `la prova guidata trova il tasto Eco e solo quello`() {
        fake.rpmFixed = 0
        fun look(eco: Boolean, ids: Collection<String>? = null) = run { fake.eco = eco; elm.snapshot(ids, if (ids == null) 2 else 4, quietMs = 20) }
        val off = look(false)
        assertEquals(setOf("186", "217", "35C", "5D7", "65B"), off.keys)
        var found = ecoCandidates(off, look(true, off.keys))
        assertTrue(EcoSignal("65B", 39, true) in found)
        found = found.confirmedBy(look(false, found.map { it.id }), false).confirmedBy(look(true, found.map { it.id }), true)
        assertEquals(listOf(EcoSignal("65B", 39, true)), found)

        // Dopo l'ascolto le letture normali devono tornare, a tutte le centraline.
        assertEquals(true, elm.readEco(found[0]))
        fake.eco = false
        assertEquals(false, elm.readEco(found[0]))
        assertNull(elm.readEco(EcoSignal("123", 0, true)))
        assertEquals(88.0, elm.read(SENSOR_BY_PID.getValue(COOLANT))!!, 0.01)
        assertEquals(4, elm.readFaults().confirmed!!.size)
        assertEquals(found[0], EcoSignal.parse(found[0].toString()))
        assertNull(EcoSignal.parse(null))
    }

    @Test fun `righe tagliate e bit che ballano non contano`() {
        assertEquals(mapOf("65B" to "0000000100000010"), steadyBits("65B0102\r65B01\r65B010\rBUFFER FULL\r"))
        assertEquals("000000?1", steadyBits("12301\r12303\r").getValue("123"))
        assertTrue(ecoCandidates(mapOf("123" to "?0"), mapOf("123" to "10")).isEmpty())
    }

    @Test fun `consumo calcolato`() {
        // 10 mg per iniezione a 2000 giri: 4000 iniezioni al minuto, 2,4 kg l'ora.
        assertEquals(2.4 / 0.835, fuel(mapOf(INJECTED to 10.0, RPM to 2000.0), petrol = false)!!, 1e-6)
        assertEquals(0.0, fuel(mapOf(INJECTED to 4.0, RPM to 0.0), petrol = false)!!, 0.0)
        assertEquals(0.99, fuel(mapOf(MAF to 3.0), petrol = true)!!, 0.01) // 3 g/s, minimo tipico
        assertNull(fuel(mapOf(MAF to 3.0), petrol = false))
        assertEquals("quello dichiarato dall'auto vince", null, calculated(mapOf(FUEL to 5.0, MAF to 3.0), true)[FUEL])
    }

    /** Risponde sempre NO DATA, come un adattatore con il quadro spento. */
    private class NoData : InputStream() {
        private var i = 0
        private val text = "NO DATA\r\r>"
        private var drained = false
        // Prima di ogni comando chi legge svuota i resti: la risposta deve comparire solo dopo.
        override fun available(): Int = if (!drained && i == 0) { drained = true; 0 } else 1
        override fun read(): Int = text[i].code.also { i++; if (i == text.length) { i = 0; drained = false } }
    }
}
