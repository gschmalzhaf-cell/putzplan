package com.putzplan.app.data

import androidx.room.withTransaction
import com.putzplan.app.logic.DuplikatErkennung
import com.putzplan.app.logic.Konstanten
import com.putzplan.app.logic.PlanIntelligenz
import com.putzplan.app.logic.PlanLogik
import com.putzplan.app.logic.PlanPrognose
import com.putzplan.app.net.FotoAnalyse
import com.putzplan.app.net.FotoPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

data class PlanZeile(
    val task: Task,
    val ueberfaellig: Boolean,
    val tageBis: Long,
    val prioritaet: Double
)

data class Vorschlag(
    val taskId: String,
    val titel: String,
    val raum: String,
    val intervallAktuell: String,
    val intervallVorschlag: String,
    val begruendung: String,
    val erledigtZaehler: Int = 0
)

data class Plan(
    val zeilen: List<PlanZeile>,
    val spaeterZeilen: List<PlanZeile> = emptyList(),
    val vorschlaege: List<Vorschlag> = emptyList(),
    val gesamtMinutenOffen: Int,
    val allesErledigt: Boolean,
    val smartRunden: List<PlanIntelligenz.SmartRunde> = emptyList(),
    val ueberfaelligAnzahl: Int = 0,
    val kannEntzerren: Boolean = false,
    val raumFrische: List<PlanPrognose.RaumFrische> = emptyList(),
    val wochenPrognose: List<PlanPrognose.TagesBelastung> = emptyList()
)

sealed class UndoSnapshot {
    abstract val meldung: String

    data class TaskAktualisiert(
        val vorherTask: Task,
        val hinzugefuegteHistoryIds: List<Long>,
        override val meldung: String
    ) : UndoSnapshot()

    data class TaskGeloescht(
        val geloeschterTask: Task,
        val geloeschteHistory: List<HistoryEntry>,
        override val meldung: String
    ) : UndoSnapshot()

    data class AufgabenVerschoben(
        val vorherTasks: List<Task>,
        override val meldung: String
    ) : UndoSnapshot()
}

