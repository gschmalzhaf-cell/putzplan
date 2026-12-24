package com.putzplan.app.logic

import com.putzplan.app.data.Task
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

object PlanLogik {

    data class UeberspringenErgebnis(
        val task: Task,
        val intervallAngepasst: Boolean,
        val neuesIntervall: String?
    )

    fun recomputeFaelligkeit(task: Task, base: Long = task.letzterAbschluss ?: task.erstelltAm): Task {
        val days = Konstanten.INTERVALL_MAP[task.intervall]?.days ?: 7
        return task.copy(naechstesFaellig = base + days * 86400000L)
    }

    fun normalizeIntervall(task: Task): Task {
        if (Konstanten.INTERVALL_MAP.containsKey(task.intervall)) return task
        val s = task.erledigt
        val neu = when {
            s >= 8 -> "woechentlich"
            s >= 3 -> "zweiwoechentlich"
            else -> "monatlich"
        }
        return task.copy(intervall = neu)
    }

    fun lerneAusAbschluss(
        task: Task,
        dauerMin: Int?,
        jetzt: Long = System.currentTimeMillis()
    ): Task {
        // Abschluss setzt konsekutive Überspring-Zähler zurück, damit alte Skips
        // nicht Monate später zu einer unerwarteten Intervall-Anpassung führen.
        var t = task.copy(
            erledigt = task.erledigt + 1,
            uebersprungen = 0,
            letzterAbschluss = jetzt
        )
        if (dauerMin != null && dauerMin > 0) {
            val bisher = t.durchschnittDauerMin
            // Gewichteter gleitender Durchschnitt ab dem 3. Abschluss, damit neue Messungen schneller wirken
            val neuerSchnitt: Int = when {
                bisher == null -> dauerMin
                t.erledigt <= 2 -> Math.round((bisher * (t.erledigt - 1) + dauerMin).toDouble() / t.erledigt).toInt()
                else -> (bisher * 0.65 + dauerMin * 0.35).roundToInt()
            }
            t = t.copy(
                letzteDauerMin = dauerMin,
                durchschnittDauerMin = neuerSchnitt,
                dauerMin = neuerSchnitt.coerceAtLeast(1)
            )
        }
        t = normalizeIntervall(t)
        return recomputeFaelligkeit(t, jetzt)
    }

    fun ueberspringen(task: Task, jetzt: Long = System.currentTimeMillis()): Task =
        ueberspringenMitInfo(task, jetzt).task

    fun ueberspringenMitInfo(
        task: Task,
        jetzt: Long = System.currentTimeMillis()
    ): UeberspringenErgebnis {
        var t = task.copy(uebersprungen = task.uebersprungen + 1)
        var angepasst = false
        var neuesIntervall: String? = null
        if (t.uebersprungen >= 3 && t.intervall != "jaehrlich") {
            val idx = Konstanten.INTERVALLE.indexOfFirst { it.key == t.intervall }
            if (idx in 0 until Konstanten.INTERVALLE.size - 1) {
                neuesIntervall = Konstanten.INTERVALLE[idx + 1].key
                t = t.copy(
                    intervall = neuesIntervall,
                    uebersprungen = 0,
                    intervallVorschlag = null,
                    vorschlagBegruendung = null
                )
                angepasst = true
            }
        }
        return UeberspringenErgebnis(
            task = recomputeFaelligkeit(t, jetzt),
            intervallAngepasst = angepasst,
            neuesIntervall = neuesIntervall
        )
    }

    fun neuerTask(
        titel: String, raum: String, intervall: String, dauerMin: Int,
        hilfsmittel: List<String>, anleitung: String, erstelltAus: String,
        jetzt: Long = System.currentTimeMillis()
    ): Task {
        val t = Task(
            id = "t-" + UUID.randomUUID().toString(),
            titel = titel,
            raum = raum,
            intervall = intervall,
            dauerMin = maxOf(1, dauerMin),
            hilfsmittel = hilfsmittel.joinToString(","),
            anleitung = anleitung,
            erstelltAm = jetzt,
            erstelltAus = erstelltAus,
            erledigt = 0, uebersprungen = 0,
            letzteDauerMin = null, durchschnittDauerMin = null, letzterAbschluss = null,
            naechstesFaellig = 0L
        )
        return t.copy(naechstesFaellig = t.erstelltAm)
    }

