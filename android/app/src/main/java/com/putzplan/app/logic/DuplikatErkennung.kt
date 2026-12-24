package com.putzplan.app.logic

import com.putzplan.app.data.Task

/**
 * Intelligenter Fuzzy-Duplikat-Schutz für Aufgaben- und Raum-Matching.
 *
 * Erkennt neben exakten Treffern auch umformulierte oder synonyme Aufgaben
 * (z. B. „Boden staubsaugen“ vs. „Staubsaugen“, „WC putzen“ vs. „Toilette reinigen“),
 * respektiert aber unterschiedliche Räume (z. B. „Staubsaugen“ in Wohnen vs. Schlafen).
 */
object DuplikatErkennung {

    data class DuplikatTreffer(
        val taskId: String,
        val titel: String,
        val raum: String,
        val aehnlichkeit: Double,
        val exakt: Boolean
    )

    private val stoppwoerter = setOf(
        "der", "die", "das", "den", "dem", "des",
        "ein", "eine", "einen", "einem", "einer",
        "im", "in", "am", "an", "auf", "aus", "bei", "fuer", "mit", "nach", "ueber", "unter",
        "von", "vom", "zu", "zum", "zur", "und", "oder",
        "alle", "mal", "kurz", "gruendlich", "komplett", "richtig", "schnell", "bitte",
        "raum", "zimmer", "bereich"
    )

    // Generische Verben erhalten ein geringeres Gewicht, damit „WC reinigen“ und „Dusche reinigen“
    // nicht fälschlich als Duplikate gelten.
    private val generischeAktionen = setOf("reinigen")

    private val synonyme: Map<String, String> = mapOf(
        // Reinigungs-Verben (generisch)
        "putzen" to "reinigen",
        "reinigen" to "reinigen",
        "saubermachen" to "reinigen",
        "saeubern" to "reinigen",
        "abwischen" to "reinigen",
        "auswischen" to "reinigen",
        "waschen" to "reinigen",
        "abwaschen" to "reinigen",
        "polieren" to "reinigen",
        "schrubben" to "reinigen",
        // Spezifische Aktionen / Objekte
        "staubsaugen" to "saugen",
        "staubsauger" to "saugen",
        "saugen" to "saugen",
        "absaugen" to "saugen",
        "durchsaugen" to "saugen",
        "wischen" to "wischen",
        "aufwischen" to "wischen",
        "durchwischen" to "wischen",
        "feuchtwischen" to "wischen",
        "moppen" to "wischen",
        "wischmopp" to "wischen",
        "mopp" to "wischen",
        "abstauben" to "abstauben",
        "entstauben" to "abstauben",
        "staubwischen" to "abstauben",
        "staub" to "abstauben",
        "wc" to "toilette",
        "toilette" to "toilette",
        "klo" to "toilette",
        "kloschuessel" to "toilette",
        "toilettenschuessel" to "toilette",
        "dusche" to "dusche",
        "duschkabine" to "dusche",
        "duschwand" to "dusche",
        "badewanne" to "dusche",
        "wanne" to "dusche",
        "waschbecken" to "waschbecken",
        "handwaschbecken" to "waschbecken",
        "armatur" to "armatur",
        "armaturen" to "armatur",
        "wasserhahn" to "armatur",
        "spiegel" to "spiegel",
        "badezimmerspiegel" to "spiegel",
        "wandspiegel" to "spiegel",
        "fenster" to "fenster",
        "fensterscheibe" to "fenster",
        "fensterscheiben" to "fenster",
        "scheibe" to "fenster",
        "scheiben" to "fenster",
        "arbeitsflaeche" to "arbeitsflaeche",
        "arbeitsplatte" to "arbeitsflaeche",
        "kuechenplatte" to "arbeitsflaeche",
        "spuele" to "spuele",
        "spuelbecken" to "spuele",
        "herd" to "kochfeld",
        "kochfeld" to "kochfeld",
        "ceran" to "kochfeld",
        "ceranfeld" to "kochfeld",
        "induktion" to "kochfeld",
        "induktionsfeld" to "kochfeld",
        "backofen" to "backofen",
        "ofen" to "backofen",
        "kuehlschrank" to "kuehlschrank",
        "gefrierfach" to "gefrierschrank",
        "gefrierschrank" to "gefrierschrank",
        "mikrowelle" to "mikrowelle",
        "spuelmaschine" to "spuelmaschine",
        "geschirrspueler" to "spuelmaschine",
        "waschmaschine" to "waschmaschine",
        "trockner" to "trockner",
        "muell" to "muell",
        "muelleimer" to "muell",
        "abfall" to "muell",
        "restmuell" to "muell",
        "biomuell" to "muell",
        "bett" to "bettwaesche",
        "bettwaesche" to "bettwaesche",
        "bettlaken" to "bettwaesche",
        "beziehen" to "bettwaesche",
        "boden" to "boden",
        "fussboden" to "boden",
        "parkett" to "boden",
        "laminat" to "boden",
        "fliesen" to "boden",
        "teppich" to "teppich",
        "teppiche" to "teppich",
        "heizkoerper" to "heizkoerper",
        "heizung" to "heizkoerper",
        "pflanzen" to "pflanzen",
        "blumen" to "pflanzen",
        "giessen" to "pflanzen",
        "schreibtisch" to "schreibtisch",
        "arbeitstisch" to "schreibtisch",
        "rolllaeden" to "rollladen",
        "rollladen" to "rollladen",
        "jalousie" to "rollladen",
        "jalousien" to "rollladen",
        "kaffeemaschine" to "kaffeemaschine",
        "kaffeevollautomat" to "kaffeemaschine",
        "wasserkocher" to "wasserkocher",
        "entkalken" to "entkalken",
        "dunstabzug" to "dunstabzugshaube",
        "dunstabzugshaube" to "dunstabzugshaube",
        "abzugshaube" to "dunstabzugshaube",
        "sofa" to "sofa",
        "couch" to "sofa",
        "polster" to "sofa"
    )

