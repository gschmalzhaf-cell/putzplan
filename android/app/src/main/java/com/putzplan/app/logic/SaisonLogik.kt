package com.putzplan.app.logic

import com.putzplan.app.data.Task

/**
 * 2.3 / 2.7 - Saison-/Kontext-Modul: saisonale Aufgaben-Vorschläge je Jahreszeit.
 * Erweiterte Wissensbasis (4 Aufgaben pro Saison) mit Fuzzy-Duplikat-Filter und
 * Raum-Mapping auf bestehende Nutzerräume.
 */
object SaisonLogik {

    data class SaisonAufgabe(
        val titel: String,
        val raum: String,
        val intervall: String,
        val dauerMin: Int,
        val hilfsmittel: List<String>,
        val anleitung: String,
        val hinweis: String
    )

    private val fruehjahr = listOf(
        SaisonAufgabe(
            titel = "Fenster reinigen", raum = "Wohnen", intervall = "jaehrlich", dauerMin = 45,
            hilfsmittel = listOf("Glasreiniger", "Fensterabzieher", "Mikrofasertuch"),
            anleitung = "Fenster von innen und außen reinigen: erst Rahmen und Fensterbank feucht abwischen, dann Scheibe mit Glasreiniger und Abzieher in Zickzack-Bahnen trocknen.",
            hinweis = "Frühling – jetzt sind die Fenster dran."
        ),
        SaisonAufgabe(
            titel = "Balkon oder Terrasse wischen", raum = "Balkon", intervall = "quartal", dauerMin = 20,
            hilfsmittel = listOf("Besen", "Eimer", "Allzweckreiniger"),
            anleitung = "Balkon abkehren, dann Boden und Geländer feucht abwischen, Moos und Vogelkot mit Allzweckreiniger lösen.",
            hinweis = "Der Frühling beginnt auf dem Balkon."
        ),
        SaisonAufgabe(
            titel = "Vorhänge waschen", raum = "Wohnen", intervall = "halbjaehrlich", dauerMin = 25,
            hilfsmittel = listOf("Feinwaschmittel", "Waschmaschine"),
            anleitung = "Gardinen abnehmen, im Schonwaschgang bei 30 °C waschen und leicht feucht direkt wieder aufhängen.",
            hinweis = "Frühlingsputz: Frische Vorhänge bringen direkt helleres Licht."
        ),
        SaisonAufgabe(
            titel = "Winterkleidung & Flur-Garderobe wechseln", raum = "Flur", intervall = "halbjaehrlich", dauerMin = 20,
            hilfsmittel = listOf("Staubtuch", "Kleidersack"),
            anleitung = "Dicke Mäntel und Stiefel reinigen und verstauen, Schuhregal abwischen und Übergangsjacken nach vorn hängen.",
            hinweis = "Schafft im Frühling sofort Platz im Eingangsbereich."
        )
    )

    private val sommer = listOf(
        SaisonAufgabe(
            titel = "Rollläden und Jalousien abstauben", raum = "Wohnen", intervall = "halbjaehrlich", dauerMin = 15,
            hilfsmittel = listOf("Staubtuch", "Federbesen"),
            anleitung = "Rollläden ganz runterlassen, mit Federbesen oder feuchtem Tuch Lamelle für Lamelle abnehmen.",
            hinweis = "Mehr Licht im Sommer – saubere Rollläden helfen."
        ),
        SaisonAufgabe(
            titel = "Kühlschrank grundlegend reinigen", raum = "Küche", intervall = "quartal", dauerMin = 30,
            hilfsmittel = listOf("Allzweckreiniger", "Schwamm", "Kühltasche"),
            anleitung = "Kühlschrank ausräumen, abtauen lassen, innen mit warmem Wasser und Reiniger auswischen, Dichtungen nicht vergessen.",
            hinweis = "Im Sommer wird der Kühlschrank richtig gebraucht."
        ),
        SaisonAufgabe(
            titel = "Fliegengitter reinigen", raum = "Wohnen", intervall = "halbjaehrlich", dauerMin = 15,
            hilfsmittel = listOf("Weiche Bürste", "Warmes Wasser", "Spülmittel"),
            anleitung = "Fliegengitter vorsichtig abnehmen oder am Rahmen mit weicher Bürste und Seifenwasser von Pollen befreien.",
            hinweis = "Saubere Gitter lassen mehr frische Luft rein."
        ),
        SaisonAufgabe(
            titel = "Mülleimer gründlich auswaschen", raum = "Küche", intervall = "monatlich", dauerMin = 10,
            hilfsmittel = listOf("Allzweckreiniger", "Schwamm", "Müllbeutel"),
            anleitung = "Eimer und Deckel heiß auswaschen, trocknen lassen und Gerüche bei Hitze zuverlässig vermeiden.",
            hinweis = "Bei warmen Temperaturen bleiben Mülleimer so geruchsfrei."
        )
    )

