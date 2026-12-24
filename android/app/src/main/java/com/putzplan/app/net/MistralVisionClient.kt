package com.putzplan.app.net

import com.putzplan.app.logic.DuplikatErkennung
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class FotoAufgabe(
    val titel: String = "",
    val bereich: String = "",
    val dauerMin: Int = 15,
    val hilfsmittel: List<String> = emptyList(),
    val anleitung: String = "",
    val intervall: String = "woechentlich",
    val prioritaet: Double = 0.5
)

@Serializable
data class RaumVeraenderung(
    val typ: String = "",            // "hinzugefuegt" | "entfernt" | "veraendert"
    val objekt: String = "",
    val bemerkung: String = ""
)

@Serializable
data class FotoAnalyse(
    val raum: String = "",
    val beobachtungen: List<String> = emptyList(),
    val aufgaben: List<FotoAufgabe> = emptyList(),
    val veraenderungen: List<RaumVeraenderung> = emptyList()
)

object FotoPrompt {
    fun fuerRaum(
        raum: String,
        anzahlBilder: Int = 1,
        bisherigeObjekte: String? = null,
        vorhandeneRaeume: List<String> = emptyList()
    ): String {
        val einleitung = if (anzahlBilder > 1)
            "Analysiere die folgenden $anzahlBilder Fotos desselben Raums zusammen (verschiedene Perspektiven/Bereiche). Fasse die Beobachtungen \u00fcber alle Bilder hinweg zusammen."
        else
            "Analysiere das Foto eines Raums (Kontext: Raum \"$raum\")."

        val raumKontext = if (vorhandeneRaeume.isNotEmpty())
            "Bestehende R\u00e4ume des Nutzers: ${vorhandeneRaeume.joinToString(", ")}. Verwende f\u00fcr das Feld \"raum\" bevorzugt genau einen dieser Raumnamen, wenn der Raum passt.\n"
        else ""

        val vergleich = if (!bisherigeObjekte.isNullOrBlank())
            """Vergleich mit fr\u00fcherer Aufnahme desselben Raums. Bisher erkannte Objekte/Zust\u00e4nde:
$bisherigeObjekte
Erkenne explizit VER\u00c4NDERUNGEN und f\u00fclle das Feld "veraenderungen" mit Eintr\u00e4gen vom Typ "hinzugefuegt" (neu hinzugekommen, z.B. neuer Schrank), "entfernt" (weggefallen, z.B. Schrank entfernt) oder "veraendert" (z.B. M\u00f6bel umgestellt, neuer Verschmutzungsgrad). Wenn nichts Neues erkennbar ist, lasse "veraenderungen" leer.
"""
        else ""

        return """
        Du bist ein Experte f\u00fcr Wohnungsreinigung. $einleitung
        $raumKontext$vergleich
        Erkenne sichtbare Objekte, Oberfl\u00e4chen und Verschmutzungen (Staub, Flecken, Kalk, Fett, Unordnung).
        Leite daraus konkrete Reinigungsaufgaben ab. Antworte AUSSCHLIESSLICH als JSON-Objekt mit diesem Schema:
        {
          "raum": "<erkannter Raum>",
          "beobachtungen": ["..."],
          "aufgaben": [
            {
              "titel": "kurzer Aufgabentitel",
              "bereich": "z.B. Boden, Fenster, Arbeitsfl\u00e4che",
              "dauerMin": 15,
              "hilfsmittel": ["..."],
              "anleitung": "Schritt-f\u00fcr-Schritt",
              "intervall": "taeglich|woechentlich|zweiwoechentlich|monatlich|quartal|halbjaehrlich|jaehrlich",
              "prioritaet": 0.0
            }
          ],
          "veraenderungen": [
            { "typ": "hinzugefuegt|entfernt|veraendert", "objekt": "z.B. Schrank", "bemerkung": "kurz erkl\u00e4rt" }
          ]
        }
        prioritaet: 0-1, wie dringend/auff\u00e4llig die Aufgabe auf den Fotos wirkt. dauerMin realistisch sch\u00e4tzen.
        Jede Aufgabe darf nur einmal vorkommen (nicht pro Bild wiederholen).
    """.trimIndent()
    }

    /** Erzeugt den Prompt für die KI-Aufgaben-Ergänzung inkl. bestehender Nutzerräume. */
    fun fuerErgaenzung(
        titel: String,
        raum: String? = null,
        vorhandeneRaeume: List<String> = emptyList()
    ): String = buildString {
        appendLine("Du bist ein praktischer Haushalts- und Reinigungsassistent.")
        append("Ergänze für die Reinigungsaufgabe \"$titel\"")
        if (!raum.isNullOrBlank()) append(" im Raum \"$raum\"")
        appendLine(" realistische Details.")
        if (vorhandeneRaeume.isNotEmpty()) {
            appendLine(
                "Bestehende Räume des Nutzers: ${vorhandeneRaeume.joinToString(", ")}. " +
                    "Wähle für \"bereich\" bevorzugt genau einen dieser Raumnamen, wenn er passt."
            )
        }
        appendLine("Antworte AUSSCHLIESSLICH als JSON-Objekt mit genau diesem Schema:")
        appendLine(
            """
            {
              "titel": "$titel",
              "bereich": "passender Raumname (z.B. Küche, Bad, Wohnen, Flur, Schlafen)",
              "dauerMin": 15,
              "hilfsmittel": ["Hilfsmittel 1", "Hilfsmittel 2"],
              "anleitung": "Kurze, praxisnahe Schritt-für-Schritt-Anleitung (2-3 Sätze)",
              "intervall": "taeglich|woechentlich|zweiwoechentlich|monatlich|quartal|halbjaehrlich|jaehrlich",
              "prioritaet": 0.5
            }
            """.trimIndent()
        )
    }