    private val raumSynonyme: Map<String, String> = mapOf(
        "wohnzimmer" to "wohnen",
        "wohnbereich" to "wohnen",
        "wohnen" to "wohnen",
        "stube" to "wohnen",
        "schlafzimmer" to "schlafen",
        "schlafen" to "schlafen",
        "badezimmer" to "bad",
        "bad" to "bad",
        "gaestewc" to "gaestewc",
        "gaestebad" to "gaestewc",
        "kueche" to "kueche",
        "kochnische" to "kueche",
        "flur" to "flur",
        "eingang" to "flur",
        "eingangsbereich" to "flur",
        "diele" to "flur",
        "korridor" to "flur",
        "arbeitszimmer" to "arbeitszimmer",
        "buero" to "arbeitszimmer",
        "homeoffice" to "arbeitszimmer",
        "balkon" to "balkon",
        "terrasse" to "balkon",
        "loggia" to "balkon",
        "keller" to "keller",
        "abstellraum" to "abstellraum",
        "hauswirtschaftsraum" to "hauswirtschaftsraum",
        "hwr" to "hauswirtschaftsraum",
        "esszimmer" to "esszimmer",
        "kinderzimmer" to "kinderzimmer"
    )

    private val kompositumKerne: List<String> = listOf(
        "dunstabzugshaube", "kaffeemaschine", "geschirrspueler", "spuelmaschine",
        "waschmaschine", "arbeitsflaeche", "arbeitsplatte", "kuehlschrank",
        "gefrierschrank", "waschbecken", "wasserkocher", "heizkoerper",
        "schreibtisch", "staubsaugen", "bettwaesche", "duschkabine",
        "badewanne", "mikrowelle", "rolllaeden", "rollladen", "jalousien",
        "backofen", "kochfeld", "toilette", "armatur", "spiegel", "fenster",
        "teppich", "pflanzen", "dusche", "spuele", "boden", "muell", "saugen", "wischen"
    )

