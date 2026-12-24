package com.putzplan.app.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.putzplan.app.ui.DringlichkeitBadge
import com.putzplan.app.ui.PlanUi
import com.putzplan.app.ui.RaumPille
import com.putzplan.app.ui.theme.LocalIsDarkTheme
import com.putzplan.app.ui.theme.StoppuhrTextStyle

/**
 * Vollständiges Aufgaben-Detail-BottomSheet:
 * Zeigt Anleitung, Hilfsmittel, gelernte Dauer, Statistik, Stoppuhr-Steuerung sowie
 * Abhaken mit wählbarer Ist-Dauer, Später, Bearbeiten und Löschen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailSheet(
    zeile: PlanUi.PlanZeileUi,
    laeuft: Boolean,
    pausiert: Boolean,
    sekunden: Long,
    onDismiss: () -> Unit,
    onErledigt: (dauerMin: Int?) -> Unit,
    onStartPause: () -> Unit,
    onStop: () -> Unit,
    onSpaeter: () -> Unit,
    onBearbeiten: () -> Unit,
    onLoeschen: () -> Unit
) {
    val dunkel = LocalIsDarkTheme.current
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    var dauerText by remember(zeile.id, zeile.dauerMin) { mutableStateOf(zeile.dauerMin.toString()) }
    var zeigeLoeschBestaetigung by remember { mutableStateOf(false) }

    val stoppuhrAktiv = laeuft || pausiert
    val zeitText = "%02d:%02d".format(sekunden / 60, sekunden % 60)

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: Raum + Fälligkeit + Titel
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RaumPille(raum = zeile.raum, dunkel = dunkel)
                    val faelligLabel = when {
                        zeile.ueberfaellig && -zeile.tageBis == 0L -> "Heute fällig"
                        zeile.ueberfaellig -> "Überfällig seit ${-zeile.tageBis} T."
                        zeile.tageBis == 1L -> "Morgen fällig"
                        else -> "Fällig in ${zeile.tageBis} T."
                    }
                    DringlichkeitBadge(text = faelligLabel, kritisch = zeile.ueberfaellig && -zeile.tageBis > 0L)
                }
                Text(
                    text = zeile.titel,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // 3 kompakte Kennzahl-Kacheln
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailInfoKachel(
                    icon = Icons.Outlined.Repeat,
                    label = "Intervall",
                    wert = zeile.intervallLabel,
                    modifier = Modifier.weight(1f)
                )
                DetailInfoKachel(
                    icon = Icons.Outlined.Schedule,
                    label = if (zeile.durchschnittDauerMin != null) "Ø Gelernt" else "Schätzung",
                    wert = "${zeile.durchschnittDauerMin ?: zeile.dauerMin} Min.",
                    modifier = Modifier.weight(1f)
                )
                DetailInfoKachel(
                    icon = Icons.Outlined.History,
                    label = "Erledigt",
                    wert = "${zeile.erledigtZaehler}×",
                    modifier = Modifier.weight(1f)
                )
            }

            // Stoppuhr-Bereich
            Surface(
                color = if (stoppuhrAktiv) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = if (stoppuhrAktiv) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = if (stoppuhrAktiv) zeitText else "Stoppuhr",
                                style = if (stoppuhrAktiv) StoppuhrTextStyle else MaterialTheme.typography.titleSmall,
                                color = if (stoppuhrAktiv) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    laeuft -> "Läuft – reale Dauer wird gelernt"
                                    pausiert -> "Pausiert"
                                    else -> "Misst deine echte Putzzeit"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (stoppuhrAktiv) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(onClick = onStartPause) {
                            Icon(
                                imageVector = if (laeuft) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                when {
                                    laeuft -> "Pause"
                                    pausiert -> "Weiter"
                                    else -> "Start"
                                }
                            )
                        }
                        if (stoppuhrAktiv) {
                            Button(onClick = { onStop(); onDismiss() }) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Hilfsmittel
            if (zeile.hilfsmittel.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CleaningServices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Hilfsmittel", style = MaterialTheme.typography.titleSmall)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        zeile.hilfsmittel.forEach { mittel ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = mittel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Anleitung
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Schritt-für-Schritt", style = MaterialTheme.typography.titleSmall)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = zeile.anleitung.ifBlank { "Noch keine Anleitung hinterlegt. Über „Bearbeiten“ kannst du Schritte ergänzen." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (zeile.anleitung.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            HorizontalDivider()

            // Abschließen mit wählbarer Ist-Dauer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Abschließen – gebrauchte Zeit (Min.)", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(5, 10, 15, 20, 30, 45).forEach { min ->
                        FilterChip(
                            selected = dauerText == min.toString(),
                            onClick = { dauerText = min.toString() },
                            label = { Text("$min Min.") }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = dauerText,
                        onValueChange = { dauerText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Min.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(96.dp)
                    )
                    Button(
                        onClick = {
                            val dauer = dauerText.toIntOrNull()?.takeIf { it > 0 } ?: zeile.dauerMin
                            onErledigt(dauer)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Als erledigt abhaken")
                    }
                }
            }

            // Sekundäraktionen
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onSpaeter(); onDismiss() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Update, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Später")
                }
                OutlinedButton(
                    onClick = { onDismiss(); onBearbeiten() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bearbeiten")
                }
            }
            TextButton(
                onClick = { zeigeLoeschBestaetigung = true },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Aufgabe löschen", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (zeigeLoeschBestaetigung) {
        AlertDialog(
            onDismissRequest = { zeigeLoeschBestaetigung = false },
            title = { Text("Aufgabe löschen?") },
            text = { Text("„${zeile.titel}“ wird entfernt – direkt danach kannst du es per Rückgängig wiederherstellen.") },
            confirmButton = {
                TextButton(onClick = {
                    zeigeLoeschBestaetigung = false
                    onLoeschen()
                    onDismiss()
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { zeigeLoeschBestaetigung = false }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun DetailInfoKachel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    wert: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = wert,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
