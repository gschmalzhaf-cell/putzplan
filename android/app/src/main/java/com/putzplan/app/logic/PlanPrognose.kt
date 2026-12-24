package com.putzplan.app.logic

import com.putzplan.app.data.HistoryEntry
import com.putzplan.app.data.Task
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Prognose-, Scoring- und Empfehlungs-Engine für den Wochenplan:
 * - Raum-Frische-Score (0–100 %) je Raum
 * - 7-Tage-Belastungsprognose inkl. Überlastungs-Erkennung
 * - Zeitschätzungs-Genauigkeit aus realen Stoppuhr-/Abschlusszeiten
 * - Konkrete Erinnerungs-Empfehlung (Wochentag & Stunde) für WorkManager
 */
object PlanPrognose {

    data class RaumFrische(
        val raum: String,
        val score: Int,
        val offeneAufgaben: Int,
        val ueberfaelligeAufgaben: Int,
        val gesamtAufgaben: Int
    )

    data class TagesBelastung(
        val datum: LocalDate,
        val wochentagKurz: String,
        val istHeute: Boolean,
        val anzahlAufgaben: Int,
        val gesamtMinuten: Int,
        val ueberlastet: Boolean
    )

    data class ZeitGenauigkeit(
        val genauigkeitProzent: Int,
        val stichproben: Int,
        val tendenz: String // "genau" | "schneller" | "langsamer"
    )

    data class ErinnerungsEmpfehlung(
        val wochentag: DayOfWeek,
        val wochentagLabel: String,
        val stunde: Int,
        val begruendung: String
    )

    private fun wochentagKurz(dow: DayOfWeek): String = when (dow) {
        DayOfWeek.MONDAY -> "Mo"
        DayOfWeek.TUESDAY -> "Di"
        DayOfWeek.WEDNESDAY -> "Mi"
        DayOfWeek.THURSDAY -> "Do"
        DayOfWeek.FRIDAY -> "Fr"
        DayOfWeek.SATURDAY -> "Sa"
        DayOfWeek.SUNDAY -> "So"
    }

    fun wochentagLang(dow: DayOfWeek): String = when (dow) {
        DayOfWeek.MONDAY -> "Montag"
        DayOfWeek.TUESDAY -> "Dienstag"
        DayOfWeek.WEDNESDAY -> "Mittwoch"
        DayOfWeek.THURSDAY -> "Donnerstag"
        DayOfWeek.FRIDAY -> "Freitag"
        DayOfWeek.SATURDAY -> "Samstag"
        DayOfWeek.SUNDAY -> "Sonntag"
    }

    /**
     * Berechnet pro Raum einen Frische-Index von 0 bis 100 %.
     * 100 % = alle Aufgaben frisch erledigt; < 50 % = deutlicher Rückstand.
     * Sortiert aufsteigend nach Score (dringendster Raum zuerst).
     */
    fun raumFrische(
        tasks: List<Task>,
        jetzt: Long = System.currentTimeMillis()
    ): List<RaumFrische> {
        if (tasks.isEmpty()) return emptyList()
        return tasks
            .filter { it.raum.isNotBlank() }
            .groupBy { it.raum }
            .map { (raum, raumTasks) ->
                var summe = 0.0
                var offen = 0
                var ueberfaellig = 0
                for (t in raumTasks) {
                    val faellig = if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm
                    val ivTage = (Konstanten.INTERVALL_MAP[t.intervall]?.days ?: 7).toDouble()
                    val diffTage = (faellig - jetzt) / 86400000.0
                    if (faellig <= jetzt) {
                        ueberfaellig++
                        offen++
                        val verzugRatio = (-diffTage / ivTage).coerceAtLeast(0.0)
                        summe += 60.0 * exp(-verzugRatio)
                    } else {
                        if (diffTage <= 1.0) offen++
                        val restRatio = (diffTage / ivTage).coerceIn(0.0, 1.0)
                        summe += 60.0 + 40.0 * restRatio
                    }
                }
                RaumFrische(
                    raum = raum,
                    score = (summe / raumTasks.size).roundToInt().coerceIn(0, 100),
                    offeneAufgaben = offen,
                    ueberfaelligeAufgaben = ueberfaellig,
                    gesamtAufgaben = raumTasks.size
                )
            }
            .sortedWith(compareBy<RaumFrische> { it.score }.thenByDescending { it.ueberfaelligeAufgaben })
    }

