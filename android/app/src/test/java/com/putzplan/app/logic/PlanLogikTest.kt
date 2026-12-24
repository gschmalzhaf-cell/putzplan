package com.putzplan.app.logic

import com.putzplan.app.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class PlanLogikTest {

    private val tagMs = 86400000L
    private val zone = ZoneId.of("Europe/Berlin")

    private fun testTask(
        id: String = "t1",
        titel: String = "Staubsaugen",
        raum: String = "Wohnen",
        intervall: String = "woechentlich",
        dauerMin: Int = 15,
        erledigt: Int = 0,
        uebersprungen: Int = 0,
        durchschnitt: Int? = null,
        naechstesFaellig: Long = 1_700_000_000_000L
    ) = Task(
        id = id,
        titel = titel,
        raum = raum,
        intervall = intervall,
        dauerMin = dauerMin,
        hilfsmittel = "Staubsauger",
        anleitung = "",
        erstelltAm = naechstesFaellig - 7 * tagMs,
        erstelltAus = "manuell",
        erledigt = erledigt,
        uebersprungen = uebersprungen,
        letzteDauerMin = durchschnitt,
        durchschnittDauerMin = durchschnitt,
        letzterAbschluss = null,
        naechstesFaellig = naechstesFaellig
    )

    @Test
    fun `lerneAusAbschluss lernt Dauer per EMA und setzt uebersprungen zurueck`() {
        val jetzt = 1_750_000_000_000L
        var task = testTask(dauerMin = 20, uebersprungen = 2)

        task = PlanLogik.lerneAusAbschluss(task, 10, jetzt)
        assertEquals(1, task.erledigt)
        assertEquals(0, task.uebersprungen)
        assertEquals(10, task.durchschnittDauerMin)
        assertEquals(10, task.dauerMin)
        assertEquals(jetzt + 7 * tagMs, task.naechstesFaellig)

        task = PlanLogik.lerneAusAbschluss(task, 20, jetzt + 7 * tagMs)
        assertEquals(2, task.erledigt)
        assertEquals(15, task.durchschnittDauerMin)

        // Ab dem 3. Abschluss: 0.65 * 15 + 0.35 * 30 = 20.25 -> 20
        task = PlanLogik.lerneAusAbschluss(task, 30, jetzt + 14 * tagMs)
        assertEquals(3, task.erledigt)
        assertEquals(20, task.durchschnittDauerMin)
    }

    @Test
    fun `ueberspringen stuft Intervall nach 3 konsekutiven Skips hoch und meldet Anpassung`() {
        val jetzt = 1_750_000_000_000L
        val t0 = testTask(intervall = "woechentlich", uebersprungen = 0)

        val r1 = PlanLogik.ueberspringenMitInfo(t0, jetzt)
        assertFalse(r1.intervallAngepasst)
        assertEquals(1, r1.task.uebersprungen)
        assertEquals("woechentlich", r1.task.intervall)

        val r2 = PlanLogik.ueberspringenMitInfo(r1.task, jetzt + tagMs)
        assertFalse(r2.intervallAngepasst)
        assertEquals(2, r2.task.uebersprungen)

        val r3 = PlanLogik.ueberspringenMitInfo(r2.task, jetzt + 2 * tagMs)
        assertTrue(r3.intervallAngepasst)
        assertEquals("zweiwoechentlich", r3.neuesIntervall)
        assertEquals("zweiwoechentlich", r3.task.intervall)
        assertEquals(0, r3.task.uebersprungen)
        assertNull(r3.task.intervallVorschlag)
        assertEquals(jetzt + 2 * tagMs + 14 * tagMs, r3.task.naechstesFaellig)
    }

    @Test
    fun `ueberspringen stuft jaehrlich nicht weiter hoch`() {
        val jetzt = 1_750_000_000_000L
        val t = testTask(intervall = "jaehrlich", uebersprungen = 2)
        val erg = PlanLogik.ueberspringenMitInfo(t, jetzt)
        assertFalse(erg.intervallAngepasst)
        assertEquals("jaehrlich", erg.task.intervall)
    }

    @Test
    fun `pausierePlan schiebt ueberfaellige und zukuenftige Aufgaben sauber nach hinten`() {
        val jetzt = 1_750_000_000_000L
        val ueberfaellig = testTask(id = "u", naechstesFaellig = jetzt - 5 * tagMs)
        val zukuenftig = testTask(id = "z", naechstesFaellig = jetzt + 3 * tagMs)

        val pausiert = PlanLogik.pausierePlan(listOf(ueberfaellig, zukuenftig), pauseTage = 7, jetzt = jetzt)
        // Überfällige startet ab jetzt + 7 Tage (keine rote Lawine nach Rückkehr)
        assertEquals(jetzt + 7 * tagMs, pausiert[0].naechstesFaellig)
        // Zukünftige verschiebt sich um weitere 7 Tage auf +10 Tage
        assertEquals(jetzt + 10 * tagMs, pausiert[1].naechstesFaellig)
    }

    @Test
    fun `entzerreUeberfaellige greift erst ab 4 ueberfaelligen Aufgaben und verteilt auf Folgetage`() {
        val mittwoch = ZonedDateTime.of(2026, 6, 10, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

        // Nur 3 überfällige Aufgaben -> keine Entzerrung
        val drei = (1..3).map { i ->
            testTask(id = "t$i", dauerMin = 20, naechstesFaellig = mittwoch - i * tagMs)
        }
        assertTrue(PlanLogik.entzerreUeberfaellige(drei, jetzt = mittwoch, zoneId = zone).isEmpty())

        // 6 überfällige Aufgaben à 20 Min. -> mindestens 2 bleiben heute, Rest wird verteilt
        val sechs = (1..6).map { i ->
            testTask(id = "t$i", titel = "Aufgabe $i", dauerMin = 20, naechstesFaellig = mittwoch - i * tagMs)
        }
        val verschoben = PlanLogik.entzerreUeberfaellige(
            tasks = sechs,
            maxProTagMin = 35,
            verteilTage = 4,
            bevorzugterTag = DayOfWeek.SATURDAY,
            jetzt = mittwoch,
            zoneId = zone
        )
        assertEquals(4, verschoben.size)
        // Die 2 dringendsten (t6 und t5) bleiben heute und sind nicht in verschoben
        assertFalse(verschoben.any { it.id == "t6" || it.id == "t5" })
        // Alle verschobenen Aufgaben liegen strikt in der Zukunft (nach mittwoch)
        assertTrue(verschoben.all { it.naechstesFaellig > mittwoch })
    }
}