    private val herbst = listOf(
        SaisonAufgabe(
            titel = "Teppiche grundlegend reinigen", raum = "Wohnen", intervall = "jaehrlich", dauerMin = 40,
            hilfsmittel = listOf("Teppichklopfer", "Staubsauger", "Teppichschaum"),
            anleitung = "Teppich draußen ausklopfen, gründlich absaugen, Flecken mit Teppichschaum behandeln und trocknen lassen.",
            hinweis = "Herbst – die Teppiche kommen bald wieder zum Einsatz."
        ),
        SaisonAufgabe(
            titel = "Heizkörper entstauben", raum = "Bad", intervall = "halbjaehrlich", dauerMin = 15,
            hilfsmittel = listOf("Heizkörperbürste", "Feuchtes Tuch"),
            anleitung = "Heizkörper ausschalten, Zwischenräume mit Heizkörperbürste auskehren, Außenflächen feucht abwischen.",
            hinweis = "Vor der Heizsaison die Heizkörper entstauben."
        ),
        SaisonAufgabe(
            titel = "Matratzen absaugen & wenden", raum = "Schlafen", intervall = "halbjaehrlich", dauerMin = 15,
            hilfsmittel = listOf("Staubsauger", "Polsterdüse"),
            anleitung = "Matratze mit Polsterdüse gründlich absaugen, gut auslüften und um 180° drehen.",
            hinweis = "Gemütlich und frisch in die kalte Jahreszeit starten."
        ),
        SaisonAufgabe(
            titel = "Dunstabzugshaube & Fettfilter reinigen", raum = "Küche", intervall = "quartal", dauerMin = 15,
            hilfsmittel = listOf("Fettlöser", "Schwamm", "Mikrofasertuch"),
            anleitung = "Metallfilter herausnehmen und spülen, Haube mit Fettlöser abwischen und trocken polieren.",
            hinweis = "Wenn im Herbst wieder mehr gekocht wird, zieht die Haube besser."
        )
    )

    private val winter = listOf(
        SaisonAufgabe(
            titel = "Vorratsschrank ausmisten", raum = "Küche", intervall = "quartal", dauerMin = 20,
            hilfsmittel = listOf("Feuchtes Tuch", "Mülleimer"),
            anleitung = "Vorräte rausnehmen, Abgelaufenes entsorgen, Regale auswischen und alles sortiert zurückstellen.",
            hinweis = "Winter-Vorrat checken und ausmisten."
        ),
        SaisonAufgabe(
            titel = "Schränke ausmisten", raum = "Schlafen", intervall = "jaehrlich", dauerMin = 30,
            hilfsmittel = listOf("Staubtuch", "Mülleimer", "Spendenbeutel"),
            anleitung = "Kleidung rausnehmen, aussortieren (spenden/entsorgen), Regale abstauben und Ordnung schaffen.",
            hinweis = "Neues Jahr, aufgeräumte Schränke."
        ),
        SaisonAufgabe(
            titel = "Gefrierfach abtauen", raum = "Küche", intervall = "halbjaehrlich", dauerMin = 35,
            hilfsmittel = listOf("Handtücher", "Schüssel", "Allzweckreiniger"),
            anleitung = "Gefriergut kühl (z. B. draußen im Winter) zwischenlagern, Gerät abtauen, auswischen und trocknen.",
            hinweis = "Im Winter lässt sich Gefriergut leicht kühl lagern – spart Strom."
        ),
        SaisonAufgabe(
            titel = "Lampen & Leuchten abstauben", raum = "Wohnen", intervall = "halbjaehrlich", dauerMin = 15,
            hilfsmittel = listOf("Staubtuch", "Mikrofasertuch"),
            anleitung = "Licht ausschalten und abkühlen lassen, Lampenschirme und Leuchtmittel sanft entstauben.",
            hinweis = "Mehr Helligkeit in der dunklen Jahreszeit."
        )
    )

    /** Saisonale Vorschläge für den aktuellen Monat (1–12). */
    fun saisonVorschlaege(monat: Int): List<SaisonAufgabe> = when (monat) {
        3, 4, 5 -> fruehjahr
        6, 7, 8 -> sommer
        9, 10, 11 -> herbst
        else -> winter
    }

    /**
     * 2.7 — Kontext-bewusste saisonale Vorschläge:
     * Filtert bereits vorhandene Aufgaben (inkl. Fuzzy-Duplikate), mappt Raumnamen
     * auf bestehende Nutzerräume und reiht Aufgaben in vorhandenen Räumen zuerst ein.
     */
    fun offeneSaisonVorschlaege(
        monat: Int,
        vorhandeneTasks: List<Task>,
        vorhandeneRaeume: List<String> = vorhandeneTasks.map { it.raum }.distinct()
    ): List<SaisonAufgabe> {
        return saisonVorschlaege(monat)
            .map { aufgabe ->
                val gemappterRaum = DuplikatErkennung.findePassendenRaum(aufgabe.raum, vorhandeneRaeume)
                if (gemappterRaum != null) aufgabe.copy(raum = gemappterRaum) to true
                else aufgabe to false
            }
            .filterNot { (aufgabe, _) ->
                DuplikatErkennung.istDuplikat(aufgabe.titel, aufgabe.raum, vorhandeneTasks)
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
