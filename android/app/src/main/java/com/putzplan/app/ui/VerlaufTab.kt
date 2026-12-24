package com.putzplan.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.putzplan.app.ui.components.AktivitaetsBalkenChart
import com.putzplan.app.ui.components.PrognoseTagPunkt
import com.putzplan.app.ui.components.RaumFrischeListe
import com.putzplan.app.ui.components.RaumFrischePunkt
import com.putzplan.app.ui.components.RaumVerteilungPunkt
import com.putzplan.app.ui.components.RaumVerteilungsChart
import com.putzplan.app.ui.components.TagesAktivitaet
import com.putzplan.app.ui.components.WochenPrognoseChart
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val VERLAUF_ZEIT_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd.MM.yy · HH:mm", Locale.GERMANY)

private fun wochentagKurz(dow: DayOfWeek): String = when (dow) {
    DayOfWeek.MONDAY -> "Mo"
    DayOfWeek.TUESDAY -> "Di"
    DayOfWeek.WEDNESDAY -> "Mi"
    DayOfWeek.THURSDAY -> "Do"
    DayOfWeek.FRIDAY -> "Fr"
    DayOfWeek.SATURDAY -> "Sa"
    DayOfWeek.SUNDAY -> "So"
}

private enum class VerlaufsGruppe(val titel: String) {
    HEUTE("Heute"),
    GESTERN("Gestern"),
    DIESE_WOCHE("Diese Woche"),
    AELTER("Älter")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerlaufTab(vm: PutzplanViewModel) {
    val history by vm.history.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val plan by vm.plan.collectAsStateWithLifecycle()

    val zoneId = remember { ZoneId.systemDefault() }
    val heute = remember { LocalDate.now(zoneId) }

    // 7-Tage-Aktivität aus erledigten Verlaufseinträgen
    val aktivitaet7Tage = remember(history, heute) {
        val erledigtProDatum = history
            .filter { it.aktion == "erledigt" }
            .groupingBy { Instant.ofEpochMilli(it.zeitpunkt).atZone(zoneId).toLocalDate() }
            .eachCount()

        (6 downTo 0).map { offset ->
            val datum = heute.minusDays(offset.toLong())
            TagesAktivitaet(
                label = wochentagKurz(datum.dayOfWeek),
                anzahl = erledigtProDatum[datum] ?: 0,
                istHeute = offset == 0
            )
        }
    }

    // Raum-Verteilung für proportionales Balkendiagramm
    val raumVerteilung = remember(stats?.proRaum) {
        stats?.proRaum?.entries?.map { (raum, anzahl) ->
            RaumVerteilungPunkt(raum = raum, anzahl = anzahl)
        }.orEmpty()
    }

    // Raum-Frische-Score-Liste
    val raumFrischePunkte = remember(plan.raumFrische) {
        plan.raumFrische.map { rf ->
            RaumFrischePunkt(
                raum = rf.raum,
                scoreProzent = rf.score,
                offenAnzahl = rf.offeneAufgaben
            )
        }
    }

    // 7-Tage-Belastungsprognose
    val prognosePunkte = remember(plan.wochenPrognose) {
        plan.wochenPrognose.map { tb ->
            PrognoseTagPunkt(
                tagLabel = tb.wochentagKurz,
                minuten = tb.gesamtMinuten,
                aufgabenAnzahl = tb.anzahlAufgaben,
                ueberlastet = tb.ueberlastet,
                istHeute = tb.istHeute
            )
        }
    }

    // Datums-Gruppierung für die Verlaufsliste
    val gruppierterVerlauf = remember(history, heute) {
        val gestern = heute.minusDays(1)
        val wochenStart = heute.minusDays(6)
        history.groupBy { h ->
            val datum = Instant.ofEpochMilli(h.zeitpunkt).atZone(zoneId).toLocalDate()
            when {
                datum == heute -> VerlaufsGruppe.HEUTE
                datum == gestern -> VerlaufsGruppe.GESTERN
                !datum.isBefore(wochenStart) -> VerlaufsGruppe.DIESE_WOCHE
                else -> VerlaufsGruppe.AELTER
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        stats?.let { s ->
            // 1. Wochenziel-Hero mit animiertem Fortschrittsring
            item(key = "verlauf-hero") {
                val wochenZiel = maxOf(s.erledigtDieseWoche, s.geplantDieseWoche)
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Gesamt erledigt",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.80f)
                            )
                            Text(
                                text = "${s.gesamtErledigt} Aufgaben",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Diese Woche: ${s.erledigtDieseWoche} von $wochenZiel erledigt",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        FortschrittsRing(
                            erledigt = s.erledigtDieseWoche,
                            gesamt = wochenZiel,
                            allesErledigt = wochenZiel > 0 && s.erledigtDieseWoche >= wochenZiel
                        )
                    }
                }
            }

            // 2. 3 zentrierte KPI-Kacheln
            item(key = "kpi-row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        )
                    ) {
                        StatKachel(
                            wert = s.gesamtErledigt.toString(),
                            label = "Erledigt",
                            icon = Icons.Outlined.CheckCircle
                        )
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        )
                    ) {
                        StatKachel(
                            wert = s.taskCount.toString(),
                            label = "Im Plan",
                            icon = Icons.Outlined.Checklist
                        )
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        )
                    ) {
                        StatKachel(
                            wert = s.fotoErkenntnisse.toString(),
                            label = "Foto-Scans",
                            icon = Icons.Outlined.PhotoCamera
                        )
                    }
                }
            }

            // 3. 7-Tage-Aktivität (Canvas-Balkendiagramm)
            item(key = "aktivitaet-chart") {
                AktivitaetsBalkenChart(tage = aktivitaet7Tage)
            }

            // 4. 7-Tage-Belastungsprognose (Canvas-Ausblick)
            if (prognosePunkte.any { it.minuten > 0 }) {
                item(key = "prognose-chart") {
                    WochenPrognoseChart(tage = prognosePunkte)
                }
            }

            // 5. Raum-Frische-Score (0–100 %)
            if (raumFrischePunkte.isNotEmpty()) {
                item(key = "raum-frische") {
                    RaumFrischeListe(raeume = raumFrischePunkte)
                }
            }

            // 6. Proportionale Raum-Verteilung
            if (raumVerteilung.isNotEmpty()) {
                item(key = "raum-verteilung") {
                    RaumVerteilungsChart(eintraege = raumVerteilung)
                }
            }

            // 7. Putz-Gewohnheiten & Zeitschätzungs-Genauigkeit
            if (s.wochenStreak > 0 || s.lieblingsTag != null || s.gesamtMinutenErledigt > 0 || s.zeitGenauigkeit != null) {
                item(key = "gewohnheiten") {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "\uD83E\uDDE0 Deine Putz-Gewohnheiten",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (s.wochenStreak > 0) {
                                val wochenWort = if (s.wochenStreak == 1) "Woche" else "Wochen"
                                Text(
                                    text = "\uD83D\uDD25 Aktiv seit ${s.wochenStreak} $wochenWort in Folge",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (s.lieblingsTag != null) {
                                val zeitInfo = s.lieblingsZeit?.let { " ($it)" } ?: ""
                                Text(
                                    text = "\uD83D\uDCC5 Stärkster Putztag: ${s.lieblingsTag}$zeitInfo",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (s.gesamtMinutenErledigt > 0) {
                                val stunden = s.gesamtMinutenErledigt / 60
                                val restMin = s.gesamtMinutenErledigt % 60
                                val dauerText = if (stunden > 0) "$stunden Std. $restMin Min." else "$restMin Min."
                                Text(
                                    text = "\u23F1\uFE0F Insgesamt erfasste Putzzeit: $dauerText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            s.zeitGenauigkeit?.let { zg ->
                                val tendenzLabel = when (zg.tendenz) {
                                    "schneller" -> "meist schneller als geschätzt"
                                    "langsamer" -> "meist etwas gründlicher als geschätzt"
                                    else -> "sehr präzise Schätzungen"
                                }
                                Text(
                                    text = "\uD83C\uDFAF Schätzgenauigkeit: ${zg.genauigkeitProzent} % ($tendenzLabel)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }

            // 8. Alle 5 Erfolgs-Badges inkl. Fortschrittsbalken für gesperrte Meilensteine
            item(key = "badges") {
                val meilensteine = remember(s.gesamtErledigt) { alleBadgeMeilensteine(s.gesamtErledigt) }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Erfolge & Meilensteine", style = MaterialTheme.typography.titleSmall)
                            val erreicht = meilensteine.count { it.freigeschaltet }
                            Text(
                                text = "$erreicht / ${meilensteine.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            meilensteine.forEach { badge ->
                                Surface(
                                    color = if (badge.freigeschaltet) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.alpha(if (badge.freigeschaltet) 1f else 0.72f)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .width(148.dp)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(badge.emoji, fontSize = 18.sp)
                                            Text(
                                                text = badge.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (badge.freigeschaltet) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!badge.freigeschaltet) {
                                            LinearProgressIndicator(
                                                progress = { badge.fortschritt },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(5.dp)
                                                    .clip(RoundedCornerShape(3.dp)),
                                                color = MaterialTheme.colorScheme.primary,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                                            )
                                            Text(
                                                text = "${s.gesamtErledigt.coerceAtMost(badge.schwelle)} / ${badge.schwelle}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            Text(
                                                text = "Freigeschaltet",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 9. Verlauf (nach Datum gruppiert)
        item(key = "verlauf-titel") {
            Text(
                text = "Letzte Aktionen",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (history.isEmpty()) {
            item(key = "verlauf-leer") {
                IllustrativeLeerKarte(
                    illustrationRes = null,
                    titel = "Noch keine Aktionen",
                    beschreibung = "Sobald du Aufgaben erledigst, überspringst oder Räume scannst, erscheint dein Verlauf hier."
                )
            }
        } else {
            VerlaufsGruppe.entries.forEach { gruppe ->
                val eintraege = gruppierterVerlauf[gruppe].orEmpty()
                if (eintraege.isNotEmpty()) {
                    item(key = "gruppe-${gruppe.name}") {
                        Text(
                            text = gruppe.titel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    items(eintraege, key = { it.id }) { h ->
                        VerlaufKarte(
                            eintrag = h,
                            zoneId = zoneId,
                            onLoeschen = { vm.historyLoeschen(h.id) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerlaufKarte(
    eintrag: HistoryUi,
    zoneId: ZoneId,
    onLoeschen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (eintrag.aktion) {
        "erledigt" -> Icons.Default.TaskAlt
        "foto" -> Icons.Default.PhotoCamera
        "intervall-angepasst" -> Icons.Default.AutoFixHigh
        else -> Icons.Default.SkipNext
    }
    val iconTint = when (eintrag.aktion) {
        "erledigt" -> MaterialTheme.colorScheme.primary
        "foto", "intervall-angepasst" -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val aktionLabel = when (eintrag.aktion) {
        "erledigt" -> "Erledigt"
        "uebersprungen" -> "Später"
        "intervall-angepasst" -> "Intervall gelernt"
        "foto" -> "Foto-Scan"
        else -> eintrag.aktion
    }
    val zeitText = remember(eintrag.zeitpunkt) {
        Instant.ofEpochMilli(eintrag.zeitpunkt)
            .atZone(zoneId)
            .format(VERLAUF_ZEIT_FORMATTER)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = aktionLabel,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = eintrag.titel,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${eintrag.raum} · $aktionLabel · $zeitText" +
                        (eintrag.dauerMin?.let { " · $it Min." } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onLoeschen) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Eintrag ${eintrag.titel} löschen",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
