package com.putzplan.app.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.putzplan.app.data.Task
import com.putzplan.app.logic.AufgabenAssistent
import com.putzplan.app.logic.AufgabenParser
import com.putzplan.app.logic.DuplikatErkennung
import com.putzplan.app.logic.Konstanten
import com.putzplan.app.net.FotoAufgabe
import com.putzplan.app.ui.PlanUi
import com.putzplan.app.ui.theme.LocalIsDarkTheme
import com.putzplan.app.ui.theme.raumAkzentFarbe

private val STARTER_RAEUME = listOf("Küche", "Bad", "Wohnen", "Schlafen", "Flur")

/**
 * Vereinheitlichtes ModalBottomSheet zum Anlegen und Bearbeiten von Aufgaben.
 * Integriert:
 * - Freitext-Parser ([AufgabenParser.parse]) für 1-Tipp-Übernahme von Raum/Intervall/Dauer
 * - Offline-Wissensbasis ([AufgabenAssistent.vorschlagFuer])
 * - Live-Duplikat-Warnung ([DuplikatErkennung.findeDuplikat])
 * - Inline-Raum-Chips (+ Neuer Raum ohne Dialog-im-Dialog)
 * - Intervall-Chips, Dauer-Presets + numerisches Eingabefeld
 * - Optionalen KI-Ergänzungs-Callback ([onKiErgaenzen])
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskFormSheet(
    bestehendeRaeume: List<String>,
    vorhandeneTasks: List<Task> = emptyList(),
    bearbeiteZeile: PlanUi.PlanZeileUi? = null,
    hatApiKey: Boolean = false,
    onKiErgaenzen: ((titel: String, raum: String?, onErgebnis: (Result<FotoAufgabe>) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSpeichern: (
        titel: String,
        raum: String,
        intervall: String,
        dauerMin: Int,
        hilfsmittel: List<String>,
        anleitung: String
    ) -> Unit
) {
    val dunkel = LocalIsDarkTheme.current
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val istBearbeiten = bearbeiteZeile != null

    var titel by remember(bearbeiteZeile?.id) { mutableStateOf(bearbeiteZeile?.titel ?: "") }
    var raum by remember(bearbeiteZeile?.id) { mutableStateOf(bearbeiteZeile?.raum ?: "") }
    var intervall by remember(bearbeiteZeile?.id) { mutableStateOf(bearbeiteZeile?.intervallKey ?: "woechentlich") }
    var dauer by remember(bearbeiteZeile?.id) { mutableStateOf((bearbeiteZeile?.dauerMin ?: 15).toString()) }
    var hilfsmittel by remember(bearbeiteZeile?.id) {
        mutableStateOf(bearbeiteZeile?.hilfsmittel?.joinToString(", ") ?: "")
    }
    var anleitung by remember(bearbeiteZeile?.id) { mutableStateOf(bearbeiteZeile?.anleitung ?: "") }

    var zeigeNeuerRaum by remember { mutableStateOf(false) }
    var neuerRaumText by remember { mutableStateOf("") }
    var kiLaedt by remember { mutableStateOf(false) }
    var kiFehler by remember { mutableStateOf<String?>(null) }

    val raumListe = remember(bestehendeRaeume, raum) {
        val basis = bestehendeRaeume.ifEmpty { STARTER_RAEUME }
        if (raum.isNotBlank() && basis.none { it.equals(raum, ignoreCase = true) }) {
            basis + raum
        } else {
            basis
        }
    }

    val geparst = remember(titel, bestehendeRaeume) {
        AufgabenParser.parse(titel, bestehendeRaeume)
    }
    val offlineVorschlag = remember(titel, bestehendeRaeume) {
        AufgabenAssistent.vorschlagFuer(titel, bestehendeRaeume)
    }
    val vergleichsTasks = remember(vorhandeneTasks, bearbeiteZeile?.id) {
        if (bearbeiteZeile == null) vorhandeneTasks
        else vorhandeneTasks.filterNot { it.id == bearbeiteZeile.id }
    }
    val duplikat = remember(titel, raum, vergleichsTasks) {
        if (titel.trim().length < 3) null
        else DuplikatErkennung.findeDuplikat(titel, raum.ifBlank { null }, vergleichsTasks)
    }

    val kannSpeichern = titel.isNotBlank() && raum.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (istBearbeiten) "Aufgabe bearbeiten" else "Neue Aufgabe",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Titel-Eingabe (unterstützt Schnelleingabe)
            OutlinedTextField(
                value = titel,
                onValueChange = {
                    titel = it
                    kiFehler = null
                },
                label = { Text("Aufgabe *") },
                placeholder = { Text("z. B. Alle 2 Wochen Bad Spiegel 10 Min") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            // 1. Live Smart-Parse-Banner (AufgabenParser)
            AnimatedVisibility(
                visible = geparst.hatStrukturierteTreffer,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoFixHigh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Schnelleingabe erkannt",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            val teile = buildList {
                                geparst.erkannterRaum?.let { add(it) }
                                geparst.erkanntesIntervall?.let { add(Konstanten.intervallLabel(it)) }
                                geparst.erkannteDauerMin?.let { add("$it Min.") }
                            }
                            Text(
                                text = "${geparst.bereinigterTitel} · ${teile.joinToString(" · ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                titel = geparst.bereinigterTitel
                                geparst.erkannterRaum?.let { raum = it }
                                geparst.erkanntesIntervall?.let { intervall = it }
                                geparst.erkannteDauerMin?.let { dauer = it.toString() }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Übernehmen", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // 2. Live Offline-Smart-Vorschlag (AufgabenAssistent)
            AnimatedVisibility(
                visible = offlineVorschlag != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                offlineVorschlag?.let { v ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "✨ Smart-Vorschlag",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "${v.raum} · ${Konstanten.intervallLabel(v.intervall)} · ${v.dauerMin} Min.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (raum.isBlank()) raum = v.raum
                                    intervall = v.intervall
                                    dauer = v.dauerMin.toString()
                                    hilfsmittel = v.hilfsmittel.joinToString(", ")
                                    anleitung = v.anleitung
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Ausfüllen", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // 3. Live Duplikat-Warnbanner (DuplikatErkennung)
            AnimatedVisibility(
                visible = duplikat != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                duplikat?.let { treffer ->
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (treffer.exakt)
                                    "Bereits im Plan: „${treffer.titel}“ (${treffer.raum})."
                                else
                                    "Ähnliche Aufgabe im Plan: „${treffer.titel}“ (${treffer.raum}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            // 4. Optionaler KI-Assistent (Mistral)
            if (hatApiKey && onKiErgaenzen != null && titel.trim().length >= 3) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalButton(
                        enabled = !kiLaedt,
                        onClick = {
                            kiLaedt = true
                            kiFehler = null
                            onKiErgaenzen(titel.trim(), raum.ifBlank { null }) { res ->
                                kiLaedt = false
                                res.fold(
                                    onSuccess = { a ->
                                        if (raum.isBlank() && a.bereich.isNotBlank()) raum = a.bereich
                                        if (Konstanten.istGueltigesIntervall(a.intervall)) intervall = a.intervall
                                        if (a.dauerMin > 0) dauer = a.dauerMin.toString()
                                        if (a.hilfsmittel.isNotEmpty()) hilfsmittel = a.hilfsmittel.joinToString(", ")
                                        if (a.anleitung.isNotBlank()) anleitung = a.anleitung
                                    },
                                    onFailure = { e ->
                                        kiFehler = e.message ?: "KI-Ergänzung fehlgeschlagen"
                                    }
                                )
                            }
                        }
                    ) {
                        if (kiLaedt) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (kiLaedt) "KI ergänzt Details …" else "Mit KI ergänzen")
                    }
                    kiFehler?.let { fehler ->
                        Text(
                            text = fehler,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // 5. Raum-Auswahl als Inline-Chips (+ Neuer Raum ohne verschachtelten Dialog)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Raum *", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    raumListe.forEach { r ->
                        val gewaehlt = raum.equals(r, ignoreCase = true)
                        FilterChip(
                            selected = gewaehlt,
                            onClick = { raum = r },
                            leadingIcon = {
                                if (gewaehlt) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                } else {
                                    Box(
                                        Modifier
                                            .size(8.dp)
                                            .background(raumAkzentFarbe(r, dunkel), CircleShape)
                                    )
                                }
                            },
                            label = { Text(r) }
                        )
                    }
                    FilterChip(
                        selected = zeigeNeuerRaum,
                        onClick = { zeigeNeuerRaum = !zeigeNeuerRaum },
                        leadingIcon = {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Neuer Raum") }
                    )
                }
                AnimatedVisibility(
                    visible = zeigeNeuerRaum,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        OutlinedTextField(
                            value = neuerRaumText,
                            onValueChange = { neuerRaumText = it },
                            label = { Text("Neuer Raumname") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            enabled = neuerRaumText.isNotBlank(),
                            onClick = {
                                raum = neuerRaumText.trim()
                                neuerRaumText = ""
                                zeigeNeuerRaum = false
                            }
                        ) {
                            Text("Wählen")
                        }
                    }
                }
            }

            // 6. Intervall-Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Intervall", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Konstanten.INTERVALLE.forEach { iv ->
                        FilterChip(
                            selected = intervall == iv.key,
                            onClick = { intervall = iv.key },
                            label = { Text(iv.label) }
                        )
                    }
                }
            }

            // 7. Dauer-Presets + numerisches Eingabefeld
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Geschätzte Dauer", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(5, 10, 15, 20, 30, 45).forEach { min ->
                        FilterChip(
                            selected = dauer == min.toString(),
                            onClick = { dauer = min.toString() },
                            label = { Text("$min Min.") }
                        )
                    }
                }
                OutlinedTextField(
                    value = dauer,
                    onValueChange = { dauer = it.filter(Char::isDigit).take(3) },
                    label = { Text("Dauer in Minuten") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 8. Hilfsmittel & Anleitung
            OutlinedTextField(
                value = hilfsmittel,
                onValueChange = { hilfsmittel = it },
                label = { Text("Hilfsmittel (Komma-getrennt)") },
                placeholder = { Text("z. B. Staubsauger, Mikrofasertuch") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = anleitung,
                onValueChange = { anleitung = it },
                label = { Text("Anleitung (optional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))

            // Footer-Aktionen
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Abbrechen")
                }
                Button(
                    enabled = kannSpeichern,
                    onClick = {
                        onSpeichern(
                            titel.trim(),
                            raum.trim(),
                            intervall,
                            dauer.toIntOrNull()?.takeIf { it > 0 } ?: (bearbeiteZeile?.dauerMin ?: 15),
                            hilfsmittel.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                            anleitung.trim()
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(if (istBearbeiten) "Speichern" else "Anlegen")
                }
            }
        }
    }
}
