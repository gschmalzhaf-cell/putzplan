package com.putzplan.app.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.putzplan.app.data.ImportModus
import com.putzplan.app.logic.PlanPrognose
import com.putzplan.app.ui.theme.ThemeMode

/**
 * Aufgeräumtes Einstellungs-BottomSheet mit 5 klaren Sektionen:
 * - Erscheinungsbild (ThemeMode: System / Hell / Dunkel)
 * - Smarte Erinnerungen (WorkManager-Toggle, Uhrzeit-Stepper & gelernte Empfehlung)
 * - Urlaub & Pause (+3 / +7 / +14 Tage mit Sicherheitsabfrage)
 * - Datensicherung (JSON-Export & -Import mit Modus-Wahl)
 * - Mistral KI (maskierter API-Key mit Augen-Toggle) & Diagnose-Report
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EinstellungenSheet(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    erinnerungAktiv: Boolean,
    erinnerungStunde: Int,
    hatBenachrichtigungsRecht: Boolean,
    empfohleneErinnerung: PlanPrognose.ErinnerungsEmpfehlung?,
    onErinnerungChange: (aktiv: Boolean, stunde: Int) -> Unit,
    onErinnerungsRechtAnfragen: () -> Unit,
    onEmpfehlungUebernehmen: () -> Unit,
    onPlanPausieren: (tage: Int) -> Unit,
    onBackupExportieren: () -> Unit,
    onBackupImportieren: (ImportModus) -> Unit,
    apiKey: String,
    onApiKeySpeichern: (String) -> Unit,
    onReportOeffnen: () -> Unit,
    appVersion: String,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val keyState = rememberTextFieldState(initialText = apiKey)
    var keySichtbar by remember { mutableStateOf(false) }
    var zeigeImportAuswahl by remember { mutableStateOf(false) }
    var pauseBestaetigungTage by remember { mutableStateOf<Int?>(null) }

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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "Einstellungen",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 1. Erscheinungsbild
            Sektion(icon = Icons.Outlined.Palette, titel = "Erscheinungsbild") {
                val modi = ThemeMode.entries
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modi.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modi.size),
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            // 2. Smarte Erinnerungen
            Sektion(icon = Icons.Outlined.Notifications, titel = "Smarte Erinnerungen") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Lokale Putz-Erinnerung", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Benachrichtigt dich nur, wenn Aufgaben fällig sind.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = erinnerungAktiv,
                        onCheckedChange = { aktiv ->
                            if (aktiv && !hatBenachrichtigungsRecht) {
                                onErinnerungsRechtAnfragen()
                            }
                            onErinnerungChange(aktiv, erinnerungStunde)
                        }
                    )
                }

                if (erinnerungAktiv && !hatBenachrichtigungsRecht) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Benachrichtigungen sind noch nicht erlaubt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onErinnerungsRechtAnfragen) {
                                Text("Erlauben")
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = erinnerungAktiv,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Uhrzeit", style = MaterialTheme.typography.labelLarge)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalIconButton(
                                    onClick = {
                                        if (erinnerungStunde > 6) {
                                            onErinnerungChange(true, erinnerungStunde - 1)
                                        }
                                    },
                                    enabled = erinnerungStunde > 6,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Eine Stunde früher")
                                }
                                Text(
                                    text = "%02d:00 Uhr".format(erinnerungStunde),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                FilledTonalIconButton(
                                    onClick = {
                                        if (erinnerungStunde < 22) {
                                            onErinnerungChange(true, erinnerungStunde + 1)
                                        }
                                    },
                                    enabled = erinnerungStunde < 22,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Eine Stunde später")
                                }
                            }
                        }

                        empfohleneErinnerung?.let { empf ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = empf.begruendung,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (erinnerungStunde != empf.stunde) {
                                        FilledTonalButton(
                                            onClick = onEmpfehlungUebernehmen,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("%02d:00".format(empf.stunde))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Urlaub & Pause
            Sektion(icon = Icons.Outlined.BeachAccess, titel = "Urlaub & Pause") {
                Text(
                    "Verschiebt alle Fälligkeiten nach hinten, damit nach Urlaub oder Krankheit keine Überfällig-Lawine entsteht.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 7, 14).forEach { tage ->
                        FilledTonalButton(
                            onClick = { pauseBestaetigungTage = tage },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+$tage Tage")
                        }
                    }
                }
            }

            // 4. Datensicherung (JSON)
            Sektion(icon = Icons.Outlined.Download, titel = "Datensicherung (JSON)") {
                Text(
                    "Lokales Backup deiner Aufgaben, Verläufe und Scans über die Android-Dateiauswahl (ohne API-Key).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onBackupExportieren,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exportieren")
                    }
                    OutlinedButton(
                        onClick = { zeigeImportAuswahl = !zeigeImportAuswahl },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Importieren")
                    }
                }
                AnimatedVisibility(
                    visible = zeigeImportAuswahl,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Import-Modus wählen:", style = MaterialTheme.typography.labelLarge)
                            FilledTonalButton(
                                onClick = {
                                    zeigeImportAuswahl = false
                                    onBackupImportieren(ImportModus.ZUSAMMENFUEHREN)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Zusammenführen (empfohlen)")
                            }
                            OutlinedButton(
                                onClick = {
                                    zeigeImportAuswahl = false
                                    onBackupImportieren(ImportModus.ERSETZEN)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Bestehende Daten ersetzen", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // 5. Mistral KI & Diagnose
            Sektion(icon = Icons.Outlined.Key, titel = "Mistral KI & Diagnose") {
                OutlinedSecureTextField(
                    state = keyState,
                    label = { Text("Mistral API-Key (optional)") },
                    textObfuscationMode = if (keySichtbar) TextObfuscationMode.Visible
                    else TextObfuscationMode.Hidden,
                    trailingIcon = {
                        IconButton(onClick = { keySichtbar = !keySichtbar }) {
                            Icon(
                                imageVector = if (keySichtbar) Icons.Outlined.VisibilityOff
                                else Icons.Outlined.Visibility,
                                contentDescription = if (keySichtbar) "API-Key verbergen" else "API-Key anzeigen"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Bleibt ausschließlich lokal auf diesem Gerät und wird von Cloud-Backups ausgeschlossen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val keyAktuell = keyState.text.toString().trim()
                if (keyAktuell != apiKey.trim()) {
                    Button(
                        onClick = { onApiKeySpeichern(keyAktuell) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("API-Key speichern")
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 2.dp))

                OutlinedButton(
                    onClick = onReportOeffnen,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Diagnose-Report erstellen")
                }
            }

            // Versions-Footer
            Text(
                text = "Gideon's Putzplan · Version $appVersion · 100 % offline",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    pauseBestaetigungTage?.let { tage ->
        AlertDialog(
            onDismissRequest = { pauseBestaetigungTage = null },
            title = { Text("Plan um $tage Tage pausieren?") },
            text = { Text("Alle Aufgaben-Fälligkeiten werden um $tage Tage nach hinten verschoben.") },
            confirmButton = {
                Button(onClick = {
                    pauseBestaetigungTage = null
                    onPlanPausieren(tage)
                }) { Text("Pausieren") }
            },
            dismissButton = {
                TextButton(onClick = { pauseBestaetigungTage = null }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun Sektion(
    icon: ImageVector,
    titel: String,
    inhalt: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = titel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            inhalt()
        }
    }
}
