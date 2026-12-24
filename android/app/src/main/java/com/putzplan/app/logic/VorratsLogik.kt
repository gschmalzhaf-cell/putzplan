package com.putzplan.app.logic

import com.putzplan.app.data.Task

/**
 * Putzmittel- & Vorrats-Check (offline).
 *
 * Aggregiert und normalisiert alle benötigten Hilfsmittel aus fälligen Aufgaben
 * der kommenden Tage, verwaltet „Nachkaufen“-Markierungen und erzeugt eine
 * direkt teilbare Einkaufsliste.
 */
object VorratsLogik {

    data class VorratsEintrag(
        val name: String,
        val schluessel: String,
        val anzahlAufgaben: Int,
        val aufgabenTitel: List<String>,
        val nachkaufen: Boolean = false
    )

    private val synonymeAnzeige: Map<String, Pair<String, String>> = mapOf(
        "staubsauger" to ("staubsauger" to "Staubsauger"),
        "handstaubsauger" to ("staubsauger" to "Staubsauger"),
        "wischmopp" to ("wischmopp" to "Wischmopp"),
        "mopp" to ("wischmopp" to "Wischmopp"),
        "bodenwischer" to ("wischmopp" to "Wischmopp"),
        "glasreiniger" to ("glasreiniger" to "Glasreiniger"),
        "fensterreiniger" to ("glasreiniger" to "Glasreiniger"),
        "badreiniger" to ("badreiniger" to "Badreiniger"),
        "kalkreiniger" to ("kalkreiniger" to "Kalkreiniger"),
        "entkalker" to ("kalkreiniger" to "Entkalker"),
        "wcreiniger" to ("wcreiniger" to "WC-Reiniger"),
        "toilettenreiniger" to ("wcreiniger" to "WC-Reiniger"),
        "allzweckreiniger" to ("allzweckreiniger" to "Allzweckreiniger"),
        "universalreiniger" to ("allzweckreiniger" to "Allzweckreiniger"),
        "bodenreiniger" to ("bodenreiniger" to "Bodenreiniger"),
        "fettloeser" to ("fettloeser" to "Fettlöser"),
        "backofenreiniger" to ("backofenreiniger" to "Backofenreiniger"),
        "mikrofasertuch" to ("mikrofasertuch" to "Mikrofasertuch"),
        "mikrofasertuecher" to ("mikrofasertuch" to "Mikrofasertuch"),
        "feuchtestuch" to ("feuchtestuch" to "Feuchtes Tuch"),
        "staubtuch" to ("staubtuch" to "Staubtuch"),
        "schwamm" to ("schwamm" to "Schwamm"),
        "schwaemme" to ("schwamm" to "Schwamm"),
        "muellbeutel" to ("muellbeutel" to "Müllbeutel"),
        "muellsaecke" to ("muellbeutel" to "Müllbeutel"),
        "spuelmittel" to ("spuelmittel" to "Spülmittel"),
        "maschinenreiniger" to ("maschinenreiniger" to "Maschinenreiniger"),
        "waschmaschinenreiniger" to ("waschmaschinenreiniger" to "Waschmaschinenreiniger"),
        "fensterabzieher" to ("abzieher" to "Abzieher"),
        "abzieher" to ("abzieher" to "Abzieher")
    )

    /** Normalisiert einen Hilfsmittel-Namen auf einen stabilen Schlüssel (für Persistenz & Gruppierung). */
    fun normalisiereHilfsmittel(raw: String): String {
        val kompakt = DuplikatErkennung.normalisiereText(raw).replace(" ", "")
        return synonymeAnzeige[kompakt]?.first ?: kompakt
    }

    /** Liefert einen sauberen, einheitlichen Anzeigenamen für ein Hilfsmittel. */
    fun anzeigeName(raw: String): String {
        val kompakt = DuplikatErkennung.normalisiereText(raw).replace(" ", "")
        return synonymeAnzeige[kompakt]?.second ?: raw.trim().replaceFirstChar {
            if (it.isLowerCase()) it.titlecase() else it.toString()
        }
    }

    /**
     * Ermittelt alle benötigten Hilfsmittel für Aufgaben, die bereits überfällig sind
     * oder innerhalb der nächsten [horizontTage] Tage fällig werden.
     * Bei `horizontTage <= 0` werden alle Aufgaben berücksichtigt.
     */
    fun benoetigteHilfsmittel(
        tasks: List<Task>,
        horizontTage: Int = 7,
        jetzt: Long = System.currentTimeMillis(),
        nachkaufSchluessel: Set<String> = emptySet()
    ): List<VorratsEintrag> {
        val grenze = if (horizontTage > 0) jetzt + horizontTage * 86400000L else Long.MAX_VALUE
        val relevant = tasks.filter { t ->
            val faellig = if (t.naechstesFaellig > 0) t.naechstesFaellig else t.erstelltAm
            faellig <= grenze
        }
        return aggregiere(relevant, nachkaufSchluessel)
    }

    /** Aggregiert Hilfsmittel über alle vorhandenen Aufgaben im Plan. */
    fun alleHilfsmittel(
        tasks: List<Task>,
        nachkaufSchluessel: Set<String> = emptySet()
    ): List<VorratsEintrag> = aggregiere(tasks, nachkaufSchluessel)

    private fun aggregiere(
        tasks: List<Task>,
        nachkaufSchluessel: Set<String>
    ): List<VorratsEintrag> {
        val normalisierteNachkauf = nachkaufSchluessel.map(::normalisiereHilfsmittel).toSet()
        val gruppen = linkedMapOf<String, Pair<String, MutableList<String>>>()

        for (t in tasks) {
            val mittel = t.hilfsmittel
                .split(',')
                .map { it.trim() }
                .filter { it.length >= 2 }
                .distinctBy(::normalisiereHilfsmittel)

            for (m in mittel) {
                val key = normalisiereHilfsmittel(m)
                if (key.isEmpty()) continue
                val anzeige = anzeigeName(m)
                val eintrag = gruppen.getOrPut(key) { anzeige to mutableListOf() }
                if (t.titel !in eintrag.second) {
                    eintrag.second += t.titel
                }
            }
        }

        return gruppen.entries.map { (key, pair) ->
            VorratsEintrag(
                name = pair.first,
                schluessel = key,
                anzahlAufgaben = pair.second.size,
                aufgabenTitel = pair.second.toList(),
                nachkaufen = key in normalisierteNachkauf
            )
        }.sortedWith(
            compareByDescending<VorratsEintrag> { it.nachkaufen }
                .thenByDescending { it.anzahlAufgaben }
                .thenBy { it.name.lowercase() }
        )
    }

    /**
     * Erzeugt eine kompakte, teilbare Einkaufsliste aller als „Nachkaufen“ markierten Mittel.
     * Gibt einen leeren String zurück, wenn nichts markiert ist.
     */
    fun einkaufslisteText(eintraege: List<VorratsEintrag>): String {
        val zuKaufen = eintraege.filter { it.nachkaufen }
        if (zuKaufen.isEmpty()) return ""
        return buildString {
            appendLine("Einkaufsliste Putzmittel:")
            zuKaufen.forEach { e ->
                val kontext = if (e.anzahlAufgaben == 1) "1 Aufgabe" else "${e.anzahlAufgaben} Aufgaben"
                appendLine("- [ ] ${e.name} ($kontext)")
            }
        }.trimEnd()
    }
}
