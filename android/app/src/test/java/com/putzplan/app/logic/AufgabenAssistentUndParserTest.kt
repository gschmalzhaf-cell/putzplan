package com.putzplan.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AufgabenAssistentUndParserTest {

    @Test
    fun `AufgabenParser erkennt Intervall, Raum, Dauer und bereinigt Titel`() {
        val p1 = AufgabenParser.parse("Alle 2 Wochen Bad Spiegel putzen 10 Min")
        assertEquals("zweiwoechentlich", p1.erkanntesIntervall)
        assertEquals("Bad", p1.erkannterRaum)
        assertEquals(10, p1.erkannteDauerMin)
        assertEquals("Spiegel putzen", p1.bereinigterTitel)
        assertTrue(p1.hatStrukturierteTreffer)

        val p2 = AufgabenParser.parse("Täglich Arbeitsplatte abwischen 5m in der Küche")
        assertEquals("taeglich", p2.erkanntesIntervall)
        assertEquals("Küche", p2.erkannterRaum)
        assertEquals(5, p2.erkannteDauerMin)
        assertEquals("Arbeitsplatte abwischen", p2.bereinigterTitel)

        val p3 = AufgabenParser.parse("Monatlich 1,5 Std Fenster im Wohnzimmer", listOf("Wohnzimmer", "Bad"))
        assertEquals("monatlich", p3.erkanntesIntervall)
        assertEquals("Wohnzimmer", p3.erkannterRaum)
        assertEquals(90, p3.erkannteDauerMin)
    }

    @Test
    fun `AufgabenParser erkennt benutzerdefinierte Raeume`() {
        val p = AufgabenParser.parse("Wöchentlich Kinderzimmer aufräumen 15 Min", listOf("Kinderzimmer", "Gäste-WC"))
        assertEquals("Kinderzimmer", p.erkannterRaum)
        assertEquals("woechentlich", p.erkanntesIntervall)
        assertEquals(15, p.erkannteDauerMin)
    }

    @Test
    fun `AufgabenAssistent erkennt Raum im Titel statt starrem Default-Raum`() {
        val v = AufgabenAssistent.vorschlagFuer("Fenster im Bad putzen")
        assertNotNull(v)
        assertEquals("Bad", v!!.raum)
        assertEquals("quartal", v.intervall)
        assertTrue(v.hilfsmittel.any { it.contains("Glasreiniger") })
    }

    @Test
    fun `AufgabenAssistent bevorzugt spezifische Treffer und mappt auf Nutzerräume`() {
        // Spülmaschine darf nicht fälschlich auf „spüle“ (täglich) matchen
        val spuel = AufgabenAssistent.vorschlagFuer("Spülmaschine reinigen")
        assertNotNull(spuel)
        assertEquals("monatlich", spuel!!.intervall)
        assertTrue(spuel.hilfsmittel.any { it.contains("Maschinenreiniger") })

        // „Staubsaugen“ mappt auf bestehenden Nutzerraum „Wohnzimmer“ statt „Wohnen“
        val saugen = AufgabenAssistent.vorschlagFuer("Staubsaugen", listOf("Wohnzimmer", "Küche"))
        assertNotNull(saugen)
        assertEquals("Wohnzimmer", saugen!!.raum)

        // Zu kurze Eingabe liefert null
        assertNull(AufgabenAssistent.vorschlagFuer("ab"))
    }

    @Test
    fun `AufgabenAssistent deckt neue Vorlagen ab`() {
        val kaffee = AufgabenAssistent.vorschlagFuer("Kaffeemaschine entkalken")
        assertNotNull(kaffee)
        assertEquals("Küche", kaffee!!.raum)
        assertEquals("zweiwoechentlich", kaffee.intervall)

        val dunst = AufgabenAssistent.vorschlagFuer("Dunstabzugshaube")
        assertNotNull(dunst)
        assertEquals("monatlich", dunst!!.intervall)
    }
}
