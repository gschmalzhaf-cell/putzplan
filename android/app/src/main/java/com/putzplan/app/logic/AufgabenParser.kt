package com.putzplan.app.logic

/**
 * Lokaler Freitext- und Diktier-Parser für deutsche Haushaltsaufgaben.
 *
 * Erkennt natürliche Angaben wie:
 * - „Alle 2 Wochen Bad Spiegel putzen 10 Min“
 * - „Täglich Küche Arbeitsplatte 5m“
 * - „Monatlich Fenster im Wohnzimmer 45 Minuten“
 * und extrahiert Raum, Intervall, Dauer sowie den bereinigten Aufgabentitel.
 */
object AufgabenParser {

    data class GeparsteAufgabe(
        val bereinigterTitel: String,
        val erkannterRaum: String?,
        val erkanntesIntervall: String?,
        val erkannteDauerMin: Int?,
        val hatStrukturierteTreffer: Boolean
    )

    private data class IntervallMuster(val regex: Regex, val key: String)

    // Spezifischere Muster zuerst (z. B. „alle 2 wochen“ vor „wöchentlich“).
    private val intervallMuster: List<IntervallMuster> = listOf(
        IntervallMuster(
            Regex("""\b(?:alle\s+(?:2|zwei)\s+wochen|zweiw[öo]chentlich|14[\s-]?t[äa]gig|vierzehnt[äa]gig)\b""", RegexOption.IGNORE_CASE),
            "zweiwoechentlich"
        ),
        IntervallMuster(
            Regex("""\b(?:alle\s+(?:3|drei)\s+monate|viertelj[äa]hrlich|quartalsweise|jedes\s+quartal)\b""", RegexOption.IGNORE_CASE),
            "quartal"
        ),
        IntervallMuster(
            Regex("""\b(?:alle\s+(?:6|sechs)\s+monate|halbj[äa]hrlich|2x\s+(?:im|pro)\s+jahr)\b""", RegexOption.IGNORE_CASE),
            "halbjaehrlich"
        ),
        IntervallMuster(
            Regex("""\b(?:alle\s+(?:12|zw[öo]lf)\s+monate|j[äa]hrlich|jedes\s+jahr|(?:1x|einmal)\s+(?:im|pro)\s+jahr)\b""", RegexOption.IGNORE_CASE),
            "jaehrlich"
        ),
        IntervallMuster(
            Regex("""\b(?:alle\s+(?:4|vier)\s+wochen|alle\s+30\s+tage|monatlich|jeden\s+monat|(?:1x|einmal)\s+(?:im|pro)\s+monat)\b""", RegexOption.IGNORE_CASE),
            "monatlich"
        ),
        IntervallMuster(
            Regex("""\b(?:alle\s+7\s+tage|w[öo]chentlich|jede\s+woche|(?:1x|einmal)\s+(?:die|pro|in\s+der)\s+woche|pro\s+woche)\b""", RegexOption.IGNORE_CASE),
            "woechentlich"
        ),
        IntervallMuster(
            Regex("""\b(?:t[äa]glich|jeden\s+tag|alle\s+tage|(?:1x|einmal)\s+(?:am|pro)\s+tag)\b""", RegexOption.IGNORE_CASE),
            "taeglich"
        )
    )

    private val dauerMinRegex = Regex(
        """\b(?:ca\.?\s*|etwa\s*)?(\d{1,3})\s*(?:minuten|minute|min\.?|m)(?=$|[\s,.;:!?])""",
        RegexOption.IGNORE_CASE
    )

    private val dauerStdRegex = Regex(
        """\b(?:ca\.?\s*|etwa\s*)?(\d+(?:[.,]\d)?)\s*(?:stunden|stunde|std\.?|h)(?=$|[\s,.;:!?])""",
        RegexOption.IGNORE_CASE
    )

