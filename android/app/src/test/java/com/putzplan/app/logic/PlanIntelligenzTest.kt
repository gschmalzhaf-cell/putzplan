package com.putzplan.app.logic

import com.putzplan.app.data.HistoryEntry
import com.putzplan.app.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class PlanIntelligenzTest {

    private val tagMs = 86400000L
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun testTask(
        id: String,
        titel: String,
        raum: String = "Wohnen",
        intervall: String = "woechentlich",
        dauerMin: Int = 15,
        hilfsmittel: String = "",
        erledigt: Int = 0,
        naechstesFaellig: Long = 1_750_000_000_000L
    ) = Task(
        id = id,
        titel = titel,
        raum = raum,
        intervall = intervall,
        dauerMin = dauerMin,
        hilfsmittel = hilfsmittel,
        anleitung = "",
        erstelltAm = naechstesFaellig - 7 * tagMs,
        erstelltAus = "manuell",
        erledigt = erledigt,
        uebersprungen = 0,
        letzteDauerMin = null,
        durchschnittDauerMin = null,
        letzterAbschluss = null,
        naechstesFaellig = naechstesFaellig
    )

    @Test
    fun `prioritaet unterscheidet stark ueberfaellige Aufgaben logarithmisch statt harter Deckelung`() {
        val jetzt = 1_750_000_000_000L
        val einsUeber = testTask("t1", "Küche", intervall = "taeglich", naechstesFaellig = jetzt - 1 * tagMs)
        val fuenfUeber = testTask("t2", "Küche", intervall = "taeglich", naechstesFaellig = jetzt - 5 * tagMs)
        val zukunft = testTask("t3", "Fenster", intervall = "monatlich", naechstesFaellig = jetzt + 10 * tagMs)

        val p1 = PlanIntelligenz.prioritaet(einsUeber, jetzt)
        val p5 = PlanIntelligenz.prioritaet(fuenfUeber, jetzt)
        val pZ = PlanIntelligenz.prioritaet(zukunft, jetzt)

        assertEquals(150.0, p1, 0.01)
        assertTrue("5 Tage überfällig ($p5) muss höher sein als 1 Tag ($p1)", p5 > p1 + 30.0)
        assertTrue("Zukünftige Aufgabe muss < 0 sein", pZ < 0.0)
    }

    @Test
    fun `besuchModus zieht kommende Aufgaben herein und priorisiert Besuchsräume`() {
        data class Zeile(val id: String, val raum: String, val tageBis: Long, val prio: Double)

        val faellig = listOf(
            Zeile("keller", "Keller", 0L, 120.0),
            Zeile("bad", "Bad", 0L, 110.0)
        )
        val spaeter = listOf(
            Zeile("flur", "Flur", 2L, -10.0),
            Zeile("schlafen_fern", "Schlafen", 5L, -30.0),
            Zeile("wohnen_nah", "Wohnen", 4L, -20.0)
        )

        val ergebnis = PlanIntelligenz.waehleBesuchsAufgaben(
            faellig = faellig,
            spaeter = spaeter,
            tageBisOf = { it.tageBis },
            raumOf = { it.raum },
            prioOf = { it.prio }
        )

        val ids = ergebnis.map { it.id }
        assertTrue("Flur (in 2 Tagen) muss vorgezogen werden", "flur" in ids)
        assertTrue("Wohnen (Besuchsraum, in 4 Tagen) muss vorgezogen werden", "wohnen_nah" in ids)
        assertFalse("Schlafen in 5 Tagen gehört nicht in Besuch-Modus", "schlafen_fern" in ids)
        assertEquals("Bad (Besuchsraum) muss vor Keller liegen", "bad", ids.first())
    }

    @Test
    fun `intervallVorschlag respektiert Ablehnungs-Cooldown`() {
        val basis = 1_750_000_000_000L
        val zeiten = listOf(basis, basis + 14 * tagMs, basis + 28 * tagMs, basis + 42 * tagMs)
        val task = testTask("t1", "Bad wischen", intervall = "woechentlich", erledigt = 4)

        val vorschlag = PlanIntelligenz.intervallVorschlag(task, zeiten)
        assertNotNull(vorschlag)
        assertEquals("zweiwoechentlich", vorschlag!!.first)

        // Direkt nach Ablehnung bei erledigt=4 unterdrückt
        val unterdrueckt = PlanIntelligenz.intervallVorschlag(
            task = task.copy(erledigt = 5),
            erledigtZeiten = zeiten,
            abgelehnteIntervalle = setOf("zweiwoechentlich"),
            abgelehntBeiErledigt = 4
        )
        assertNull(unterdrueckt)

        // Nach +3 Abschlüssen (erledigt=7) darf der Vorschlag wieder erscheinen
        val wiederAktiv = PlanIntelligenz.intervallVorschlag(
            task = task.copy(erledigt = 7),
            erledigtZeiten = zeiten,
            abgelehnteIntervalle = setOf("zweiwoechentlich"),
            abgelehntBeiErledigt = 4
        )
        assertNotNull(wiederAktiv)
    }

    @Test
    fun `smartRunden gruppiert case-insensitive mit Synonymen und Lookahead`() {
        data class Zeile(val id: String, val raum: String, val dauer: Int, val mittel: List<String>, val prio: Double, val tageBis: Long)

        val faellig = listOf(
            Zeile("a", "Wohnen", 15, listOf("Staubsauger", "Mikrofasertuch"), 140.0, 0L),
            Zeile("b", "Flur", 10, listOf("staubsauger"), 120.0, 0L),
            Zeile("c", "Küche", 15, listOf("Wischmopp", "Eimer"), 130.0, 0L)
        )
        val spaeter = listOf(
            Zeile("d", "Bad", 10, listOf("Mopp"), 0.0, 2L),
            Zeile("e", "Schlafen", 10, listOf("Handstaubsauger"), 0.0, 1L)
        )

        val runden = PlanIntelligenz.smartRunden(
            zeilen = faellig,
            idOf = { it.id },
            raumOf = { it.raum },
            dauerOf = { it.dauer },
            hilfsmittelOf = { it.mittel },
            prioritaetOf = { it.prio },
            spaeterZeilen = spaeter,
            tageBisOf = { it.tageBis },
            maxRunden = 3
        )

        assertTrue("Mindestens 2 Smart-Runden erwartet", runden.size >= 2)
        val saugRunde = runden.first { it.titel.startsWith("Staubsauger") }
        assertTrue(saugRunde.taskIds.containsAll(listOf("a", "b", "e")))
        assertEquals(listOf("e"), saugRunde.lookaheadTaskIds)
        assertTrue(saugRunde.ersparnisMin > 0)

        val wischRunde = runden.first { it.titel.startsWith("Wischmopp") }
        assertTrue("Synonym Mopp/Wischmopp muss erkannt werden", wischRunde.taskIds.containsAll(listOf("c", "d")))
    }

    @Test
    fun `zeitplanMitSynergie nutzt Synergien und liefert Quick-Win-Fallback`() {
        data class Zeile(val id: String, val raum: String, val dauer: Int, val mittel: List<String>, val prio: Double, val tageBis: Long)

        val zeilen = listOf(
            Zeile("b1", "Bad", 10, listOf("Badreiniger"), 110.0, 0L),
            Zeile("b2", "Bad", 10, listOf("Badreiniger"), 110.0, 0L),
            Zeile("k1", "Küche", 10, listOf("Fettlöser"), 111.0, 0L)
        )
        val erg = PlanIntelligenz.zeitplanMitSynergie(
            zeilen = zeilen,
            budgetMin = 20,
            prioritaet = { it.prio },
            dauer = { it.dauer },
            raumOf = { it.raum },
            hilfsmittelOf = { it.mittel }
        )
        assertEquals(20, erg.gesamtMin)
        assertTrue("Bad-Synergie soll bevorzugt werden", erg.auswahl.map { it.id }.containsAll(listOf("b1", "b2")))
        assertNotNull(erg.synergieHinweis)

        // Fallback wenn keine fällige Aufgabe in 5 Min passt, aber morgen eine 5-Min-Aufgabe ansteht
        val fallbackErg = PlanIntelligenz.zeitplanMitSynergie(
            zeilen = listOf(Zeile("lang", "Wohnen", 25, emptyList(), 120.0, 0L)),
            budgetMin = 5,
            prioritaet = { it.prio },
            dauer = { it.dauer },
            raumOf = { it.raum },
            hilfsmittelOf = { it.mittel },
            spaeterZeilen = listOf(Zeile("kurz", "Bad", 5, emptyList(), -10.0, 1L)),
            tageBisOf = { it.tageBis }
        )
        assertEquals(listOf("kurz"), fallbackErg.auswahl.map { it.id })
        assertNotNull(fallbackErg.fallbackHinweis)
    }

    @Test
    fun `gewohnheitsAnalyse ist DST-sicher ueber Sommerzeitwechsel und erkennt Sonntag korrekt`() {
        // 3 aufeinanderfolgende Samstage über die Sommerzeitumstellung (Ende März 2026 in Europe/Berlin)
        val sa1 = ZonedDateTime.of(2026, 3, 21, 10, 15, 0, 0, berlin).toInstant().toEpochMilli() // CET
        val sa2 = ZonedDateTime.of(2026, 3, 28, 10, 30, 0, 0, berlin).toInstant().toEpochMilli() // CET
        val sa3 = ZonedDateTime.of(2026, 4, 4, 10, 45, 0, 0, berlin).toInstant().toEpochMilli()  // CEST
        val jetztSonntag = ZonedDateTime.of(2026, 4, 5, 18, 0, 0, 0, berlin).toInstant().toEpochMilli()

        val g = PlanIntelligenz.gewohnheitsAnalyse(listOf(sa1, sa2, sa3), jetztSonntag, berlin)
        assertEquals("Wochen-Streak darf über DST-Wechsel nicht abreißen", 3, g.wochenStreak)
        assertEquals("Samstag", g.lieblingsTag)
        assertEquals("Vormittags", g.lieblingsZeit)
        assertEquals(DayOfWeek.SATURDAY, g.empfohlenerWochentag)
        assertEquals(10, g.empfohleneStunde)

        // Sonntags-Check für wochenStartMs: muss Montag derselben Woche (30.03.2026 00:00) sein
        val wochenStart = PlanIntelligenz.wochenStartMs(jetztSonntag, berlin)
        val montagDatum = Instant.ofEpochMilli(wochenStart).atZone(berlin).toLocalDate()
        assertEquals(DayOfWeek.MONDAY, montagDatum.dayOfWeek)
        assertEquals(2026, montagDatum.year)
        assertEquals(3, montagDatum.monthValue)
        assertEquals(30, montagDatum.dayOfMonth)
    }

    @Test
    fun `PlanPrognose berechnet RaumFrische, 7-Tage-Prognose, Genauigkeit und Erinnerung`() {
        val jetzt = ZonedDateTime.of(2026, 6, 8, 9, 0, 0, 0, berlin).toInstant().toEpochMilli() // Montag
        val tasks = listOf(
            testTask("t1", "Dusche", "Bad", "woechentlich", 25, naechstesFaellig = jetzt - 3 * tagMs),
            testTask("t2", "WC", "Bad", "woechentlich", 25, naechstesFaellig = jetzt - 1 * tagMs),
            testTask("t3", "Sofa", "Wohnen", "woechentlich", 15, naechstesFaellig = jetzt + 5 * tagMs)
        )

        val frische = PlanPrognose.raumFrische(tasks, jetzt)
        assertEquals(2, frische.size)
        assertEquals("Bad", frische.first().raum)
        assertTrue("Bad muss deutlich niedrigeren Score haben als Wohnen", frische[0].score < frische[1].score)

        val prognose = PlanPrognose.wochenPrognose(tasks, tagesLimitMin = 45, jetzt = jetzt, zoneId = berlin)
        assertEquals(7, prognose.size)
        assertTrue("Heute (50 Min.) muss als überlastet markiert sein", prognose[0].ueberlastet)
        assertEquals(50, prognose[0].gesamtMinuten)
        assertEquals(15, prognose[5].gesamtMinuten)

        val history = listOf(
            HistoryEntry(1, "t1", "Dusche", "Bad", "erledigt", 24, jetzt - 7 * tagMs),
            HistoryEntry(2, "t2", "WC", "Bad", "erledigt", 25, jetzt - 5 * tagMs),
            HistoryEntry(3, "t3", "Sofa", "Wohnen", "erledigt", 15, jetzt - 2 * tagMs)
        )
        val genau = PlanPrognose.zeitGenauigkeitAusVerlauf(history, tasks)
        assertNotNull(genau)
        assertTrue(genau!!.genauigkeitProzent >= 95)
        assertEquals("genau", genau.tendenz)

        // Default-Empfehlung bei zu wenigen Daten
        val defaultEmpfehlung = PlanPrognose.empfohleneErinnerung(emptyList(), berlin)
        assertEquals(DayOfWeek.SATURDAY, defaultEmpfehlung.wochentag)
        assertEquals(10, defaultEmpfehlung.stunde)
    }
}