    /**
     * 2.7 — Urlaubs- & Pausen-Modus:
     * Schiebt alle Fälligkeiten sauber um [pauseTage] Tage nach hinten.
     * Bereits überfällige Aufgaben starten ab `jetzt + pauseTage`, damit nach der Rückkehr
     * keine rote Überfällig-Lawine entsteht.
     */
    fun pausierePlan(
        tasks: List<Task>,
        pauseTage: Int,
        jetzt: Long = System.currentTimeMillis()
    ): List<Task> {
        if (pauseTage <= 0 || tasks.isEmpty()) return tasks
        val shiftMs = pauseTage.toLong() * 86400000L
        return tasks.map { t ->
            val basis = maxOf(if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm, jetzt)
            t.copy(naechstesFaellig = basis + shiftMs)
        }
    }

    /**
     * 2.7 — Überfällig-Entzerrung (Avalanche-Breaker):
     * Wenn mindestens [minUeberfaellig] Aufgaben gleichzeitig überfällig sind, bleiben die
     * dringendsten Aufgaben für heute (mind. 2 Aufgaben bzw. bis [maxProTagMin] Min.),
     * und der Rest wird ausgewogen auf die nächsten [verteilTage] Tage verteilt –
     * bevorzugt mit etwas mehr Kapazität am gelernten [bevorzugterTag].
     *
     * Gibt ausschließlich die verschobenen Aufgaben zurück (leer, wenn nichts entzerrt werden muss).
     */
    fun entzerreUeberfaellige(
        tasks: List<Task>,
        minUeberfaellig: Int = 4,
        maxProTagMin: Int = 35,
        verteilTage: Int = 4,
        bevorzugterTag: DayOfWeek? = null,
        jetzt: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Task> {
        val ueberfaellig = tasks.filter { t ->
            val faellig = if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm
            faellig <= jetzt
        }.sortedByDescending { PlanIntelligenz.prioritaet(it, jetzt) }

        if (ueberfaellig.size < minUeberfaellig || verteilTage <= 0) return emptyList()

        // Heute bleiben mindestens die 2 dringendsten Aufgaben bzw. bis maxProTagMin
        var heuteMin = 0
        var heuteAnzahl = 0
        val zuVerschieben = mutableListOf<Task>()
        for (t in ueberfaellig) {
            val dauer = t.dauerMin.coerceAtLeast(1)
            if (heuteAnzahl < 2 || (heuteMin + dauer <= maxProTagMin)) {
                heuteMin += dauer
                heuteAnzahl++
            } else {
                zuVerschieben += t
            }
        }
        if (zuVerschieben.isEmpty()) return emptyList()

        val heuteDatum = Instant.ofEpochMilli(jetzt).atZone(zoneId).toLocalDate()
        val tagesLast = IntArray(verteilTage)
        val tagesKapazitaet = IntArray(verteilTage) { idx ->
            val d = heuteDatum.plusDays((idx + 1).toLong())
            val bonus = when {
                bevorzugterTag != null && d.dayOfWeek == bevorzugterTag -> 15
                d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY -> 10
                else -> 0
            }
            maxProTagMin + bonus
        }

        val geaendert = mutableListOf<Task>()
        for (t in zuVerschieben) {
            val dauer = t.dauerMin.coerceAtLeast(1)
            // Tag mit der größten freien Restkapazität (bzw. kleinsten relativen Last) wählen
            val besterIdx = (0 until verteilTage).minByOrNull { idx ->
                tagesLast[idx].toDouble() / tagesKapazitaet[idx].coerceAtLeast(1)
            } ?: 0
            tagesLast[besterIdx] += dauer
            val zielDatum = heuteDatum.plusDays((besterIdx + 1).toLong())
            val zielMs = zielDatum.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
            geaendert += t.copy(naechstesFaellig = zielMs)
        }
        return geaendert
    }
}

// ============================================================================
// 2.2 / 2.6 / 2.7 — Intelligenter & dynamischer Plan
// ============================================================================

object PlanIntelligenz {

    data class SmartRunde(
        val titel: String,
        val untertitel: String,
        val gesamtMin: Int,
        val taskIds: List<String>,
        val typ: String = "hilfsmittel",
        val ersparnisMin: Int = 0,
        val lookaheadTaskIds: List<String> = emptyList()
    )

