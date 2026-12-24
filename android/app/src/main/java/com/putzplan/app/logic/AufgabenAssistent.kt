package com.putzplan.app.logic

/**
 * Offline-Assistent 2.0 für das schnelle Anlegen neuer Aufgaben.
 *
 * Kombiniert eine erweiterte Wissensbasis (~40 typische Haushaltsaufgaben) mit
 * Score-basiertem Token-Matching, Freitext-Extraktion (Raum, Intervall, Dauer)
 * und automatischem Mapping auf bestehende Nutzerräume.
 */
object AufgabenAssistent {

    data class AufgabenVorlage(
        val stichwoerter: List<String>,
        val raum: String,
        val intervall: String,
        val dauerMin: Int,
        val hilfsmittel: List<String>,
        val anleitung: String
    )

    private val vorlagen = listOf(
        AufgabenVorlage(
            stichwoerter = listOf("staubsaugen", "saugen", "staubsauger"),
            raum = "Wohnen",
            intervall = "woechentlich",
            dauerMin = 20,
            hilfsmittel = listOf("Staubsauger", "Fugendüse"),
            anleitung = "Erst Ecken, Fußleisten und unter Möbeln saugen, dann die Hauptflächen in ruhigen Bahnen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("wischen", "boden", "feucht wischen", "mopp", "wischmopp"),
            raum = "Küche",
            intervall = "woechentlich",
            dauerMin = 20,
            hilfsmittel = listOf("Wischmopp", "Eimer", "Bodenreiniger"),
            anleitung = "Boden vorab saugen oder fegen, dann nebelfeucht in S-Bahnen von hinten nach vorn zur Tür wischen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("dusche", "badewanne", "duschkabine", "duschwand"),
            raum = "Bad",
            intervall = "woechentlich",
            dauerMin = 15,
            hilfsmittel = listOf("Badreiniger", "Schwamm", "Abzieher", "Mikrofasertuch"),
            anleitung = "Armaturen und Wände einsprühen, kurz einwirken lassen, mit Schwamm reinigen, klar abspülen und trocken abziehen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("duschvorhang"),
            raum = "Bad",
            intervall = "monatlich",
            dauerMin = 10,
            hilfsmittel = listOf("Waschmittel", "Waschmaschine"),
            anleitung = "Duschvorhang abnehmen, bei 30 °C im Schonwaschgang waschen und feucht zum Trocknen wieder aufhängen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("wc", "toilette", "klo", "kloschuessel"),
            raum = "Bad",
            intervall = "woechentlich",
            dauerMin = 10,
            hilfsmittel = listOf("WC-Reiniger", "Toilettenbürste", "Feuchtes Tuch"),
            anleitung = "WC-Reiniger unter den Rand geben, einwirken lassen, schrubben und danach Brille, Deckel und Spülkasten abwischen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("waschbecken", "armatur", "wasserhahn"),
            raum = "Bad",
            intervall = "woechentlich",
            dauerMin = 5,
            hilfsmittel = listOf("Badreiniger", "Mikrofasertuch"),
            anleitung = "Becken und Armatur abwischen, Kalkreste am Auslauf entfernen und trocken nachpolieren."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("abfluss", "siphon", "ausguss"),
            raum = "Bad",
            intervall = "monatlich",
            dauerMin = 10,
            hilfsmittel = listOf("Haarsieb-Bürste", "Natron", "Warmes Wasser"),
            anleitung = "Haarsieb leeren und reinigen, Abfluss mit heißem Wasser durchspülen und bei Bedarf mit Natron auffrischen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("fugen", "fliesenfugen", "silikonfugen"),
            raum = "Bad",
            intervall = "quartal",
            dauerMin = 20,
            hilfsmittel = listOf("Fugenbürste", "Badreiniger", "Mikrofasertuch"),
            anleitung = "Fugen einsprühen, kurz einwirken lassen, mit Fugenbürste gründlich schrubben und klar nachspülen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("handtuecher", "handtücher", "badetuch", "badematte"),
            raum = "Bad",
            intervall = "woechentlich",
            dauerMin = 5,
            hilfsmittel = listOf("Frische Handtücher"),
            anleitung = "Benutzte Handtücher und Badematte in die 60 °C-Wäsche geben und frische bereitlegen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("spiegel", "glas", "badezimmerspiegel"),
            raum = "Bad",
            intervall = "woechentlich",
            dauerMin = 5,
            hilfsmittel = listOf("Glasreiniger", "Mikrofasertuch"),
            anleitung = "Sparsam einsprühen und mit sauberem Mikrofasertuch streifenfrei von oben nach unten polieren."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("arbeitsfläche", "arbeitsplatte", "spüle", "spuelbecken", "arbeitsflaeche"),
            raum = "Küche",
            intervall = "taeglich",
            dauerMin = 10,
            hilfsmittel = listOf("Allzweckreiniger", "Schwamm", "Geschirrtuch"),
            anleitung = "Krümel entfernen, Arbeitsfläche und Spüle feucht abwischen und Armatur abtrocknen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("herd", "kochfeld", "ceran", "ceranfeld", "induktion"),
            raum = "Küche",
            intervall = "woechentlich",
            dauerMin = 10,
            hilfsmittel = listOf("Fettlöser", "Ceranfeldschaber", "Mikrofasertuch"),
            anleitung = "Eingebranntes vorsichtig lösen, Reiniger auftragen, feucht nachwischen und trocken polieren."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("dunstabzugshaube", "dunstabzug", "abzugshaube", "fettfilter"),
            raum = "Küche",
            intervall = "monatlich",
            dauerMin = 15,
            hilfsmittel = listOf("Fettlöser", "Schwamm", "Mikrofasertuch"),
            anleitung = "Metallfilter entnehmen und in der Spülmaschine reinigen, Gehäuse mit Fettlöser abwischen und trockenreiben."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("backofen", "ofen", "backblech"),
            raum = "Küche",
            intervall = "monatlich",
            dauerMin = 30,
            hilfsmittel = listOf("Backofenreiniger", "Schwamm", "Küchenpapier"),
            anleitung = "Bleche herausnehmen, Innenraum und Glas einsprühen, einwirken lassen und gründlich feucht auswischen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("kühlschrank", "kuehlschrank"),
            raum = "Küche",
            intervall = "monatlich",
            dauerMin = 25,
            hilfsmittel = listOf("Allzweckreiniger", "Schwamm", "Trockentuch"),
            anleitung = "Abgelaufenes aussortieren, Fächer mit warmem Wasser und etwas Reiniger auswischen, Dichtungen prüfen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("gefrierschrank", "gefrierfach", "abtauen", "eisfach"),
            raum = "Küche",
            intervall = "halbjaehrlich",
            dauerMin = 35,
            hilfsmittel = listOf("Handtücher", "Schüssel", "Allzweckreiniger"),
            anleitung = "Gerät ausschalten, Lebensmittel kühl lagern, Eis auftauen lassen, auswischen und vollständig trocknen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("mikrowelle"),
            raum = "Küche",
            intervall = "zweiwoechentlich",
            dauerMin = 10,
            hilfsmittel = listOf("Schüssel mit Wasser & Zitrone", "Mikrofasertuch"),
            anleitung = "Schüssel mit Wasser und Zitronenscheibe 3 Min. erhitzen, Dampf kurz wirken lassen und innen mühelos auswischen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("spülmaschine", "geschirrspüler", "spuelmaschine", "geschirrspueler"),
            raum = "Küche",
            intervall = "monatlich",
            dauerMin = 10,
            hilfsmittel = listOf("Maschinenreiniger", "Schwamm"),
            anleitung = "Sieb herausnehmen und ausspülen, Türdichtungen abwischen und ggf. heißes Reinigungsprogramm starten."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("kaffeemaschine", "kaffeevollautomat", "siebtraeger", "espresso"),
            raum = "Küche",
            intervall = "zweiwoechentlich",
            dauerMin = 15,
            hilfsmittel = listOf("Entkalker", "Mikrofasertuch"),
            anleitung = "Brühgruppe/Kanne spülen, Entkalkungsprogramm durchlaufen lassen und anschließend zweimal mit klarem Wasser spülen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("wasserkocher", "entkalken"),
            raum = "Küche",
            intervall = "monatlich",
            dauerMin = 10,
            hilfsmittel = listOf("Entkalker", "Wasser"),
            anleitung = "Wasser mit Entkalker oder Zitronensäure aufkochen, 15 Min. stehen lassen, ausgießen und zweimal klar ausspülen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("küchenfronten", "kuechenfronten", "küchenschränke", "kuechenschraenke", "schrankfront"),
            raum = "Küche",
            intervall = "monatlich",
            dauerMin = 20,
            hilfsmittel = listOf("Allzweckreiniger", "Mikrofasertuch"),
            anleitung = "Schrankfronten, Griffe und Kanten von oben nach unten feucht abwischen und streifenfrei trocknen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("mülleimer", "muelleimer", "abfallbehälter"),
            raum = "Küche",
            intervall = "zweiwoechentlich",
            dauerMin = 10,
            hilfsmittel = listOf("Allzweckreiniger", "Schwamm", "Müllbeutel"),
            anleitung = "Eimer und Deckel mit heißem Wasser und Reiniger auswaschen, gut trocknen lassen und frischen Beutel einsetzen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("müll", "muell", "altpapier", "pfand", "gelber sack", "biomüll"),
            raum = "Küche",
            intervall = "woechentlich",
            dauerMin = 5,
            hilfsmittel = listOf("Müllbeutel"),
            anleitung = "Beutel zubinden, rausbringen, Eimer bei Bedarf kurz auswischen und neuen Beutel einsetzen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("bett", "bettwäsche", "bettwaesche", "beziehen", "laken"),
            raum = "Schlafen",
            intervall = "zweiwoechentlich",
            dauerMin = 15,
            hilfsmittel = listOf("Frische Bettwäsche"),
            anleitung = "Alte Bezüge abziehen, Matratze kurz lüften und frisches Laken sowie Kissen- und Deckenbezüge aufziehen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("matratze", "matratzen"),
            raum = "Schlafen",
            intervall = "quartal",
            dauerMin = 15,
            hilfsmittel = listOf("Staubsauger", "Polsterdüse"),
            anleitung = "Matratze gründlich mit Polsterdüse absaugen, gut durchlüften und um 180° drehen oder wenden."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("kleiderschrank", "schrank ausmisten", "garderobe"),
            raum = "Schlafen",
            intervall = "halbjaehrlich",
            dauerMin = 30,
            hilfsmittel = listOf("Staubtuch", "Spendenbeutel"),
            anleitung = "Ungetragene Kleidung aussortieren, Einlegeböden feucht auswischen und nach Saison übersichtlich einräumen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("staub", "abstauben", "entstauben", "regal", "kommode", "tv", "fernseher"),
            raum = "Wohnen",
            intervall = "woechentlich",
            dauerMin = 15,
            hilfsmittel = listOf("Staubtuch", "Mikrofasertuch"),
            anleitung = "Immer von oben nach unten abstauben (Regale, Lampen, Fensterbänke), Elektronik nur trocken abwischen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("sofa", "couch", "polster", "sessel"),
            raum = "Wohnen",
            intervall = "zweiwoechentlich",
            dauerMin = 15,
            hilfsmittel = listOf("Staubsauger", "Polsterdüse", "Fusselrolle"),
            anleitung = "Kissen abnehmen, Ritzen und Sitzflächen mit der Polsterdüse absaugen und Decken ausschütteln."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("teppich", "teppiche", "läufer"),
            raum = "Wohnen",
            intervall = "monatlich",
            dauerMin = 20,
            hilfsmittel = listOf("Staubsauger", "Teppichreiniger"),
            anleitung = "Teppich gründlich in zwei Richtungen absaugen, Flecken punktuell behandeln und bei Bedarf ausklopfen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("fenster", "fensterscheibe", "fensterscheiben"),
            raum = "Wohnen",
            intervall = "quartal",
            dauerMin = 40,
            hilfsmittel = listOf("Glasreiniger", "Fensterabzieher", "Mikrofasertuch"),
            anleitung = "Zuerst Rahmen und Fensterbank feucht abwischen, danach Scheiben reinigen und streifenfrei abziehen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("fensterbank", "fensterbänke", "fensterbaenke"),
            raum = "Wohnen",
            intervall = "zweiwoechentlich",
            dauerMin = 10,
            hilfsmittel = listOf("Allzweckreiniger", "Mikrofasertuch"),
            anleitung = "Gegenstände abräumen, Fensterbänke feucht abwischen, trocknen und alles ordentlich zurückstellen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("heizkörper", "heizkoerper", "heizung"),
            raum = "Wohnen",
            intervall = "halbjaehrlich",
            dauerMin = 15,
            hilfsmittel = listOf("Heizkörperbürste", "Staubsauger", "Feuchtes Tuch"),
            anleitung = "Heizung ausschalten, Lamellen mit Bürste und Staubsauger reinigen und Außenflächen feucht abwischen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("türen", "tueren", "lichtschalter", "türklinken", "tuerklinken", "griffe"),
            raum = "Flur",
            intervall = "monatlich",
            dauerMin = 15,
            hilfsmittel = listOf("Allzweckreiniger", "Mikrofasertuch"),
            anleitung = "Türklinken, Rahmen und Lichtschalter (trocken/nebelfeucht!) von Fingerabdrücken befreien."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("waschmaschine", "wäsche", "waesche", "trockner", "flusensieb"),
            raum = "Bad",
            intervall = "monatlich",
            dauerMin = 10,
            hilfsmittel = listOf("Feuchtes Tuch", "Waschmaschinenreiniger"),
            anleitung = "Einspülfach ausspülen, Gummidichtung auswischen, Flusensieb prüfen und Tür zum Trocknen offen lassen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("pflanzen", "gießen", "giessen", "blumen"),
            raum = "Wohnen",
            intervall = "woechentlich",
            dauerMin = 10,
            hilfsmittel = listOf("Gießkanne"),
            anleitung = "Erde mit dem Finger prüfen, bedarfsgerecht gießen und vertrocknete Blätter entfernen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("schreibtisch", "büro", "buero", "tastatur", "monitor", "bildschirm"),
            raum = "Arbeitszimmer",
            intervall = "woechentlich",
            dauerMin = 10,
            hilfsmittel = listOf("Mikrofasertuch", "Bildschirmreiniger"),
            anleitung = "Unterlagen sortieren, Tischfläche abwischen und Tastatur sowie Monitor vorsichtig entstauben."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("flur", "schuhe", "eingang", "fußmatte", "fussmatte", "schuhregal"),
            raum = "Flur",
            intervall = "woechentlich",
            dauerMin = 10,
            hilfsmittel = listOf("Staubsauger", "Feuchtes Tuch"),
            anleitung = "Schuhe ordentlich ausrichten, Fußmatte ausschütteln und Eingangsbereich saugen oder wischen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("balkon", "terrasse", "gartenmöbel", "geländer"),
            raum = "Balkon",
            intervall = "monatlich",
            dauerMin = 20,
            hilfsmittel = listOf("Besen", "Eimer", "Allzweckreiniger"),
            anleitung = "Boden gründlich fegen, Geländer und Möbel feucht abwischen und abgestorbene Blätter entfernen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("keller", "abstellraum", "vorratsraum", "vorratsschrank"),
            raum = "Keller",
            intervall = "quartal",
            dauerMin = 25,
            hilfsmittel = listOf("Besen", "Feuchtes Tuch"),
            anleitung = "Regale durchsehen, Unnötiges aussortieren, Spinnweben entfernen und Boden fegen."
        ),
        AufgabenVorlage(
            stichwoerter = listOf("katzenklo", "napf", "fressnapf", "haustier", "hundekorb"),
            raum = "Flur",
            intervall = "taeglich",
            dauerMin = 5,
            hilfsmittel = listOf("Warmes Wasser", "Spülmittel", "Küchenpapier"),
            anleitung = "Näpfe heiß ausspülen, Futterplatz abwischen und Streu/Liegeplatz hygienisch auffrischen."
        )
    )

