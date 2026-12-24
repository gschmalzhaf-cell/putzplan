package com.putzplan.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.putzplan.app.logic.PlanIntelligenz
import com.putzplan.app.ui.DringlichkeitBadge
import com.putzplan.app.ui.PlanUi
import com.putzplan.app.ui.RaumPille
import com.putzplan.app.ui.federDruck
import com.putzplan.app.ui.theme.LocalIsDarkTheme
import com.putzplan.app.ui.theme.StoppuhrTextStyle
import com.putzplan.app.ui.theme.raumAkzentFarbe

/**
 * Entschlackte 2-Ebenen-Aufgabenkarte im Soft-Mint-Look:
 * - Vorne: RaumPille, Dringlichkeit, Titel, kompakte Meta-Zeile, 1-Tipp-Erledigen mit Haptik
 *   und schlanke Stoppuhr-Pille.
 * - Ebene 2: Tap auf die Karte öffnet [TaskDetailSheet]; Overflow-Menü bietet direkten Zugriff
 *   auf Später, Bearbeiten und Löschen.
 */
@Composable
fun TaskKarte(
    zeile: PlanUi.PlanZeileUi,
    laeuft: Boolean,
    pausiert: Boolean,
    sekunden: Long,
    imBesuchModus: Boolean = false,
    onErledigt: () -> Unit,
    onStartPause: () -> Unit,
    onStop: () -> Unit,
    onDetails: () -> Unit,
    onSpaeter: () -> Unit,
    onBearbeiten: () -> Unit,
    onLoeschen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dunkel = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val stoppuhrAktiv = laeuft || pausiert
    var menueOffen by remember { mutableStateOf(false) }

    val akzent = raumAkzentFarbe(zeile.raum, dunkel)
    val rahmenFarbe = when {
        stoppuhrAktiv -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        zeile.ueberfaellig -> MaterialTheme.colorScheme.error.copy(alpha = 0.42f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.70f)
    }
    val kartenFarbe = when {
        stoppuhrAktiv -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (dunkel) 0.35f else 0.42f)
        else -> if (dunkel) MaterialTheme.colorScheme.surfaceContainerLow
        else MaterialTheme.colorScheme.surfaceContainerLowest
    }

    val faelligKurz = when {
        zeile.ueberfaellig && -zeile.tageBis == 0L -> "Heute fällig"
        zeile.ueberfaellig -> "${-zeile.tageBis} T. überfällig"
        zeile.tageBis == 1L -> "Morgen"
        else -> "In ${zeile.tageBis} T."
    }

    val metaTeile = buildList {
        add("~${zeile.dauerMin} Min.")
        zeile.hilfsmittel.firstOrNull()?.let { add(it) }
        if (!zeile.ueberfaellig && zeile.tageBis >= 1L) add(faelligKurz)
    }
    val zeitText = "%02d:%02d".format(sekunden / 60, sekunden % 60)

    Surface(
        onClick = onDetails,
        color = kartenFarbe,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, rahmenFarbe),
        shadowElevation = if (dunkel) 0.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .federDruck(pressScale = 0.985f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Harmonisierter vertikaler Raum-Akzentstreifen (bei Überfälligkeit dezent mit Fehler-Akzent oben)
            Box(
                modifier = Modifier
                    .padding(start = 12.dp, top = 14.dp, bottom = 14.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (zeile.ueberfaellig) MaterialTheme.colorScheme.error else akzent)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 6.dp, top = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Zeile 1: Raum-Pille + Status-Badges
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RaumPille(raum = zeile.raum, dunkel = dunkel, kompakt = true)
                    if (zeile.ueberfaellig) {
                        DringlichkeitBadge(
                            text = if (-zeile.tageBis == 0L) "Heute" else "${-zeile.tageBis} T. überfällig",
                            kritisch = -zeile.tageBis > 0L
                        )
                    }
                    if (imBesuchModus && PlanIntelligenz.istBesuchsRaum(zeile.raum)) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "Besuch",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Zeile 2: Aufgabentitel
                Text(
                    text = zeile.titel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Zeile 3: Kompakte Meta-Zeile
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = metaTeile.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Zeile 4: Stoppuhr-Steuerung (kompakt wenn aus, hervorgehoben wenn aktiv)
                AnimatedVisibility(
                    visible = stoppuhrAktiv,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = zeitText,
                                    style = StoppuhrTextStyle,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStartPause()
                            },
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (laeuft) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (laeuft) "Stoppuhr pausieren" else "Stoppuhr fortsetzen",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (laeuft) "Pause" else "Weiter",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStop()
                            },
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Stop,
                                    contentDescription = "Stoppuhr stoppen und erledigen",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Fertig",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                if (!stoppuhrAktiv) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStartPause()
                            },
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Stoppuhr",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Rechte Spalte: 1-Tipp-Erledigen-Kreis + dezentes Overflow-Menü
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(top = 8.dp, bottom = 8.dp, end = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Overflow-Menü (oben rechts)
                Box {
                    IconButton(
                        onClick = { menueOffen = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Weitere Aktionen für ${zeile.titel}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menueOffen,
                        onDismissRequest = { menueOffen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Details & Anleitung") },
                            onClick = {
                                menueOffen = false
                                onDetails()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Auf später schieben") },
                            leadingIcon = { Icon(Icons.Default.Update, contentDescription = null) },
                            onClick = {
                                menueOffen = false
                                onSpaeter()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Bearbeiten") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = {
                                menueOffen = false
                                onBearbeiten()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Löschen", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menueOffen = false
                                onLoeschen()
                            }
                        )
                    }
                }

                // 1-Tipp-Erledigen-Button (48dp barrierefreies Touch-Target, Soft-Mint-Kreis)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .federDruck(pressScale = 0.90f, haptik = true)
                        .clickable(
                            role = Role.Button,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onErledigt()
                            }
                        )
                        .semantics {
                            contentDescription = "${zeile.titel} als erledigt markieren"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (dunkel) 0.55f else 0.50f),
                        shape = CircleShape,
                        border = BorderStroke(1.75.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
