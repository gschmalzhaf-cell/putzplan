package com.putzplan.app.logic

import com.putzplan.app.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplikatUndVorratsLogikTest {

    private val tagMs = 86400000L

    private fun testTask(
        id: String,
        titel: String,
        raum: String,
        hilfsmittel: String = "",
        naechstesFaellig: Long = 1_750_000_000_000L
    ) = Task(
        id = id,
        titel = titel,
        raum = raum,
        intervall = "woechentlich",
        dauerMin = 15,
        hilfsmittel = hilfsmittel,
        anleitung = "",
        erstelltAm = naechstesFaellig - 7 * tagMs,
        erstelltAus = "manuell",
        erledigt = 0,
        uebersprungen = 0,
        letzteDauerMin = null,
        durchschnittDauerMin = null,
        letzterAbschluss = null,
        naechstesFaellig = naechstesFaellig
    )

    @Test
    fun `DuplikatErkennung erkennt Synonyme und Umformulierungen im selben Raum`() {
        val vorhanden = listOf(
            testTask("1", "Staubsaugen", "Wohnzimmer"),
            testTask("2", "WC putzen", "Bad"),
            testTask("3", "Dusche reinigen", "Bad")
        )

        // Umformuliert & Raum-Synonym Wohnen <-> Wohnzimmer
        val treffer1 = DuplikatErkennung.findeDuplikat("Boden staubsaugen", "Wohnen", vorhanden)
        assertNotNull(treffer1)
        assertEquals("1", treffer1!!.taskId)

        // Synonym Toilette <-> WC
        val treffer2 = DuplikatErkennung.findeDuplikat("Toilette reinigen", "Badezimmer", vorhanden)
        assertNotNull(treffer2)
        assertEquals("2", treffer2!!.taskId)

        // Kein Fehlalarm zwischen „Spiegel reinigen“ und „Dusche reinigen“ im selben Raum
        val keinTreffer = DuplikatErkennung.findeDuplikat("Spiegel reinigen", "Bad", vorhanden)
        assertNull("Unterschiedliche Objekte mit Verb 'reinigen' dürfen kein Duplikat sein", keinTreffer)

        // Gleicher Titel in explizit anderem Raum erlaubt
        val andererRaum = DuplikatErkennung.findeDuplikat("Staubsaugen", "Schlafen", vorhanden)
        assertNull("Staubsaugen in anderem Raum soll zulässig sein", andererRaum)
    }

    @Test
    fun `SaisonLogik filtert Fuzzy-Duplikate und mappt auf bestehende Raeume`() {
        val vorhanden = listOf(
            testTask("1", "Fensterscheiben putzen", "Wohnzimmer")
        )
        val offen = SaisonLogik.offeneSaisonVorschlaege(
            monat = 4,
            vorhandeneTasks = vorhanden,
            vorhandeneRaeume = listOf("Wohnzimmer", "Flur")
        )
        assertFalse("Fenster reinigen muss per Fuzzy-Duplikat ausgefiltert werden", offen.any { it.titel.contains("Fenster") })
        assertTrue("Raum muss auf bestehendes 'Wohnzimmer' gemappt werden", offen.any { it.raum == "Wohnzimmer" })
    }

    @Test
    fun `VorratsLogik aggregiert, normalisiert Synonyme und erzeugt Einkaufsliste`() {
        val jetzt = 1_750_000_000_000L
        val tasks = listOf(
            testTask("1", "Spiegel", "Bad", "Glasreiniger, Mikrofasertuch", jetzt),
            testTask("2", "Fenster", "Wohnen", "fensterreiniger, Mikrofasertücher", jetzt + 3 * tagMs),
            testTask("3", "Keller", "Keller", "Spezialbesen", jetzt + 30 * tagMs) // außerhalb 7 Tage
        )

        val woche = VorratsLogik.benoetigteHilfsmittel(
            tasks = tasks,
            horizontTage = 7,
            jetzt = jetzt,
            nachkaufSchluessel = setOf("Glasreiniger")
        )

        assertEquals(2, woche.size)
        // Nachkaufen-Eintrag steht ganz oben
        assertEquals("Glasreiniger", woche.first().name)
        assertTrue(woche.first().nachkaufen)
        assertEquals(2, woche.first().anzahlAufgaben)
        assertFalse("Aufgabe in 30 Tagen gehört nicht in 7-Tage-Check", woche.any { it.name == "Spezialbesen" })

        val liste = VorratsLogik.einkaufslisteText(woche)
        assertTrue(liste.contains("- [ ] Glasreiniger (2 Aufgaben)"))
        assertFalse(liste.contains("Mikrofasertuch"))
    }
}