    /**
     * Löst den finalen Zielraum nach einer Foto-Analyse sauber auf:
     * Ignoriert den Platzhalter „Automatisch“, nutzt stattdessen den erkannten Raum
     * und mappt ihn auf vorhandene Nutzerräume (z. B. „Wohnzimmer“ statt neuem „Wohnen“).
     */
    fun loeseZielRaum(
        erkannt: String,
        gewaehlt: String?,
        vorhandeneRaeume: List<String> = emptyList()
    ): String {
        val nutzerWahl = gewaehlt?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("Automatisch", ignoreCase = true)
        }
        val basis = nutzerWahl ?: erkannt.trim().ifBlank { "Sonstiges" }
        return DuplikatErkennung.findePassendenRaum(basis, vorhandeneRaeume) ?: basis
    }
}

class MistralVisionClient(
    private val apiKey: String,
    private val model: String = "mistral-medium-latest"
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun analysiereFoto(raum: String, imageDataUrl: String): Result<FotoAnalyse> =
        analysiereFotos(raum, listOf(imageDataUrl))

    suspend fun analysiereFotos(
        raum: String,
        imageDataUrls: List<String>,
        bisherigeObjekte: String? = null,
        vorhandeneRaeume: List<String> = emptyList()
    ): Result<FotoAnalyse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val requestJson = buildJsonObject {
                    put("model", model)
                    put("messages", buildJsonArray {
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", buildJsonArray {
                                add(buildJsonObject {
                                    put("type", "text")
                                    put(
                                        "text",
                                        FotoPrompt.fuerRaum(
                                            raum = raum,
                                            anzahlBilder = imageDataUrls.size,
                                            bisherigeObjekte = bisherigeObjekte,
                                            vorhandeneRaeume = vorhandeneRaeume
                                        )
                                    )
                                })
                                imageDataUrls.forEach { url ->
                                    add(buildJsonObject {
                                        put("type", "image_url")
                                        put("image_url", buildJsonObject {
                                            put("url", url)
                                        })
                                    })
                                }
                            })
                        })
                    })
                    put("response_format", buildJsonObject { put("type", "json_object") })
                    put("temperature", 0.2)
                }.toString()

                val conn = URL("https://api.mistral.ai/v1/chat/completions").openConnection()
                    as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 15000
                    conn.readTimeout = 60000
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("Authorization", "Bearer $apiKey")

                    conn.outputStream.use { it.write(requestJson.toByteArray(Charsets.UTF_8)) }

                    val code = conn.responseCode
                    val antwort = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.bufferedReader()?.use { it.readText() } ?: ""
                    check(code in 200..299) {
                        "Mistral API Fehler (HTTP $code): ${antwort.take(200)}"
                    }

                    val wrapper = json.decodeFromString<ChatResponse>(antwort)
                    val content = wrapper.choices.firstOrNull()?.message?.content ?: "{}"
                    json.decodeFromString<FotoAnalyse>(content)
                } finally {
                    conn.disconnect()
                }
            }
        }

    /**
     * 2.6 / 2.7 — KI-Assistent für neue Aufgaben: ergänzt anhand eines Titels (und optional Raums
     * sowie bestehender Nutzerräume) realistisches Intervall, Dauer, Hilfsmittel und Anleitung.
     */
    suspend fun ergaenzeAufgabe(
        titel: String,
        raum: String? = null,
        vorhandeneRaeume: List<String> = emptyList()
    ): Result<FotoAufgabe> =
        withContext(Dispatchers.IO) {
            runCatching {
                val prompt = FotoPrompt.fuerErgaenzung(titel, raum, vorhandeneRaeume)

                val requestJson = buildJsonObject {
                    put("model", "mistral-small-latest")
                    put("messages", buildJsonArray {
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", prompt)
                        })
                    })
                    put("response_format", buildJsonObject { put("type", "json_object") })
                    put("temperature", 0.2)
                }.toString()

                val conn = URL("https://api.mistral.ai/v1/chat/completions").openConnection()
                    as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 15000
                    conn.readTimeout = 30000
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("Authorization", "Bearer $apiKey")

                    conn.outputStream.use { it.write(requestJson.toByteArray(Charsets.UTF_8)) }

                    val code = conn.responseCode
                    val antwort = (if (code in 200..299) conn.inputStream else conn.errorStream)
                        ?.bufferedReader()?.use { it.readText() } ?: ""
                    check(code in 200..299) {
                        "Mistral API Fehler (HTTP $code): ${antwort.take(180)}"
                    }

                    val wrapper = json.decodeFromString<ChatResponse>(antwort)
                    val content = wrapper.choices.firstOrNull()?.message?.content ?: "{}"
                    json.decodeFromString<FotoAufgabe>(content)
                } finally {
                    conn.disconnect()
                }
            }
        }
}

@Serializable
data class ChatResponse(val choices: List<Choice> = emptyList()) {
    @Serializable
    data class Choice(val message: Message = Message()) {
        @Serializable
        data class Message(val role: String = "", val content: String = "")
    }
}
