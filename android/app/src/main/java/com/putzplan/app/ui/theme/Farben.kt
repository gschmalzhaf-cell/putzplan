package com.putzplan.app.ui.theme

import androidx.compose.ui.graphics.Color

/** Helle Pastellfarben für Räume im Light Mode (Kontrast ≥ 8.2:1 mit [AufPastell]). */
val PastellPalette = listOf(
    Color(0xFFB8E6C9), // Mint
    Color(0xFFFFE29A), // Sonnengelb
    Color(0xFFAED9FF), // Himmelblau
    Color(0xFFFFC4D6), // Rosa
    Color(0xFFD9CCFF), // Lavendel
    Color(0xFFFFC9A3), // Aprikose
    Color(0xFFB5E8E0), // Aqua
    Color(0xFFFFB3B3)  // Koralle hell
)

/**
 * Satte, abgedunkelte Raumfarben für den Dark Mode.
 * Alle 8 Töne erreichen WCAG-AA (≥ 5.3:1 Kontrast mit weißer Schrift [AufDunkel]).
 */
val PastellDunkelPalette = listOf(
    Color(0xFF2E7351), // Mint dunkel (5.70:1)
    Color(0xFF8A6412), // Sonnengelb dunkel (5.37:1)
    Color(0xFF2E64A8), // Himmelblau dunkel (5.99:1)
    Color(0xFFA33F6A), // Rosa dunkel (6.04:1)
    Color(0xFF6351AD), // Lavendel dunkel (6.34:1)
    Color(0xFF9E5422), // Aprikose dunkel (5.61:1)
    Color(0xFF22736B), // Aqua dunkel (5.63:1)
    Color(0xFFB04141)  // Koralle dunkel (5.71:1)
)

/** Leuchtende Akzentfarben für Balken, Punkte und Rahmen auf dunklem Midnight-Grund. */
val RaumAkzentDunkelPalette = listOf(
    Color(0xFF6CC497), // Mint Akzent
    Color(0xFFF0C665), // Sonnengelb Akzent
    Color(0xFF7CB4F0), // Himmelblau Akzent
    Color(0xFFEB90B5), // Rosa Akzent
    Color(0xFFB4A6F5), // Lavendel Akzent
    Color(0xFFEB9E6A), // Aprikose Akzent
    Color(0xFF6BD1C5), // Aqua Akzent
    Color(0xFFF28B8B)  // Koralle Akzent
)

private fun raumIndex(raum: String): Int =
    Math.floorMod(raum.trim().lowercase().hashCode(), PastellPalette.size)

fun raumFarbe(raum: String, dunkel: Boolean = false): Color {
    val idx = raumIndex(raum)
    return if (dunkel) PastellDunkelPalette[idx] else PastellPalette[idx]
}

/** Kontrastsichere Akzentfarbe für Diagrammbalken, Streifen und Indikatoren. */
fun raumAkzentFarbe(raum: String, dunkel: Boolean = false): Color {
    val idx = raumIndex(raum)
    return if (dunkel) RaumAkzentDunkelPalette[idx] else PastellDunkelPalette[idx]
}

/** Garantiert WCAG-AA-konforme Textfarbe auf [raumFarbe]. */
fun onRaumFarbe(raum: String, dunkel: Boolean = false): Color =
    if (dunkel) AufDunkel else AufPastell

val AufPastell = Color(0xFF2B2B33)
val AufDunkel = Color.White

/** Semantisches Farb-Tripel für Status-, Prioritäts- und Frische-Anzeigen. */
data class StatusFarben(
    val container: Color,
    val inhalt: Color,
    val akzent: Color
)

/** Farbcodierung für Priorität (0.0..1.0): Hoch = Koralle, Mittel = Sonnen, Niedrig = Mint. */
fun prioritaetFarben(prioritaet: Double, dunkel: Boolean): StatusFarben = when {
    prioritaet >= 0.7 -> if (dunkel) {
        StatusFarben(
            container = Color(0xFF6B2822),
            inhalt = Color(0xFFFFD8D0),
            akzent = Color(0xFFFF9E85)
        )
    } else {
        StatusFarben(
            container = KoralleHell,
            inhalt = Color(0xFF7A2424),
            akzent = Koralle
        )
    }
    prioritaet >= 0.4 -> if (dunkel) {
        StatusFarben(
            container = Color(0xFF5C4512),
            inhalt = Color(0xFFFFEAB5),
            akzent = Color(0xFFF8D58A)
        )
    } else {
        StatusFarben(
            container = SonnenHell,
            inhalt = Color(0xFF6B4E12),
            akzent = Color(0xFFC78A14)
        )
    }
    else -> if (dunkel) {
        StatusFarben(
            container = Color(0xFF1F4F3B),
            inhalt = MintHell,
            akzent = Color(0xFFA8D8C3)
        )
    } else {
        StatusFarben(
            container = MintHell,
            inhalt = Color(0xFF1E4A38),
            akzent = Mint
        )
    }
}

/** Farbcodierung für Raum-Frische-Score (0..100 %): ≥75 Mint, 40..74 Sonnen, <40 Koralle. */
fun frischeFarben(scoreProzent: Int, dunkel: Boolean): StatusFarben = when {
    scoreProzent >= 75 -> prioritaetFarben(0.1, dunkel)
    scoreProzent >= 40 -> prioritaetFarben(0.5, dunkel)
    else -> prioritaetFarben(0.9, dunkel)
}