    /** Normiert deutschen Text (Kleinschreibung, Umlaute aufgelöst, Satzzeichen entfernt). */
    fun normalisiereText(text: String): String = text
        .trim()
        .lowercase()
        .replace("ä", "ae")
        .replace("ö", "oe")
        .replace("ü", "ue")
        .replace("ß", "ss")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

    /** Normiert einen Raumnamen auf seine kanonische Form (z. B. „Wohnzimmer“ -> „wohnen“). */
    fun normalisiereRaum(raum: String): String {
        val norm = normalisiereText(raum).replace(" ", "")
        if (norm.isEmpty()) return ""
        return raumSynonyme[norm] ?: norm
    }

    /**
     * Sucht in einer Liste bestehender Nutzerräume nach einem semantisch passenden Raum
     * (z. B. Vorschlag „Wohnen“ -> Nutzerraum „Wohnzimmer“).
     */
    fun findePassendenRaum(kandidat: String, vorhandeneRaeume: List<String>): String? {
        if (kandidat.isBlank() || vorhandeneRaeume.isEmpty()) return null
        val ziel = normalisiereRaum(kandidat)
        if (ziel.isEmpty()) return null
        // 1. Exakter Case-Insensitive-Treffer
        vorhandeneRaeume.firstOrNull { it.trim().equals(kandidat.trim(), ignoreCase = true) }
            ?.let { return it }
        // 2. Kanonischer Raum-Treffer
        vorhandeneRaeume.firstOrNull { normalisiereRaum(it) == ziel }
            ?.let { return it }
        // 3. Teilstring-Match bei längeren Namen (z. B. „Gäste-Bad“ vs. „Bad“)
        return vorhandeneRaeume.firstOrNull { r ->
            val rn = normalisiereRaum(r)
            rn.length >= 3 && ziel.length >= 3 && (rn.contains(ziel) || ziel.contains(rn))
        }
    }

    /** Extrahiert kanonische Schlüssel-Tokens inkl. Kompositum-Erkennung. */
    fun extrahiereTokens(text: String): Set<String> {
        val norm = normalisiereText(text)
        if (norm.isEmpty()) return emptySet()
        val ergebnis = mutableSetOf<String>()
        for (roh in norm.split(' ')) {
            if (roh.length < 2 || roh in stoppwoerter) continue
            val direkt = synonyme[roh]
            if (direkt != null) {
                ergebnis += direkt
                continue
            }
            var zerlegt = false
            if (roh.length >= 7) {
                for (kern in kompositumKerne) {
                    if (roh.contains(kern)) {
                        ergebnis += synonyme[kern] ?: kern
                        zerlegt = true
                    }
                }
            }
            if (!zerlegt) {
                val stamm = leichterStamm(roh)
                ergebnis += synonyme[stamm] ?: stamm
            }
        }
        return ergebnis
    }

    private fun leichterStamm(wort: String): String = when {
        wort.length > 6 && wort.endsWith("en") -> wort.dropLast(2)
        wort.length > 6 && wort.endsWith("er") -> wort.dropLast(2)
        wort.length > 5 && wort.endsWith("e") -> wort.dropLast(1)
        wort.length > 5 && wort.endsWith("s") -> wort.dropLast(1)
        else -> wort
    }

    private fun tokenGewicht(token: String): Double =
        if (token in generischeAktionen) 0.25 else 1.0

