package com.putzplan.app.logic

import com.putzplan.app.net.FotoPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FotoPromptTest {

    @Test
    fun `fuerRaum interpoliert bisherigeObjekte korrekt ohne Platzhalter-Bug`() {
        val bisher = "Raum: Küche\n- Kalkflecken an der Spüle\n- Krümel auf Arbeitsfläche"
        val prompt = FotoPrompt.fuerRaum(
            raum = "Küche",
            anzahlBilder = 2,
            bisherigeObjekte = bisher,
            vorhandeneRaeume = listOf("Küche", "Wohnzimmer")
        )

        assertFalse("Bug-Regression: literal '$ bisherigeObjekte' darf nicht vorkommen", prompt.contains("\$ bisherigeObjekte"))
        assertTrue(prompt.contains("Kalkflecken an der Spüle"))
        assertTrue(prompt.contains("Bestehende Räume des Nutzers: Küche, Wohnzimmer"))
    }

    @Test
    fun `fuerErgaenzung enthaelt bestehende Nutzerräume`() {
        val prompt = FotoPrompt.fuerErgaenzung(
            titel = "Sofa absaugen",
            raum = null,
            vorhandeneRaeume = listOf("Wohnzimmer", "Bad")
        )
        assertTrue(prompt.contains("Sofa absaugen"))
        assertTrue(prompt.contains("Wohnzimmer, Bad"))
    }

    @Test
    fun `loeseZielRaum ignoriert Automatisch und mappt auf bestehende Raeume`() {
        assertEquals(
            "Wohnzimmer",
            FotoPrompt.loeseZielRaum(
                erkannt = "Wohnen",
                gewaehlt = "Automatisch",
                vorhandeneRaeume = listOf("Wohnzimmer", "Küche")
            )
        )
        assertEquals(
            "Bad",
            FotoPrompt.loeseZielRaum(
                erkannt = "Küche",
                gewaehlt = "Bad",
                vorhandeneRaeume = listOf("Bad", "Küche")
            )
        )
        assertEquals(
            "Sonstiges",
            FotoPrompt.loeseZielRaum(
                erkannt = "",
                gewaehlt = "",
                vorhandeneRaeume = emptyList()
            )
        )
    }
}