    /**
     * Sucht anhand des eingegebenen Titels nach der bestpassenden Vorlage.
     * Nutzt Score-basiertes Token-Matching + Freitext-Parsing (Raum, Intervall, Dauer)
     * und mappt auf bestehende Nutzerräume ([vorhandeneRaeume]).
     */
    fun vorschlagFuer(
        titel: String,
        vorhandeneRaeume: List<String> = emptyList()
    ): AufgabenVorlage? = alleVorschlaegeFuer(titel, vorhandeneRaeume, limit = 1).firstOrNull()

    /**
     * Liefert bis zu [limit] gerankte Aufgaben-Vorlagen für den eingegebenen Titel.
     */
    fun alleVorschlaegeFuer(
        titel: String,
        vorhandeneRaeume: List<String> = emptyList(),
        limit: Int = 3
    ): List<AufgabenVorlage> {
        val rohNorm = titel.trim().lowercase()
        if (rohNorm.length < 3) return emptyList()

        val geparst = AufgabenParser.parse(titel, vorhandeneRaeume)
        val norm = DuplikatErkennung.normalisiereText(titel)
        val tokens = norm.split(' ').filter { it.length >= 2 }.toSet()

        val bewertet = vorlagen.mapNotNull { vorlage ->
            var besterKeywordScore = 0
            for (kw in vorlage.stichwoerter) {
                val kwNorm = DuplikatErkennung.normalisiereText(kw)
                val kwScore = when {
                    kwNorm in tokens -> 100 + kwNorm.length * 3
                    norm.contains(kwNorm) -> 70 + kwNorm.length * 3
                    rohNorm.contains(kw.lowercase()) -> 65 + kw.length * 3
                    norm.length >= 4 && kwNorm.startsWith(norm) -> 45 + norm.length
                    tokens.any { it.length >= 4 && kwNorm.startsWith(it) } -> 40 + kwNorm.length
                    else -> 0
                }
                if (kwScore > besterKeywordScore) besterKeywordScore = kwScore
            }
            if (besterKeywordScore == 0) return@mapNotNull null

            val zielRaum = geparst.erkannterRaum
                ?: DuplikatErkennung.findePassendenRaum(vorlage.raum, vorhandeneRaeume)
                ?: vorlage.raum
            val zielIntervall = geparst.erkanntesIntervall ?: vorlage.intervall
            val zielDauer = geparst.erkannteDauerMin ?: vorlage.dauerMin

            val angepasst = vorlage.copy(
                raum = zielRaum,
                intervall = zielIntervall,
                dauerMin = zielDauer
            )
            angepasst to besterKeywordScore
        }

        return bewertet
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }
}
