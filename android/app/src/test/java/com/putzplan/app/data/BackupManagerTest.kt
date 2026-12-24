package com.putzplan.app.data

import com.putzplan.app.net.BildKonverter
import com.putzplan.app.notifications.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BackupManagerTest {

    private fun beispielTask(
        id: String = "t-1",
        titel: String = "Bad wischen",
        intervall: String = "woechentlich"
    ) = Task(
        id = id,
        titel = titel,
        raum = "Bad",
        intervall = intervall,
        dauerMin = 15,
        hilfsmittel = "Wischmopp,Badreiniger",
        anleitung = "Gründlich wischen.",
        erstelltAm = 1_700_000_000_000L,
        erstelltAus = "manuell",
        erledigt = 4,
        uebersprungen = 1,
        letzteDauerMin = 12,
        durchschnittDauerMin = 14,
        letzterAbschluss = 1_700_500_000_000L,
        naechstesFaellig = 1_701_104_800_000L,
        intervallVorschlag = "zweiwoechentlich",
        vorschlagBegruendung = "Alle 14 Tage reicht."
    )

    @Test
    fun roundtripErhaeltAlleFelderOhneApiKey() {
        val task = beispielTask()
        val history = listOf(
            HistoryEntry(
                id = 42,
                taskId = task.id,
                titel = task.titel,
                raum = task.raum,
                aktion = "erledigt",
                dauerMin = 12,
                zeitpunkt = 1_700_500_000_000L
            )
        )
        val fotos = listOf(
            FotoErkenntnis(
                id = 7,
                raum = "Bad",
                model = "mistral-vision",
                zeitpunkt = 1_700_400_000_000L,
                analyseJson = """{"raum":"Bad","beobachtungen":["Kalk"],"aufgaben":[]}"""
            )
        )

        val json = BackupManager.encodeBackup(
            tasks = listOf(task),
            history = history,
            fotoErkenntnisse = fotos,
            appVersion = "2.7.0",
            exportiertAm = 1_700_600_000_000L
        )
        assertFalse(json.contains("mistral_key", ignoreCase = true))
        assertFalse(json.contains("apiKey", ignoreCase = true))

        val decoded = BackupManager.decodeBackup(json).getOrThrow()
        assertEquals(BackupManager.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertEquals("2.7.0", decoded.appVersion)

        val (entTasks, entHistory, entFotos) = BackupManager.toEntities(decoded)
        assertEquals(listOf(task), entTasks)
        assertEquals(1, entHistory.size)
        assertEquals(0L, entHistory.first().id) // autoGenerate reset
        assertEquals(task.id, entHistory.first().taskId)
        assertEquals(1, entFotos.size)
        assertEquals("Bad", entFotos.first().raum)
    }

    @Test
    fun decodeBereinigtUngueltigeIntervalleDauerUndLeereTasks() {
        val raw = """
            {
              "schemaVersion": 1,
              "exportiertAm": 1700000000000,
              "tasks": [
                {
                  "id": "t-ok",
                  "titel": "  Staubsaugen  ",
                  "raum": "  ",
                  "intervall": "unbekannt",
                  "dauerMin": -5,
                  "erledigt": -2,
                  "intervallVorschlag": "kaputt",
                  "vorschlagBegruendung": "sollte weg"
                },
                {
                  "id": "t-ok",
                  "titel": "Duplikat-ID"
                },
                {
                  "id": "t-leer",
                  "titel": "   "
                }
              ],
              "history": [
                {"taskId": "t-ok", "titel": "Staubsaugen", "aktion": "erledigt", "dauerMin": 0, "zeitpunkt": 1700000001000},
                {"taskId": "t-ok", "titel": "", "aktion": "erledigt", "zeitpunkt": 1700000001000}
              ]
            }
        """.trimIndent()

        val payload = BackupManager.decodeBackup(raw).getOrThrow()
        assertEquals(1, payload.tasks.size)
        val t = payload.tasks.first()
        assertEquals("Staubsaugen", t.titel)
        assertEquals("Sonstiges", t.raum)
        assertEquals("woechentlich", t.intervall)
        assertEquals(1, t.dauerMin)
        assertEquals(0, t.erledigt)
        assertNull(t.intervallVorschlag)
        assertNull(t.vorschlagBegruendung)

        assertEquals(1, payload.history.size)
        assertNull(payload.history.first().dauerMin)
    }

    @Test
    fun decodeLehntLeereDateiUndZukuenftigeSchemaVersionAb() {
        assertTrue(BackupManager.decodeBackup("   ").isFailure)
        val zukunft = """{"schemaVersion": 99, "tasks": []}"""
        assertTrue(BackupManager.decodeBackup(zukunft).isFailure)
    }

    @Test
    fun vorschlagDateinameFormatiertIsoDatum() {
        val ts = ZonedDateTime.of(2026, 12, 24, 10, 0, 0, 0, ZoneId.systemDefault())
            .toInstant().toEpochMilli()
        assertEquals("putzplan-backup-2026-12-24.json", BackupManager.vorschlagDateiname(ts))
    }

    @Test
    fun bildKonverterSkaliertRunterAberNiemalsHoch() {
        assertEquals(400 to 300, BildKonverter.berechneZielgroesse(400, 300, 1280))
        assertEquals(1280 to 960, BildKonverter.berechneZielgroesse(4000, 3000, 1280))
        assertEquals(640 to 1280, BildKonverter.berechneZielgroesse(1500, 3000, 1280))

        assertEquals(1, BildKonverter.berechneInSampleSize(800, 600, 1280))
        assertEquals(2, BildKonverter.berechneInSampleSize(4000, 3000, 1280))
        assertEquals(4, BildKonverter.berechneInSampleSize(6000, 4000, 1280))
    }

    @Test
    fun reminderSchedulerBerechnetNaechstenZielzeitpunktKorrekt() {
        val zone = ZoneId.of("Europe/Berlin")
        val morgens = ZonedDateTime.of(2026, 12, 24, 8, 30, 0, 0, zone)
        // Ziel 10:00 am selben Tag -> 1,5 Stunden = 5.400.000 ms
        assertEquals(5_400_000L, ReminderScheduler.berechneInitialDelayMs(10, morgens))

        val abends = ZonedDateTime.of(2026, 12, 24, 18, 0, 0, 0, zone)
        // Ziel 10:00 am nächsten Tag -> 16 Stunden = 57.600.000 ms
        assertEquals(57_600_000L, ReminderScheduler.berechneInitialDelayMs(10, abends))
    }
}