    data class Gewohnheiten(
        val wochenStreak: Int,
        val lieblingsTag: String?,
        val lieblingsZeit: String?,
        val empfohlenerWochentag: DayOfWeek? = null,
        val empfohleneStunde: Int? = null
    )

    data class ZeitplanErgebnis<T>(
        val auswahl: List<T>,
        val gesamtMin: Int,
        val synergieHinweis: String? = null,
        val fallbackHinweis: String? = null,
        val fallbackAufgabe: T? = null
    )

    private val besuchsRaeume: Set<String> = setOf(
        "flur", "bad", "gaestewc", "wohnen", "kueche", "esszimmer"
    )

    private val ignorierteMittel: Set<String> = setOf(
        "tuch", "lappen", "wasser", "schwamm", "feuchtestuch", "mikrofasertuch", "kuechenpapier"
    )

    /** Prüft, ob ein Raum für Gäste direkt sichtbar ist (Besuchs-Modus-Priorisierung). */
    fun istBesuchsRaum(raum: String): Boolean =
        DuplikatErkennung.normalisiereRaum(raum) in besuchsRaeume

    /**
     * DST-sicherer Wochenstart (Montag 00:00 Uhr in [zoneId]) als Epoch-Millis.
     * Vermeidet den Java-Calendar-Sonntags-Bug.
     */
    fun wochenStartMs(
        jetzt: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val heute = Instant.ofEpochMilli(jetzt).atZone(zoneId).toLocalDate()
        val montag = heute.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return montag.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    /** Reale Abstände (Tage) zwischen aufeinanderfolgenden Abschlüssen einer Aufgabe. */
    fun realeAbstaendeTage(erledigtZeiten: List<Long>): List<Double> =
        erledigtZeiten.sorted().zipWithNext { a, b -> (b - a) / 86400000.0 }
            .filter { it > 0.5 }

    /**
     * Adaptive Intervalle: Aus den realen Abständen (Median) wird das passende
     * Intervall abgeleitet. Weicht es deutlich vom aktuellen ab, gibt es einen
     * Vorschlag (Key + Begründung) zurück — sonst null.
     * Lernbereit ab 3 gemessenen Abständen (= 4 Abschlüsse).
     *
     * Unterstützt optional Cooldown für bereits abgelehnte Vorschläge: Wurde genau
     * derselbe Intervall-Vorschlag bei [abgelehntBeiErledigt] abgelehnt, wird er
     * für die nächsten 3 Abschlüsse unterdrückt.
     */
    fun intervallVorschlag(
        task: Task,
        erledigtZeiten: List<Long>,
        minAbstaende: Int = 3,
        abgelehnteIntervalle: Set<String> = emptySet(),
        abgelehntBeiErledigt: Int? = null
    ): Pair<String, String>? {
        val abstaende = realeAbstaendeTage(erledigtZeiten)
        if (abstaende.size < minAbstaende) return null
        val median = median(abstaende)
        val passend = Konstanten.INTERVALLE.minByOrNull {
            abs(it.days - median)
        } ?: return null
        if (passend.key == task.intervall) return null

        if (passend.key in abgelehnteIntervalle) {
            val seitAblehnung = abgelehntBeiErledigt?.let { task.erledigt - it }
            if (seitAblehnung == null || seitAblehnung < 3) return null
        }

        val aktuellTage = Konstanten.INTERVALL_MAP[task.intervall]?.days ?: 7
        val toleranz = maxOf(2.0, passend.days * 0.35)
        if (abs(passend.days - median) > toleranz || abs(passend.days - aktuellTage) < 2) return null

        val begruendung = "Du erledigst „${task.titel}“ real im Schnitt alle " +
            "${Math.round(median)} Tage – „${passend.label}“ passt besser zu deinem Rhythmus."
        return passend.key to begruendung
    }

    /**
     * Dynamische Priorität (2.7: ungedeckelte logarithmische Dringlichkeitskurve):
     * - Überfällig: Score >= 100; bis 1× Intervall linear bis 150, danach logarithmisch
     *   weiter ansteigend, sodass 5× überfällige Aufgaben klar über 1× überfälligen stehen.
     * - Noch nicht fällig: Score < 0 (-50..0).
     */
    fun prioritaet(task: Task, jetzt: Long = System.currentTimeMillis()): Double {
        val faellig = if (task.naechstesFaellig > 0) task.naechstesFaellig else task.erstelltAm
        val ivTage = (Konstanten.INTERVALL_MAP[task.intervall]?.days ?: 7).toDouble()
        return if (faellig <= jetzt) {
            val ueberfaelligTage = (jetzt - faellig) / 86400000.0
            val ratio = (ueberfaelligTage / ivTage).coerceAtLeast(0.0)
            if (ratio <= 1.0) {
                100.0 + ratio * 50.0
            } else {
                150.0 + 25.0 * ln(1.0 + (ratio - 1.0))
            }
        } else {
            val restTage = (faellig - jetzt) / 86400000.0
            -((restTage / ivTage).coerceAtMost(1.0) * 50.0)
        }
    }

    /**
     * 2.7 — Echter Besuchs-Modus („Besuch kommt!“):
     * Zieht kommende Aufgaben aus [spaeter] (fällig in <= [maxTageVoraus] Tagen oder
     * in sichtbaren Besuchsräumen in <= [maxTageVoraus] + 2 Tagen) in die aktive Liste
     * und priorisiert sichtbare Besuchsräume (Flur, Bad, Gäste-WC, Wohnen, Küche).
     */
    fun <T> waehleBesuchsAufgaben(
        faellig: List<T>,
        spaeter: List<T>,
        tageBisOf: (T) -> Long,
        raumOf: (T) -> String,
        prioOf: (T) -> Double,
        maxTageVoraus: Long = 3L
    ): List<T> {
        val vorgezogen = spaeter.filter { item ->
            val tage = tageBisOf(item)
            tage <= maxTageVoraus || (istBesuchsRaum(raumOf(item)) && tage <= maxTageVoraus + 2L)
        }
        val kombiniert = faellig + vorgezogen
        return kombiniert.sortedByDescending { item ->
            val raumBonus = if (istBesuchsRaum(raumOf(item))) 60.0 else 0.0
            val dringlichkeitsBonus = when {
                tageBisOf(item) <= 0L -> 50.0
                tageBisOf(item) <= 2L -> 35.0
                else -> 15.0
            }
            prioOf(item) + raumBonus + dringlichkeitsBonus
        }
    }

    /**
     * Zeitbudget-Modus (0/1-Knapsack-Optimierung):
     * Wählt die optimale Kombination offener Aufgaben bis [budgetMin],
     * die den höchsten Prioritäts-Nutzen erzielt und die Zeit gut ausnutzt.
     */
    fun <T> zeitplanAuswaehlen(
        zeilen: List<T>,
        budgetMin: Int,
        prioritaet: (T) -> Double,
        dauer: (T) -> Int
    ): List<T> {
        if (budgetMin <= 0 || zeilen.isEmpty()) return emptyList()
        val kandidaten = zeilen.filter { dauer(it) in 1..budgetMin }
        if (kandidaten.isEmpty()) return emptyList()

        val minPrio = kandidaten.minOf(prioritaet)
        val gewichte = kandidaten.map { z ->
            (prioritaet(z) - minPrio + 20.0) + dauer(z) * 0.5
        }
        return knapsack(kandidaten, budgetMin, gewichte, dauer)
            .sortedByDescending(prioritaet)
    }

    /**
     * 2.7 — Synergie-bewusster Zeitbudget-Modus + Quick-Win-Fallback:
     * Prüft neben dem reinen Prioritäts-Knapsack auch Raum- und Geräte-Bündelungen
     * innerhalb von [budgetMin]. Passt keine fällige Aufgabe, schlägt er einen
     * Quick-Win aus den nächsten 2 Tagen oder die kürzeste offene Aufgabe vor.
     */
    fun <T> zeitplanMitSynergie(
        zeilen: List<T>,
        budgetMin: Int,
        prioritaet: (T) -> Double,
        dauer: (T) -> Int,
        raumOf: (T) -> String,
        hilfsmittelOf: (T) -> List<String>,
        spaeterZeilen: List<T> = emptyList(),
        tageBisOf: (T) -> Long = { 99L }
    ): ZeitplanErgebnis<T> {
        if (budgetMin <= 0) return ZeitplanErgebnis(emptyList(), 0)

        val kandidaten = zeilen.filter { dauer(it) in 1..budgetMin }
        if (kandidaten.isEmpty()) {
            // Fallback 1: Quick-Win aus den nächsten 2 Tagen
            val quickWins = spaeterZeilen
                .filter { tageBisOf(it) <= 2L && dauer(it) in 1..budgetMin }
                .sortedByDescending(prioritaet)
            if (quickWins.isNotEmpty()) {
                val auswahl = zeitplanAuswaehlen(quickWins, budgetMin, prioritaet, dauer)
                return ZeitplanErgebnis(
                    auswahl = auswahl,
                    gesamtMin = auswahl.sumOf(dauer),
                    fallbackHinweis = "Keine heute fällige Aufgabe passt in $budgetMin Min. – vorgezogener Quick-Win für morgen/übermorgen."
                )
            }
            // Fallback 2: Kürzeste offene Aufgabe anzeigen
            val kuerzeste = zeilen.minByOrNull(dauer)
            val hinweis = kuerzeste?.let {
                "Keine Aufgabe passt in $budgetMin Min. – kürzeste offene Aufgabe dauert ${dauer(it)} Min."
            } ?: "Keine offene Aufgabe für $budgetMin Min."
            return ZeitplanErgebnis(
                auswahl = emptyList(),
                gesamtMin = 0,
                fallbackHinweis = hinweis,
                fallbackAufgabe = kuerzeste
            )
        }

        val minPrio = kandidaten.minOf(prioritaet)
        fun basisGewicht(z: T): Double = (prioritaet(z) - minPrio + 20.0) + dauer(z) * 0.5

        fun bewerte(auswahl: List<T>): Double {
            if (auswahl.isEmpty()) return 0.0
            val basis = auswahl.sumOf(::basisGewicht)
            val raumBonus = auswahl.groupBy { DuplikatErkennung.normalisiereRaum(raumOf(it)) }
                .values.sumOf { (it.size - 1).coerceAtLeast(0) } * 12.0
            val mittelCounts = mutableMapOf<String, Int>()
            for (item in auswahl) {
                for (m in extrahiereRelevanteMittel(hilfsmittelOf(item))) {
                    mittelCounts[m.first] = (mittelCounts[m.first] ?: 0) + 1
                }
            }
            val mittelBonus = mittelCounts.values.sumOf { (it - 1).coerceAtLeast(0) } * 14.0
            return basis + raumBonus + mittelBonus
        }

        var beste = knapsack(kandidaten, budgetMin, kandidaten.map(::basisGewicht), dauer)
        var besterScore = bewerte(beste)

        // Kandidaten-Boosts pro Raum (mit >= 2 passenden Aufgaben)
        val haeufigeRaeume = kandidaten
            .groupBy { DuplikatErkennung.normalisiereRaum(raumOf(it)) }
            .filter { it.key.isNotEmpty() && it.value.size >= 2 }
            .keys

        for (fokusRaum in haeufigeRaeume) {
            val gewichte = kandidaten.map { z ->
                basisGewicht(z) + if (DuplikatErkennung.normalisiereRaum(raumOf(z)) == fokusRaum) 12.0 else 0.0
            }
            val vorschlag = knapsack(kandidaten, budgetMin, gewichte, dauer)
            val score = bewerte(vorschlag)
            if (score > besterScore + 0.01) {
                beste = vorschlag
                besterScore = score
            }
        }

        // Kandidaten-Boosts pro Hilfsmittel (mit >= 2 passenden Aufgaben)
        val haeufigeMittel = mutableMapOf<String, Int>()
        for (z in kandidaten) {
            for (m in extrahiereRelevanteMittel(hilfsmittelOf(z))) {
                haeufigeMittel[m.first] = (haeufigeMittel[m.first] ?: 0) + 1
            }
        }
        for ((mittelKey, anzahl) in haeufigeMittel) {
            if (anzahl < 2) continue
            val gewichte = kandidaten.map { z ->
                val hatMittel = extrahiereRelevanteMittel(hilfsmittelOf(z)).any { it.first == mittelKey }
                basisGewicht(z) + if (hatMittel) 14.0 else 0.0
            }
            val vorschlag = knapsack(kandidaten, budgetMin, gewichte, dauer)
            val score = bewerte(vorschlag)
            if (score > besterScore + 0.01) {
                beste = vorschlag
                besterScore = score
            }
        }

        val sortiert = beste.sortedByDescending(prioritaet)
        val synergieHinweis = erkenneSynergieHinweis(sortiert, raumOf, hilfsmittelOf)
        return ZeitplanErgebnis(
            auswahl = sortiert,
            gesamtMin = sortiert.sumOf(dauer),
            synergieHinweis = synergieHinweis
        )
    }

    private fun <T> erkenneSynergieHinweis(
        auswahl: List<T>,
        raumOf: (T) -> String,
        hilfsmittelOf: (T) -> List<String>
    ): String? {
        if (auswahl.size < 2) return null
        val mittelGruppen = mutableMapOf<String, Pair<String, Int>>()
        for (item in auswahl) {
            for ((key, name) in extrahiereRelevanteMittel(hilfsmittelOf(item))) {
                val cur = mittelGruppen[key]
                mittelGruppen[key] = (cur?.first ?: name) to ((cur?.second ?: 0) + 1)
            }
        }
        val topMittel = mittelGruppen.values.filter { it.second >= 2 }.maxByOrNull { it.second }
        if (topMittel != null) {
            return "Synergie: ${topMittel.second} Aufgaben nutzen ${topMittel.first}"
        }
        val topRaum = auswahl.groupBy(raumOf).entries.filter { it.value.size >= 2 }.maxByOrNull { it.value.size }
        if (topRaum != null) {
            return "Synergie: ${topRaum.value.size} Aufgaben direkt in ${topRaum.key}"
        }
        return null
    }

    private fun <T> knapsack(
        kandidaten: List<T>,
        budgetMin: Int,
        gewichte: List<Double>,
        dauer: (T) -> Int
    ): List<T> {
        val n = kandidaten.size
        val dp = Array(n + 1) { DoubleArray(budgetMin + 1) }

        for (i in 1..n) {
            val d = dauer(kandidaten[i - 1])
            val w = gewichte[i - 1]
            for (b in 0..budgetMin) {
                dp[i][b] = dp[i - 1][b]
                if (d <= b && dp[i - 1][b - d] + w > dp[i][b] + 1e-9) {
                    dp[i][b] = dp[i - 1][b - d] + w
                }
            }
        }

        val auswahl = mutableListOf<T>()
        var restBudget = budgetMin
        for (i in n downTo 1) {
            if (dp[i][restBudget] != dp[i - 1][restBudget]) {
                val item = kandidaten[i - 1]
                auswahl += item
                restBudget -= dauer(item)
            }
        }
        return auswahl
    }

    /**
     * 2.6 — Abwärtskompatibler Wrapper: liefert die beste Smart-Runde.
     */
    fun <T> smartBatchVorschlag(
        zeilen: List<T>,
        idOf: (T) -> String,
        raumOf: (T) -> String,
        dauerOf: (T) -> Int,
        hilfsmittelOf: (T) -> List<String>
    ): SmartRunde? = smartRunden(
        zeilen = zeilen,
        idOf = idOf,
        raumOf = raumOf,
        dauerOf = dauerOf,
        hilfsmittelOf = hilfsmittelOf,
        maxRunden = 1
    ).firstOrNull()

    /**
     * 2.7 — Smart-Runden 2.0:
     * - Case-insensitive Normalisierung + Hilfsmittel-Synonyme (z. B. Mopp/Wischmopp)
     * - Bis zu [maxRunden] gerankte Runden (Hilfsmittel- & Raum-Synergien)
     * - Optionaler Lookahead: zieht bis zu 1 bald fällige Aufgabe (tageBis <= 2) aus [spaeterZeilen]
     *   mit demselben Hilfsmittel hinzu („Wo das Gerät schon draußen ist …“).
     */
    fun <T> smartRunden(
        zeilen: List<T>,
        idOf: (T) -> String,
        raumOf: (T) -> String,
        dauerOf: (T) -> Int,
        hilfsmittelOf: (T) -> List<String>,
        prioritaetOf: (T) -> Double = { 100.0 },
        spaeterZeilen: List<T> = emptyList(),
        tageBisOf: (T) -> Long = { 0L },
        maxRunden: Int = 3
    ): List<SmartRunde> {
        if (zeilen.isEmpty() || maxRunden <= 0) return emptyList()

        data class Kandidat(val runde: SmartRunde, val score: Double, val idSet: Set<String>)

        val kandidaten = mutableListOf<Kandidat>()
        val spaeterKandidaten = spaeterZeilen.filter { tageBisOf(it) in 1L..2L }

        // 1. Hilfsmittel-Synergien (case-insensitive & synonym-normalisiert)
        val nachMittel = linkedMapOf<String, Pair<String, MutableList<T>>>()
        for (z in zeilen) {
            for ((key, anzeige) in extrahiereRelevanteMittel(hilfsmittelOf(z))) {
                val eintrag = nachMittel.getOrPut(key) { anzeige to mutableListOf() }
                if (eintrag.second.none { idOf(it) == idOf(z) }) {
                    eintrag.second += z
                }
            }
        }

        val spaeterNachMittel = mutableMapOf<String, MutableList<T>>()
        for (s in spaeterKandidaten) {
            for ((key, _) in extrahiereRelevanteMittel(hilfsmittelOf(s))) {
                spaeterNachMittel.getOrPut(key) { mutableListOf() }.add(s)
            }
        }

        for ((mittelKey, pair) in nachMittel) {
            val anzeigeName = pair.first
            val faellige = pair.second.sortedByDescending(prioritaetOf).take(4).toMutableList()
            val lookaheadIds = mutableListOf<String>()

            // Lookahead: 1 kommende Aufgabe mit demselben Gerät dazunehmen, wenn noch Platz (< 4)
            if (faellige.size in 1..3) {
                val bonus = spaeterNachMittel[mittelKey]
                    ?.filter { s -> faellige.none { idOf(it) == idOf(s) } }
                    ?.minByOrNull(tageBisOf)
                if (bonus != null) {
                    faellige += bonus
                    lookaheadIds += idOf(bonus)
                }
            }

            if (faellige.size < 2) continue
            val raumZahl = faellige.map { DuplikatErkennung.normalisiereRaum(raumOf(it)) }.distinct().size
            val gesamtMin = faellige.sumOf(dauerOf)
            val ersparnis = (faellige.size - 1) * 2
            val raumInfo = if (raumZahl > 1) "in $raumZahl Räumen" else "in ${raumOf(faellige.first())}"
            val lookaheadHinweis = if (lookaheadIds.isNotEmpty()) " · inkl. Vorzieh-Tipp" else ""
            val runde = SmartRunde(
                titel = "$anzeigeName-Runde",
                untertitel = "${faellige.size} Aufgaben $raumInfo · ca. $gesamtMin Min. (~$ersparnis Min. Rüstzeit gespart$lookaheadHinweis)",
                gesamtMin = gesamtMin,
                taskIds = faellige.map(idOf),
                typ = "hilfsmittel",
                ersparnisMin = ersparnis,
                lookaheadTaskIds = lookaheadIds
            )
            val score = faellige.sumOf(prioritaetOf) + faellige.size * 35.0 + ersparnis * 10.0
            kandidaten += Kandidat(runde, score, runde.taskIds.toSet())
        }

        // 2. Raum-Fokus-Runden
        val nachRaum = zeilen.groupBy { DuplikatErkennung.normalisiereRaum(raumOf(it)) }
            .filter { it.key.isNotEmpty() && it.value.size >= 2 }

        for ((_, liste) in nachRaum) {
            val gruppe = liste.sortedByDescending(prioritaetOf).take(4)
            val raumName = raumOf(gruppe.first())
            val gesamtMin = gruppe.sumOf(dauerOf)
            val ersparnis = (gruppe.size - 1)
            val runde = SmartRunde(
                titel = "$raumName in einem Rutsch",
                untertitel = "${gruppe.size} fällige Aufgaben im selben Raum · ca. $gesamtMin Min.",
                gesamtMin = gesamtMin,
                taskIds = gruppe.map(idOf),
                typ = "raum",
                ersparnisMin = ersparnis
            )
            val score = gruppe.sumOf(prioritaetOf) + gruppe.size * 28.0 + ersparnis * 8.0
            kandidaten += Kandidat(runde, score, runde.taskIds.toSet())
        }

        // Duplikate / stark überlappende Runden filtern & Top-N zurückgeben
        val ausgewaehlt = mutableListOf<SmartRunde>()
        val belegteSets = mutableListOf<Set<String>>()
        for (k in kandidaten.sortedByDescending { it.score }) {
            val starkUeberlappend = belegteSets.any { existing ->
                val schnitt = existing.intersect(k.idSet).size
                schnitt >= minOf(existing.size, k.idSet.size)
            }
            if (!starkUeberlappend) {
                ausgewaehlt += k.runde
                belegteSets += k.idSet
                if (ausgewaehlt.size >= maxRunden) break
            }
        }
        return ausgewaehlt
    }

    private fun extrahiereRelevanteMittel(hilfsmittel: List<String>): List<Pair<String, String>> =
        hilfsmittel.mapNotNull { roh ->
            val trimmed = roh.trim()
            if (trimmed.length < 4) return@mapNotNull null
            val key = VorratsLogik.normalisiereHilfsmittel(trimmed)
            if (key.length < 4 || key in ignorierteMittel) return@mapNotNull null
            key to VorratsLogik.anzeigeName(trimmed)
        }.distinctBy { it.first }

    /**
     * 2.6 / 2.7 — DST-sichere Gewohnheits-Analyse via `java.time`:
     * Ermittelt aktuelle Wochen-Streak, stärksten Putztag, bevorzugte Tageszeit
     * sowie konkrete Erinnerungs-Empfehlung (Wochentag & volle Stunde 8–21 Uhr).
     */
    fun gewohnheitsAnalyse(
        erledigtZeitpunkte: List<Long>,
        jetzt: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Gewohnheiten {
        if (erledigtZeitpunkte.isEmpty()) {
            return Gewohnheiten(wochenStreak = 0, lieblingsTag = null, lieblingsZeit = null)
        }

        val wochenReferenz = LocalDate.of(1970, 1, 5) // Montag
        fun wochenIndex(ts: Long): Long {
            val datum = Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
            val montag = datum.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return ChronoUnit.WEEKS.between(wochenReferenz, montag)
        }

        val tagCounts = mutableMapOf<DayOfWeek, Int>()
        val zeitCounts = mutableMapOf<String, Int>()
        val stundenCounts = mutableMapOf<Int, Int>()
        val aktiveWochen = mutableSetOf<Long>()

        for (ts in erledigtZeitpunkte) {
            val zdt = Instant.ofEpochMilli(ts).atZone(zoneId)
            val dow = zdt.dayOfWeek
            tagCounts[dow] = (tagCounts[dow] ?: 0) + 1

            val stunde = zdt.hour
            stundenCounts[stunde] = (stundenCounts[stunde] ?: 0) + 1
            val tageszeit = when (stunde) {
                in 5..11 -> "Vormittags"
                in 12..14 -> "Mittags"
                in 15..18 -> "Nachmittags"
                else -> "Abends"
            }
            zeitCounts[tageszeit] = (zeitCounts[tageszeit] ?: 0) + 1
            aktiveWochen += wochenIndex(ts)
        }

        val aktuelleWoche = wochenIndex(jetzt)
        var streak = 0
        var pruefWoche = if (aktuelleWoche in aktiveWochen) aktuelleWoche else aktuelleWoche - 1
        while (pruefWoche in aktiveWochen) {
            streak++
            pruefWoche--
        }

        val besterTag: DayOfWeek? = if (erledigtZeitpunkte.size >= 3) {
            tagCounts.entries
                .sortedWith(compareByDescending<Map.Entry<DayOfWeek, Int>> { it.value }.thenBy { it.key.value })
                .firstOrNull()?.key
        } else null

        val lieblingsZeit = if (erledigtZeitpunkte.size >= 3) {
            zeitCounts.maxByOrNull { it.value }?.key
        } else null

        val besteStunde = if (erledigtZeitpunkte.size >= 3) {
            stundenCounts.entries
                .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
                .firstOrNull()?.key?.coerceIn(8, 21)
        } else null

        return Gewohnheiten(
            wochenStreak = streak,
            lieblingsTag = besterTag?.let { PlanPrognose.wochentagLang(it) },
            lieblingsZeit = lieblingsZeit,
            empfohlenerWochentag = besterTag,
            empfohleneStunde = besteStunde
        )
    }

    /** Tageszeitabhängige Begrüßung für den Wochenplan-Hero. */
    fun tagesGruss(stunde: Int = LocalTime.now().hour): String = when (stunde) {
        in 5..10 -> "Guten Morgen ☀️"
        in 11..13 -> "Moin 👋"
        in 14..17 -> "Guten Nachmittag ✨"
        else -> "Guten Abend 🌙"
    }

    private fun median(werte: List<Double>): Double {
        val s = werte.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }
}