    private val standardRaeume: List<Pair<Regex, String>> = listOf(
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(g[äa]ste[\s-]?wc|g[äa]ste[\s-]?bad)\b""", RegexOption.IGNORE_CASE) to "Gäste-WC",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(hauswirtschaftsraum|hwr)\b""", RegexOption.IGNORE_CASE) to "Hauswirtschaftsraum",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(wohnzimmer|wohnbereich|wohnen)\b""", RegexOption.IGNORE_CASE) to "Wohnen",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(schlafzimmer|schlafen)\b""", RegexOption.IGNORE_CASE) to "Schlafen",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(arbeitszimmer|b[üu]ro|homeoffice)\b""", RegexOption.IGNORE_CASE) to "Arbeitszimmer",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(kinderzimmer)\b""", RegexOption.IGNORE_CASE) to "Kinderzimmer",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(esszimmer)\b""", RegexOption.IGNORE_CASE) to "Esszimmer",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(badezimmer|bad)\b""", RegexOption.IGNORE_CASE) to "Bad",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(k[üu]che|kochnische)\b""", RegexOption.IGNORE_CASE) to "Küche",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(eingangsbereich|eingang|flur|diele)\b""", RegexOption.IGNORE_CASE) to "Flur",
        Regex("""\b(?:auf\s+dem|auf\s+der|am|im)?\s*(balkon|terrasse)\b""", RegexOption.IGNORE_CASE) to "Balkon",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(keller)\b""", RegexOption.IGNORE_CASE) to "Keller",
        Regex("""\b(?:im|in\s+der|f[üu]rs?)?\s*(abstellraum)\b""", RegexOption.IGNORE_CASE) to "Abstellraum"
    )

    /**
     * Parst eine freie deutsche Aufgabeneingabe und extrahiert Intervall, Dauer, Raum
     * sowie einen bereinigten Titel.
     */
    fun parse(eingabe: String, vorhandeneRaeume: List<String> = emptyList()): GeparsteAufgabe {
        val original = eingabe.trim()
        if (original.isEmpty()) {
            return GeparsteAufgabe("", null, null, null, false)
        }

        var rest = original
        var intervall: String? = null
        var dauerMin: Int? = null
        var raum: String? = null

        // 1. Intervall extrahieren
        for (m in intervallMuster) {
            val match = m.regex.find(rest)
            if (match != null) {
                intervall = m.key
                rest = rest.removeRange(match.range)
                break
            }
        }

        // 2. Dauer extrahieren (Minuten oder Stunden)
        val minMatch = dauerMinRegex.find(rest)
        if (minMatch != null) {
            val wert = minMatch.groupValues[1].toIntOrNull()
            if (wert != null && wert in 1..480) {
                dauerMin = wert
                rest = rest.removeRange(minMatch.range)
            }
        } else {
            val stdMatch = dauerStdRegex.find(rest)
            if (stdMatch != null) {
                val stunden = stdMatch.groupValues[1].replace(',', '.').toDoubleOrNull()
                if (stunden != null && stunden > 0.0 && stunden <= 8.0) {
                    dauerMin = (stunden * 60.0).toInt().coerceIn(1, 480)
                    rest = rest.removeRange(stdMatch.range)
                }
            }
        }

        // 3. Raum extrahieren: zuerst benutzerdefinierte bestehende Räume (längste zuerst)
        val sortierteRaeume = vorhandeneRaeume
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .sortedByDescending { it.length }

        for (r in sortierteRaeume) {
            val escaped = Regex.escape(r)
            val rx = Regex(
                """(?:^|\s)(?:(?:im|in\s+der|auf\s+dem|auf\s+der|f[üu]rs?)\s+)?$escaped(?=$|[\s,.;:!?])""",
                RegexOption.IGNORE_CASE
            )
            val match = rx.find(rest)
            if (match != null) {
                raum = r
                val kandidatRest = bereinigeRest(rest.removeRange(match.range))
                if (kandidatRest.length >= 3) {
                    rest = kandidatRest
                }
                break
            }
        }

        // 4. Fallback: Standard-Raumwörter (und Rückmapping auf vorhandene Nutzerräume)
        if (raum == null) {
            for ((rx, stdName) in standardRaeume) {
                val match = rx.find(rest)
                if (match != null) {
                    raum = DuplikatErkennung.findePassendenRaum(stdName, vorhandeneRaeume) ?: stdName
                    val kandidatRest = bereinigeRest(rest.removeRange(match.range))
                    // Raum nur aus Titel entfernen, wenn noch eine sinnvolle Aufgabe übrig bleibt
                    if (kandidatRest.length >= 3) {
                        rest = kandidatRest
                    }
                    break
                }
            }
        }

        val bereinigt = bereinigeRest(rest)
            .ifBlank { original }
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

        val hatTreffer = intervall != null || dauerMin != null || raum != null
        return GeparsteAufgabe(
            bereinigterTitel = bereinigt,
            erkannterRaum = raum,
            erkanntesIntervall = intervall,
            erkannteDauerMin = dauerMin,
            hatStrukturierteTreffer = hatTreffer
        )
    }

    private fun bereinigeRest(text: String): String = text
        .replace(Regex("""[,;:–—-]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
        .replace(Regex("""^(?:im|in\s+der|auf\s+dem|auf\s+der|f[üu]rs?|ca\.?|und)\s+""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+(?:im|in\s+der|auf\s+dem|auf\s+der|f[üu]rs?|ca\.?)$""", RegexOption.IGNORE_CASE), "")
        .trim()
}