    /**
     * Berechnet die tägliche Putzbelastung für die kommenden 7 Tage (Heute + 6 Tage).
     * Bereits überfällige Aufgaben werden dem heutigen Tag (Index 0) zugerechnet.
     */
    fun wochenPrognose(
        tasks: List<Task>,
        tagesLimitMin: Int = 45,
        jetzt: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TagesBelastung> {
        val heute = Instant.ofEpochMilli(jetzt).atZone(zoneId).toLocalDate()
        val anzahlProTag = IntArray(7)
        val minutenProTag = IntArray(7)

        for (t in tasks) {
            val faelligMs = if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm
            val faelligDatum = Instant.ofEpochMilli(faelligMs).atZone(zoneId).toLocalDate()
            val diff = ChronoUnit.DAYS.between(heute, faelligDatum).toInt()
            val tagIndex = when {
                faelligMs <= jetzt || diff <= 0 -> 0
                diff in 1..6 -> diff
                else -> -1
            }
            if (tagIndex >= 0) {
                anzahlProTag[tagIndex]++
                minutenProTag[tagIndex] += t.dauerMin.coerceAtLeast(1)
            }
        }

        return (0..6).map { offset ->
            val datum = heute.plusDays(offset.toLong())
            val min = minutenProTag[offset]
            TagesBelastung(
                datum = datum,
                wochentagKurz = wochentagKurz(datum.dayOfWeek),
                istHeute = offset == 0,
                anzahlAufgaben = anzahlProTag[offset],
                gesamtMinuten = min,
                ueberlastet = min > tagesLimitMin
            )
        }
    }

    /**
     * Vergleicht real gemessene Abschlusszeiten im Verlauf mit den aktuellen Zeitschätzungen
     * der Aufgaben. Liefert ab 3 Messwerten eine Genauigkeit (0–100 %) und Tempo-Tendenz.
     */
    fun zeitGenauigkeitAusVerlauf(
        history: List<HistoryEntry>,
        tasks: List<Task>,
        minStichproben: Int = 3
    ): ZeitGenauigkeit? {
        val taskById = tasks.associateBy { it.id }
        val messungen = history.mapNotNull { h ->
            if (h.aktion != "erledigt" || h.dauerMin == null || h.dauerMin <= 0) return@mapNotNull null
            val soll = taskById[h.taskId]?.dauerMin?.takeIf { it > 0 } ?: return@mapNotNull null
            h.dauerMin to soll
        }
        if (messungen.size < minStichproben) return null

        var genauigkeitsSumme = 0.0
        var gesamtIst = 0.0
        var gesamtSoll = 0.0
        for ((ist, soll) in messungen) {
            val relAbweichung = abs(ist - soll).toDouble() / maxOf(ist, soll).toDouble()
            genauigkeitsSumme += (1.0 - relAbweichung).coerceIn(0.0, 1.0)
            gesamtIst += ist
            gesamtSoll += soll
        }
        val genauigkeitProzent = ((genauigkeitsSumme / messungen.size) * 100.0).roundToInt().coerceIn(0, 100)
        val verhaeltnis = gesamtIst / gesamtSoll
        val tendenz = when {
            verhaeltnis < 0.88 -> "schneller"
            verhaeltnis > 1.12 -> "langsamer"
            else -> "genau"
        }
        return ZeitGenauigkeit(
            genauigkeitProzent = genauigkeitProzent,
            stichproben = messungen.size,
            tendenz = tendenz
        )
    }

    /**
     * Leitet aus den realen Abschluss-Zeitpunkten eine konkrete Erinnerungszeit
     * (Wochentag + volle Stunde 8–21 Uhr) für lokale WorkManager-Erinnerungen ab.
     */
    fun empfohleneErinnerung(
        erledigtZeitpunkte: List<Long>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ErinnerungsEmpfehlung {
        val gewohnheiten = PlanIntelligenz.gewohnheitsAnalyse(
            erledigtZeitpunkte = erledigtZeitpunkte,
            zoneId = zoneId
        )
        val tag = gewohnheiten.empfohlenerWochentag
        val stunde = gewohnheiten.empfohleneStunde
        if (tag != null && stunde != null) {
            val label = wochentagLang(tag)
            return ErinnerungsEmpfehlung(
                wochentag = tag,
                wochentagLabel = label,
                stunde = stunde,
                begruendung = "Du putzt am häufigsten am $label gegen %02d:00 Uhr.".format(stunde)
            )
        }
        return ErinnerungsEmpfehlung(
            wochentag = DayOfWeek.SATURDAY,
            wochentagLabel = "Samstag",
            stunde = 10,
            begruendung = "Standard-Empfehlung: Samstag um 10:00 Uhr – lernt automatisch aus deinem Verlauf."
        )
    }
}