    /**
     * Berechnet eine Ähnlichkeit zwischen 0.0 und 1.0 zwischen zwei Aufgaben.
     * Unterschiedliche explizite Räume senken die Ähnlichkeit, damit gleiche Aufgaben
     * in verschiedenen Räumen (z. B. „Staubsaugen“ in Wohnen und Schlafen) zulässig bleiben.
     */
    fun aehnlichkeit(
        titelA: String,
        raumA: String?,
        titelB: String,
        raumB: String?
    ): Double {
        val normA = normalisiereText(titelA)
        val normB = normalisiereText(titelB)
        if (normA.isEmpty() || normB.isEmpty()) return 0.0

        val raumNormA = raumA?.let(::normalisiereRaum).orEmpty()
        val raumNormB = raumB?.let(::normalisiereRaum).orEmpty()
        val verschiedeneRaeume = raumNormA.isNotEmpty() && raumNormB.isNotEmpty() && raumNormA != raumNormB

        if (normA == normB) {
            return if (verschiedeneRaeume) 0.55 else 1.0
        }

        // Raum-Tokens aus dem Titel ausblenden, falls sie identisch zum eigenen Raum sind
        val tokensA = extrahiereTokens(titelA).filterNot { it == raumNormA }.toSet()
            .ifEmpty { extrahiereTokens(titelA) }
        val tokensB = extrahiereTokens(titelB).filterNot { it == raumNormB }.toSet()
            .ifEmpty { extrahiereTokens(titelB) }
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0

        val schnitt = tokensA.intersect(tokensB)
        if (schnitt.isEmpty()) return 0.0

        // Reiner Match nur über generisches Verb („reinigen“) ohne gemeinsames Objekt ist kein Duplikat
        if (schnitt.all { it in generischeAktionen } &&
            tokensA.any { it !in generischeAktionen } &&
            tokensB.any { it !in generischeAktionen }
        ) {
            return 0.12
        }

        val gewSchnitt = schnitt.sumOf(::tokenGewicht)
        val gewA = tokensA.sumOf(::tokenGewicht)
        val gewB = tokensB.sumOf(::tokenGewicht)
        val gewVereinigung = gewA + gewB - gewSchnitt
        val jaccard = if (gewVereinigung > 0.0) gewSchnitt / gewVereinigung else 0.0
        val overlap = if (minOf(gewA, gewB) > 0.0) gewSchnitt / minOf(gewA, gewB) else 0.0

        var score = 0.55 * jaccard + 0.45 * overlap
        if (verschiedeneRaeume) {
            score *= 0.55
        }
        return score.coerceIn(0.0, 1.0)
    }

    /** Findet den stärksten Duplikat-Treffer oberhalb von [schwelle] oder null. */
    fun findeDuplikat(
        titel: String,
        raum: String?,
        vorhandene: List<Task>,
        schwelle: Double = 0.65
    ): DuplikatTreffer? {
        if (titel.isBlank() || vorhandene.isEmpty()) return null
        val normTitel = normalisiereText(titel)
        val normRaum = raum?.let(::normalisiereRaum).orEmpty()
        var bester: DuplikatTreffer? = null

        for (t in vorhandene) {
            val score = aehnlichkeit(titel, raum, t.titel, t.raum)
            val exakt = normalisiereText(t.titel) == normTitel &&
                (normRaum.isEmpty() || normalisiereRaum(t.raum) == normRaum)
            if (score >= schwelle && (bester == null || score > bester.aehnlichkeit)) {
                bester = DuplikatTreffer(
                    taskId = t.id,
                    titel = t.titel,
                    raum = t.raum,
                    aehnlichkeit = score,
                    exakt = exakt
                )
            }
        }
        return bester
    }

    /** Kurzprüfung, ob eine Aufgabe bereits (auch leicht umformuliert) existiert. */
    fun istDuplikat(
        titel: String,
        raum: String?,
        vorhandene: List<Task>,
        schwelle: Double = 0.65
    ): Boolean = findeDuplikat(titel, raum, vorhandene, schwelle) != null

    /**
     * Findet konkrete Aufgaben innerhalb eines Raums, die zu einer erkannten Foto-Aufgabe
     * oder einem Bereich passen (für selektive Foto→Plan-Kopplung).
     */
    fun findePassendeTasks(
        kandidatTitel: String,
        kandidatBereich: String?,
        tasksInRaum: List<Task>,
        schwelle: Double = 0.45
    ): List<Task> {
        if (tasksInRaum.isEmpty()) return emptyList()
        val kombiniert = listOfNotNull(kandidatTitel, kandidatBereich)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (kombiniert.isBlank()) return emptyList()

        return tasksInRaum
            .map { t -> t to maxOf(
                aehnlichkeit(kandidatTitel, null, t.titel, null),
                aehnlichkeit(kombiniert, null, t.titel, null)
            ) }
            .filter { it.second >= schwelle }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