class Repository(
    private val dao: PutzplanDao,
    private val db: PutzplanDatabase? = null
) {

    val tasks: Flow<List<Task>> = dao.alleTasks()

    val raeume: Flow<List<String>> = dao.distinkteRaeume()

    val history: Flow<List<HistoryEntry>> = dao.history()

    private suspend fun <T> inTransaction(block: suspend () -> T): T =
        if (db != null) db.withTransaction { block() } else block()

    fun bauePlan(tasks: List<Task>, raumFilter: String): Plan {
        val gefiltert = if (raumFilter == "alle" || raumFilter.isEmpty())
            tasks
        else
            tasks.filter { it.raum == raumFilter }

        val jetzt = System.currentTimeMillis()
        val zeilen = gefiltert.map { t ->
            val faellig = if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm
            val ueberfaellig = faellig <= jetzt
            val tageBis = (faellig - jetzt) / 86400000L + if (faellig > jetzt) 1 else 0
            PlanZeile(t, ueberfaellig, tageBis, PlanIntelligenz.prioritaet(t, jetzt))
        }.sortedByDescending { it.prioritaet }

        val faelligZeilen = zeilen.filter { it.ueberfaellig || it.tageBis <= 1 }
        val spaeterZeilen = zeilen.filter { !it.ueberfaellig && it.tageBis > 1 }
            .sortedBy { it.tageBis }
        val minuten = faelligZeilen.sumOf { it.task.dauerMin }
        val ueberfaelligAnzahl = faelligZeilen.count { it.ueberfaellig }

        val vorschlaege = gefiltert
            .filter { !it.intervallVorschlag.isNullOrBlank() && it.intervallVorschlag != it.intervall }
            .map { t ->
                Vorschlag(
                    taskId = t.id,
                    titel = t.titel,
                    raum = t.raum,
                    intervallAktuell = t.intervall,
                    intervallVorschlag = t.intervallVorschlag!!,
                    begruendung = t.vorschlagBegruendung ?: "",
                    erledigtZaehler = t.erledigt
                )
            }

        val smartRunden = PlanIntelligenz.smartRunden(
            zeilen = faelligZeilen,
            idOf = { it.task.id },
            raumOf = { it.task.raum },
            dauerOf = { it.task.dauerMin },
            hilfsmittelOf = { z -> z.task.hilfsmittel.split(',').filter { it.isNotBlank() } },
            prioritaetOf = { it.prioritaet },
            spaeterZeilen = spaeterZeilen,
            tageBisOf = { it.tageBis },
            maxRunden = 3
        )

        return Plan(
            zeilen = faelligZeilen,
            spaeterZeilen = spaeterZeilen,
            vorschlaege = vorschlaege,
            gesamtMinutenOffen = minuten,
            allesErledigt = gefiltert.isNotEmpty() && faelligZeilen.isEmpty(),
            smartRunden = smartRunden,
            ueberfaelligAnzahl = ueberfaelligAnzahl,
            kannEntzerren = ueberfaelligAnzahl >= 4,
            raumFrische = PlanPrognose.raumFrische(tasks, jetzt),
            wochenPrognose = PlanPrognose.wochenPrognose(gefiltert, jetzt = jetzt)
        )
    }

    suspend fun erledigt(
        taskId: String,
        dauerMin: Int?,
        abgelehnteIntervalle: Set<String> = emptySet(),
        abgelehntBeiErledigt: Int? = null
    ): UndoSnapshot? = withContext(Dispatchers.IO) {
        inTransaction {
            val t = dao.taskById(taskId) ?: return@inTransaction null
            val jetzt = System.currentTimeMillis()
            val gelernt = PlanLogik.lerneAusAbschluss(t, dauerMin, jetzt)
            dao.updateTask(gelernt)
            val histId = dao.insertHistoryReturningId(
                HistoryEntry(
                    taskId = t.id, titel = t.titel, raum = t.raum,
                    aktion = "erledigt", dauerMin = dauerMin,
                    zeitpunkt = jetzt
                )
            )
            // 2.2 / 2.7: aus realen Abständen einen Intervall-Vorschlag lernen (mit Ablehnungs-Cooldown)
            val vorschlag = PlanIntelligenz.intervallVorschlag(
                task = gelernt,
                erledigtZeiten = dao.erledigtZeiten(taskId),
                abgelehnteIntervalle = abgelehnteIntervalle,
                abgelehntBeiErledigt = abgelehntBeiErledigt
            )
            val mitVorschlag = if (vorschlag != null)
                gelernt.copy(intervallVorschlag = vorschlag.first, vorschlagBegruendung = vorschlag.second)
            else
                gelernt.copy(intervallVorschlag = null, vorschlagBegruendung = null)
            if (mitVorschlag != gelernt) dao.updateTask(mitVorschlag)

            UndoSnapshot.TaskAktualisiert(
                vorherTask = t,
                hinzugefuegteHistoryIds = listOf(histId),
                meldung = "„${t.titel}“ erledigt"
            )
        }
    }

    suspend fun vorschlagUebernehmen(taskId: String) = withContext(Dispatchers.IO) {
        inTransaction {
            val t = dao.taskById(taskId) ?: return@inTransaction
            val key = t.intervallVorschlag ?: return@inTransaction
            val tage = Konstanten.INTERVALL_MAP[key]?.days ?: return@inTransaction
            val basis = t.letzterAbschluss ?: System.currentTimeMillis()
            val neu = t.copy(
                intervall = key,
                naechstesFaellig = basis + tage * 86400000L,
                intervallVorschlag = null,
                vorschlagBegruendung = null
            )
            dao.updateTask(neu)
            dao.insertHistory(
                HistoryEntry(
                    taskId = t.id, titel = t.titel, raum = t.raum,
                    aktion = "intervall-angepasst", dauerMin = null,
                    zeitpunkt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun vorschlagAblehnen(taskId: String) = withContext(Dispatchers.IO) {
        val t = dao.taskById(taskId) ?: return@withContext
        if (t.intervallVorschlag != null || t.vorschlagBegruendung != null) {
            dao.updateTask(t.copy(intervallVorschlag = null, vorschlagBegruendung = null))
        }
    }

    /**
     * 2.2 / 2.7 — Selektive Foto→Plan-Kopplung:
     * Nutzt den real erkannten (und auf Nutzerräume gemappten) Zielraum und matcht
     * erkannte Foto-Aufgaben gezielt per Fuzzy-Matching auf konkrete Raum-Aufgaben,
     * statt pauschal alle Aufgaben des Raums blind zu verschieben.
     */
    suspend fun fotoAufPlanAnwenden(
        raum: String,
        analyse: FotoAnalyse,
        vorhandeneRaeume: List<String> = emptyList()
    ): String? = withContext(Dispatchers.IO) {
        val zielRaum = FotoPrompt.loeseZielRaum(analyse.raum, raum, vorhandeneRaeume)
        val schmutzScore = (analyse.aufgaben.maxOfOrNull { it.prioritaet } ?: 0.0).coerceIn(0.0, 1.0)
        val dringend = schmutzScore >= 0.6 || analyse.beobachtungen.size >= 3
        val sauber = analyse.beobachtungen.isEmpty() || schmutzScore <= 0.2
        if (!dringend && !sauber) return@withContext null

        val raumTasks = dao.tasksInRaum(zielRaum)
        if (raumTasks.isEmpty()) return@withContext null

        val jetzt = System.currentTimeMillis()
        val dringendeFotoAufgaben = analyse.aufgaben.filter { it.prioritaet >= 0.5 }
        val gematchteIds = mutableSetOf<String>()
        for (a in dringendeFotoAufgaben) {
            DuplikatErkennung.findePassendeTasks(a.titel, a.bereich, raumTasks)
                .forEach { gematchteIds += it.id }
        }

        val zuAktualisieren = mutableListOf<Task>()
        if (dringend) {
            val kandidaten = when {
                gematchteIds.isNotEmpty() -> raumTasks.filter { it.id in gematchteIds }
                schmutzScore >= 0.75 || analyse.beobachtungen.size >= 4 ->
                    raumTasks.sortedByDescending { PlanIntelligenz.prioritaet(it, jetzt) }.take(3)
                else -> emptyList()
            }
            for (t in kandidaten) {
                val faellig = if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm
                if (faellig > jetzt) {
                    zuAktualisieren += t.copy(naechstesFaellig = jetzt)
                }
            }
        } else if (sauber) {
            for (t in raumTasks) {
                if (t.id in gematchteIds) continue
                val faellig = if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm
                if (faellig <= jetzt) {
                    val tage = (Konstanten.INTERVALL_MAP[t.intervall]?.days ?: 7).toLong()
                    zuAktualisieren += t.copy(
                        naechstesFaellig = jetzt + (tage / 2).coerceAtLeast(1) * 86400000L
                    )
                }
            }
        }

        if (zuAktualisieren.isEmpty()) return@withContext null

        inTransaction {
            zuAktualisieren.forEach { dao.updateTask(it) }
            dao.insertHistory(
                HistoryEntry(
                    taskId = "foto", titel = "Foto-Analyse: $zielRaum",
                    raum = zielRaum, aktion = "foto",
                    dauerMin = null, zeitpunkt = jetzt
                )
            )
        }

        val geaendert = zuAktualisieren.size
        if (dringend) "Plan aktualisiert: $geaendert Aufgabe(n) in $zielRaum vorgezogen"
        else "Plan aktualisiert: $geaendert Aufgabe(n) in $zielRaum nach hinten geschoben"
    }

    suspend fun ueberspringen(taskId: String): UndoSnapshot? = withContext(Dispatchers.IO) {
        inTransaction {
            val t = dao.taskById(taskId) ?: return@inTransaction null
            val jetzt = System.currentTimeMillis()
            val erg = PlanLogik.ueberspringenMitInfo(t, jetzt)
            dao.updateTask(erg.task)
            val histIds = mutableListOf(
                dao.insertHistoryReturningId(
                    HistoryEntry(
                        taskId = t.id, titel = t.titel, raum = t.raum,
                        aktion = "uebersprungen", dauerMin = null,
                        zeitpunkt = jetzt
                    )
                )
            )
            if (erg.intervallAngepasst) {
                histIds += dao.insertHistoryReturningId(
                    HistoryEntry(
                        taskId = t.id, titel = t.titel, raum = t.raum,
                        aktion = "intervall-angepasst", dauerMin = null,
                        zeitpunkt = jetzt + 1L
                    )
                )
            }
            val meldung = if (erg.intervallAngepasst && erg.neuesIntervall != null) {
                "„${t.titel}“ verschoben (Intervall → ${Konstanten.intervallLabel(erg.neuesIntervall)})"
            } else {
                "„${t.titel}“ auf später verschoben"
            }
            UndoSnapshot.TaskAktualisiert(
                vorherTask = t,
                hinzugefuegteHistoryIds = histIds,
                meldung = meldung
            )
        }
    }

    suspend fun loeschen(taskId: String): UndoSnapshot? = withContext(Dispatchers.IO) {
        inTransaction {
            val t = dao.taskById(taskId) ?: return@inTransaction null
            val bisherigeHistory = dao.historyForTask(taskId)
            dao.deleteTask(taskId)
            dao.deleteHistoryForTask(taskId)
            UndoSnapshot.TaskGeloescht(
                geloeschterTask = t,
                geloeschteHistory = bisherigeHistory,
                meldung = "„${t.titel}“ gelöscht"
            )
        }
    }

    /** 2.7 — Urlaubs- & Pausen-Modus: schiebt alle Fälligkeiten atomar um [tage] nach hinten. */
    suspend fun pausierePlan(tage: Int): UndoSnapshot? = withContext(Dispatchers.IO) {
        if (tage <= 0) return@withContext null
        inTransaction {
            val alle = dao.tasksSnapshot()
            if (alle.isEmpty()) return@inTransaction null
            val pausiert = PlanLogik.pausierePlan(alle, tage)
            pausiert.forEach { dao.updateTask(it) }
            UndoSnapshot.AufgabenVerschoben(
                vorherTasks = alle,
                meldung = "Plan um $tage ${if (tage == 1) "Tag" else "Tage"} pausiert"
            )
        }
    }

    /** 2.7 — Avalanche-Breaker: verteilt überfällige Aufgaben atomar auf die nächsten Tage. */
    suspend fun entzerreUeberfaellige(bevorzugterTag: DayOfWeek? = null): UndoSnapshot? =
        withContext(Dispatchers.IO) {
            inTransaction {
                val alle = dao.tasksSnapshot()
                val verschoben = PlanLogik.entzerreUeberfaellige(
                    tasks = alle,
                    bevorzugterTag = bevorzugterTag
                )
                if (verschoben.isEmpty()) return@inTransaction null
                val vorherMap = alle.associateBy { it.id }
                val vorher = verschoben.mapNotNull { vorherMap[it.id] }
                verschoben.forEach { dao.updateTask(it) }
                UndoSnapshot.AufgabenVerschoben(
                    vorherTasks = vorher,
                    meldung = "${verschoben.size} überfällige Aufgaben auf die nächsten Tage verteilt"
                )
            }
        }

    /** 2.7 — Stellt den Zustand vor der letzten unterstützten Aktion atomar wieder her. */
    suspend fun undo(snapshot: UndoSnapshot): Boolean = withContext(Dispatchers.IO) {
        inTransaction {
            when (snapshot) {
                is UndoSnapshot.TaskAktualisiert -> {
                    dao.upsertTask(snapshot.vorherTask)
                    snapshot.hinzugefuegteHistoryIds.forEach { dao.deleteHistoryById(it) }
                }
                is UndoSnapshot.TaskGeloescht -> {
                    dao.upsertTask(snapshot.geloeschterTask)
                    if (snapshot.geloeschteHistory.isNotEmpty()) {
                        dao.insertHistoryAll(snapshot.geloeschteHistory.map { it.copy(id = 0) })
                    }
                }
                is UndoSnapshot.AufgabenVerschoben -> {
                    snapshot.vorherTasks.forEach { dao.upsertTask(it) }
                }
            }
            true
        }
    }

    suspend fun historyLoeschen(historyId: Long) = withContext(Dispatchers.IO) {
        dao.deleteHistoryById(historyId)
    }

    suspend fun taskBearbeiten(
        taskId: String,
        titel: String,
        raum: String,
        intervall: String,
        dauerMin: Int,
        hilfsmittel: List<String>,
        anleitung: String
    ): Boolean = withContext(Dispatchers.IO) {
        val t = dao.taskById(taskId) ?: return@withContext false
        if (titel.isBlank() || !Konstanten.istGueltigesIntervall(intervall)) return@withContext false
        val raumFix = raum.trim().ifBlank { "Sonstiges" }
        val aktualisiert = t.copy(
            titel = titel.trim(),
            raum = raumFix,
            intervall = intervall,
            dauerMin = maxOf(1, dauerMin),
            hilfsmittel = hilfsmittel.joinToString(","),
            anleitung = anleitung.trim()
        )
        val mitFaelligkeit = if (t.intervall != intervall && t.letzterAbschluss != null) {
            PlanLogik.recomputeFaelligkeit(aktualisiert)
        } else {
            aktualisiert
        }
        dao.updateTask(mitFaelligkeit)
        true
    }

    suspend fun raumUmbenennen(alt: String, neu: String) = withContext(Dispatchers.IO) {
        val ziel = neu.trim().ifBlank { alt }
        if (ziel == alt) return@withContext
        inTransaction {
            dao.renameRaumInTasks(alt, ziel)
            dao.renameRaumInHistory(alt, ziel)
        }
    }

    suspend fun neuTask(
        titel: String, raum: String, intervall: String, dauerMin: Int,
        hilfsmittel: List<String>, anleitung: String, erstelltAus: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (titel.isBlank() || !Konstanten.istGueltigesIntervall(intervall)) return@withContext false
        val raumFix = raum.trim().ifBlank { "Sonstiges" }
        dao.insertTask(
            PlanLogik.neuerTask(titel.trim(), raumFix, intervall, dauerMin, hilfsmittel, anleitung.trim(), erstelltAus)
        )
        true
    }

    suspend fun fotoErkenntnisSpeichern(raum: String, model: String, analyseJson: String) =
        withContext(Dispatchers.IO) {
            dao.insertFotoErkenntnis(
                FotoErkenntnis(
                    raum = raum, model = model,
                    zeitpunkt = System.currentTimeMillis(), analyseJson = analyseJson
                )
            )
        }

    suspend fun letzteFotoErkenntnis(raum: String): FotoErkenntnis? = withContext(Dispatchers.IO) {
        dao.letzteFotoErkenntnis(raum)
    }

    suspend fun alleErledigtZeitpunkte(): List<Long> = withContext(Dispatchers.IO) {
        dao.alleErledigtZeitpunkte()
    }

    suspend fun stats(): Stats = withContext(Dispatchers.IO) {
        // 2.7: DST- & Sonntags-sicherer Wochenstart via java.time
        val zone = ZoneId.systemDefault()
        val jetzt = System.currentTimeMillis()
        val wochenStart = PlanIntelligenz.wochenStartMs(jetzt, zone)
        val wochenEnde = Instant.ofEpochMilli(wochenStart).atZone(zone).plusWeeks(1).toInstant().toEpochMilli()

        val zeitpunkte = dao.alleErledigtZeitpunkte()
        val gewohnheiten = PlanIntelligenz.gewohnheitsAnalyse(zeitpunkte, jetzt, zone)
        val tasksSnap = dao.tasksSnapshot()
        val historySnap = dao.historySnapshot(100)
        val zeitGenauigkeit = PlanPrognose.zeitGenauigkeitAusVerlauf(historySnap, tasksSnap)

        Stats(
            gesamtErledigt = dao.anzahlErledigt(),
            proRaum = dao.erledigtProRaum().associate { it.raum to it.anzahl },
            taskCount = dao.taskCount(),
            fotoErkenntnisse = dao.fotoErkenntnisCount(),
            erledigtDieseWoche = dao.anzahlErledigtSeit(wochenStart),
            geplantDieseWoche = dao.anzahlFaelligBis(wochenEnde).coerceAtLeast(1),
            wochenStreak = gewohnheiten.wochenStreak,
            lieblingsTag = gewohnheiten.lieblingsTag,
            lieblingsZeit = gewohnheiten.lieblingsZeit,
            gesamtMinutenErledigt = dao.gesamtMinutenErledigt() ?: 0,
            empfohlenerWochentag = gewohnheiten.empfohlenerWochentag,
            empfohleneStunde = gewohnheiten.empfohleneStunde,
            zeitGenauigkeit = zeitGenauigkeit
        )
    }

    fun planFlow(raumFilter: String): Flow<Plan> =
        dao.alleTasks().map { bauePlan(it, raumFilter) }

    /**
     * 2.4 - Report-Funktion: erzeugt einen strukturierten Markdown-Report
     * (Geräte-/App-Infos, Aufgaben, Lern-Daten, Verlauf) zur Fehleranalyse
     * und Qualitätsverbesserung. Keine persönlichen Inhalte, keine API-Keys.
     */
    suspend fun reportErstellen(
        appVersion: String,
        versionCode: String,
        androidVersion: String,
        geraet: String,
        apiKeyGesetzt: Boolean
    ): String = withContext(Dispatchers.IO) {
        val tasks = dao.tasksSnapshot()
        val history = dao.historySnapshot(25)
        val stats = stats()
        val jetzt = System.currentTimeMillis()
        val sdf = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.GERMANY)

        fun faelligText(t: Task): String {
            val faellig = if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm
            val tage = (faellig - jetzt) / 86400000L
            return if (faellig <= jetzt) "seit " + (-tage) + " T. ueberfaellig"
            else "in " + tage + " T."
        }

        buildString {
            appendLine("# Putzplan Report")
            appendLine()
            appendLine("Erstellt: " + sdf.format(java.util.Date(jetzt)))
            appendLine()
            appendLine("## Geraet & App")
            appendLine("- App: Putzplan v" + appVersion + " (" + versionCode + ")")
            appendLine("- Android: " + androidVersion)
            appendLine("- Geraet: " + geraet)
            appendLine("- Mistral API-Key: " + (if (apiKeyGesetzt) "gesetzt" else "NICHT gesetzt"))
            appendLine()
            appendLine("## Statistik")
            appendLine("- Aufgaben gesamt: " + stats.taskCount)
            appendLine("- Erledigt gesamt: " + stats.gesamtErledigt)
            appendLine("- Erledigt diese Woche: " + stats.erledigtDieseWoche + " / geplant: " + stats.geplantDieseWoche)
            appendLine("- Wochen-Streak: " + stats.wochenStreak)
            if (stats.lieblingsTag != null) {
                appendLine("- Lieblings-Putzzeit: " + stats.lieblingsTag + (stats.lieblingsZeit?.let { " ($it)" } ?: ""))
            }
            stats.zeitGenauigkeit?.let { zg ->
                appendLine("- Zeitschaetzungs-Genauigkeit: ${zg.genauigkeitProzent}% (${zg.tendenz}, ${zg.stichproben} Messungen)")
            }
            appendLine("- Gesamt geputzte Zeit: " + stats.gesamtMinutenErledigt + " Min.")
            appendLine("- Foto-Analysen: " + stats.fotoErkenntnisse)
            appendLine("- Raeume: " + (stats.proRaum.keys.sorted().joinToString(", ").ifBlank { "-" }))
            appendLine()
            appendLine("## Aufgaben (" + tasks.size + ")")
            if (tasks.isEmpty()) appendLine("_Keine Aufgaben angelegt._")
            tasks.forEach { t ->
                appendLine("- **" + t.titel + "** | " + t.raum + " | " +
                    Konstanten.intervallLabel(t.intervall) + " | " + t.dauerMin + " Min." +
                    " | " + faelligText(t) +
                    " | erledigt " + t.erledigt.toLong() + "x, uebersprungen " + t.uebersprungen + "x" +
                    " | Schnitt: " + (t.durchschnittDauerMin?.toString() ?: "-") + " Min." +
                    " | erstelltAus: " + t.erstelltAus +
                    (if (!t.intervallVorschlag.isNullOrBlank())
                        " | VORSCHLAG: " + t.intervallVorschlag else ""))
            }
            appendLine()
            appendLine("## Letzte Aktionen (neueste zuerst)")
            if (history.isEmpty()) appendLine("_Keine Verlaufs-Eintraege._")
            history.forEach { h ->
                appendLine("- " + sdf.format(java.util.Date(h.zeitpunkt)) + " | " + h.aktion + " | " +
                    h.raum + " | " + h.titel +
                    (h.dauerMin?.let { " | " + it + " Min." } ?: ""))
            }
            appendLine()
            appendLine("## Hinweise zur Interpretation")
            appendLine("- `ueberfaellig`-Werte > Intervalllaenge deuten auf zu kurze Intervalle hin")
            appendLine("- `uebersprungen` hoch + `erledigt` niedrig = Intervall eventuell zu lang")
            appendLine("- `VORSCHLAG`-Felder zeigen anstehende adaptive Intervall-Anpassungen")
        }
    }
}
