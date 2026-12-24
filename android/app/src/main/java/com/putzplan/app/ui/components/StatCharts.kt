package com.putzplan.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.putzplan.app.ui.theme.ChartZahlTextStyle
import com.putzplan.app.ui.theme.LocalIsDarkTheme
import com.putzplan.app.ui.theme.frischeFarben
import com.putzplan.app.ui.theme.raumAkzentFarbe

/** Datenpunkt für das 7-Tage-Aktivitäts-Balkendiagramm. */
data class TagesAktivitaet(
    val label: String,
    val anzahl: Int,
    val istHeute: Boolean = false
)

/** Datenpunkt für die proportionale Raum-Verteilung. */
data class RaumVerteilungPunkt(
    val raum: String,
    val anzahl: Int
)

/** Datenpunkt für den Raum-Frische-Score (0..100 %). */
data class RaumFrischePunkt(
    val raum: String,
    val scoreProzent: Int,
    val offenAnzahl: Int = 0
)

/** Datenpunkt für die 7-Tage-Belastungsprognose in Minuten. */
data class PrognoseTagPunkt(
    val tagLabel: String,
    val minuten: Int,
    val aufgabenAnzahl: Int = 0,
    val ueberlastet: Boolean = minuten > 45,
    val istHeute: Boolean = false
)

/**
 * Animiertes 7-Tage-Aktivitäts-Balkendiagramm (Compose Canvas, reine UI-Komponente).
 */
@Composable
fun AktivitaetsBalkenChart(
    tage: List<TagesAktivitaet>,
    modifier: Modifier = Modifier,
    titel: String = "Aktivität der letzten 7 Tage"
) {
    if (tage.isEmpty()) return

    var gestartet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { gestartet = true }
    val animFaktor by animateFloatAsState(
        targetValue = if (gestartet) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "aktivitaetBars"
    )

    val gesamt = tage.sumOf { it.anzahl }
    val maxWert = (tage.maxOfOrNull { it.anzahl } ?: 1).coerceAtLeast(1)

    val heuteFarbe = MaterialTheme.colorScheme.primary
    val aktivFarbe = MaterialTheme.colorScheme.secondary.copy(alpha = 0.78f)
    val leerFarbe = MaterialTheme.colorScheme.surfaceContainerHighest
    val linieFarbe = MaterialTheme.colorScheme.outlineVariant

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$titel: insgesamt $gesamt erledigte Aufgaben in ${tage.size} Tagen."
            }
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
                Text(titel, style = MaterialTheme.typography.titleSmall)
                Text(
                    "$gesamt erledigt",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Zahlen über den Balken
            Row(Modifier.fillMaxWidth()) {
                tage.forEach { tag ->
                    Text(
                        text = if (tag.anzahl > 0) "${tag.anzahl}" else "",
                        style = ChartZahlTextStyle,
                        color = if (tag.istHeute) heuteFarbe else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Canvas-Balken
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            ) {
                val n = tage.size
                val slotBreite = size.width / n
                val balkenBreite = (slotBreite * 0.48f).coerceAtMost(28.dp.toPx())
                val radius = CornerRadius(balkenBreite / 2f, balkenBreite / 2f)
                val bodenY = size.height - 2.dp.toPx()
                val maxHoehe = (bodenY - 6.dp.toPx()).coerceAtLeast(12f)
                val minHoehe = 6.dp.toPx()

                // Dezente Basislinie
                drawLine(
                    color = linieFarbe,
                    start = Offset(0f, bodenY),
                    end = Offset(size.width, bodenY),
                    strokeWidth = 1.dp.toPx()
                )

                tage.forEachIndexed { idx, tag ->
                    val centerX = slotBreite * idx + slotBreite / 2f
                    val left = centerX - balkenBreite / 2f
                    val ratio = tag.anzahl.toFloat() / maxWert
                    val hoehe = if (tag.anzahl > 0) {
                        (maxHoehe * ratio * animFaktor).coerceAtLeast(minHoehe)
                    } else {
                        minHoehe
                    }
                    val farbe = when {
                        tag.anzahl == 0 -> leerFarbe
                        tag.istHeute -> heuteFarbe
                        else -> aktivFarbe
                    }
                    drawRoundRect(
                        color = farbe,
                        topLeft = Offset(left, bodenY - hoehe),
                        size = Size(balkenBreite, hoehe),
                        cornerRadius = radius
                    )
                }
            }

            // Wochentags-Labels
            Row(Modifier.fillMaxWidth()) {
                tage.forEach { tag ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = tag.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tag.istHeute) heuteFarbe else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        if (tag.istHeute) {
                            Box(
                                Modifier
                                    .size(4.dp)
                                    .background(heuteFarbe, CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Proportionale horizontale Raum-Verteilung in den jeweiligen Raumfarben.
 */
@Composable
fun RaumVerteilungsChart(
    eintraege: List<RaumVerteilungPunkt>,
    modifier: Modifier = Modifier,
    titel: String = "Erledigt nach Raum",
    maxAnzeige: Int = 6
) {
    val sortiert = remember(eintraege, maxAnzeige) {
        eintraege.filter { it.anzahl > 0 }.sortedByDescending { it.anzahl }.take(maxAnzeige)
    }
    if (sortiert.isEmpty()) return

    val dunkel = LocalIsDarkTheme.current
    val gesamt = eintraege.sumOf { it.anzahl }.coerceAtLeast(1)
    val maxWert = sortiert.first().anzahl.coerceAtLeast(1)

    var gestartet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { gestartet = true }
    val animFaktor by animateFloatAsState(
        targetValue = if (gestartet) 1f else 0f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "raumVerteilung"
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(titel, style = MaterialTheme.typography.titleSmall)
            sortiert.forEach { punkt ->
                val anteilMax = (punkt.anzahl.toFloat() / maxWert).coerceIn(0f, 1f) * animFaktor
                val prozent = (punkt.anzahl * 100) / gesamt
                val balkenFarbe = raumAkzentFarbe(punkt.raum, dunkel)

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "${punkt.raum}: ${punkt.anzahl} erledigt ($prozent Prozent)"
                    }
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                Modifier
                                    .size(9.dp)
                                    .background(balkenFarbe, CircleShape)
                            )
                            Text(
                                text = punkt.raum,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${punkt.anzahl}× · $prozent %",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = anteilMax.coerceAtLeast(0.03f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(balkenFarbe)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Raum-Frische-Score-Übersicht (0–100 %) mit semantischer Farbcodierung (Mint / Sonnen / Koralle).
 */
@Composable
fun RaumFrischeListe(
    raeume: List<RaumFrischePunkt>,
    modifier: Modifier = Modifier,
    titel: String = "Raum-Frische"
) {
    if (raeume.isEmpty()) return

    val dunkel = LocalIsDarkTheme.current
    var gestartet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { gestartet = true }
    val animFaktor by animateFloatAsState(
        targetValue = if (gestartet) 1f else 0f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "raumFrische"
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(titel, style = MaterialTheme.typography.titleSmall)
            raeume.forEach { r ->
                val score = r.scoreProzent.coerceIn(0, 100)
                val farben = frischeFarben(score, dunkel)
                val breite = (score / 100f) * animFaktor

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "${r.raum}: Frische $score Prozent" +
                            if (r.offenAnzahl > 0) ", ${r.offenAnzahl} offen" else ""
                    }
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = r.raum,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (r.offenAnzahl > 0) {
                                Text(
                                    text = "${r.offenAnzahl} offen",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = farben.container,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "$score %",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = farben.inhalt,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        if (score > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction = breite.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(farben.akzent)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 7-Tage-Belastungsprognose in Minuten (Canvas) mit gestrichelter Überlastungsgrenze.
 */
@Composable
fun WochenPrognoseChart(
    tage: List<PrognoseTagPunkt>,
    modifier: Modifier = Modifier,
    titel: String = "7-Tage-Ausblick",
    schwelleMin: Int = 45
) {
    if (tage.isEmpty()) return

    var gestartet by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { gestartet = true }
    val animFaktor by animateFloatAsState(
        targetValue = if (gestartet) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "prognoseBars"
    )

    val gesamtMin = tage.sumOf { it.minuten }
    val maxMin = maxOf(
        tage.maxOfOrNull { it.minuten } ?: 0,
        schwelleMin,
        15
    )
    val ueberlastetTage = tage.count { it.ueberlastet }

    val normalFarbe = MaterialTheme.colorScheme.primary
    val heuteFarbe = MaterialTheme.colorScheme.secondary
    val ueberlastFarbe = MaterialTheme.colorScheme.error
    val leerFarbe = MaterialTheme.colorScheme.surfaceContainerHighest
    val schwelleFarbe = MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
    val linieFarbe = MaterialTheme.colorScheme.outlineVariant

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "$titel: insgesamt $gesamtMin Minuten geplant" +
                    if (ueberlastetTage > 0) ", $ueberlastetTage Tage über $schwelleMin Minuten." else "."
            }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(titel, style = MaterialTheme.typography.titleSmall)
                Text(
                    "~$gesamtMin Min.",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (ueberlastetTage > 0) ueberlastFarbe else MaterialTheme.colorScheme.primary
                )
            }

            if (ueberlastetTage > 0) {
                Text(
                    "$ueberlastetTage Tag(e) über $schwelleMin Min. – Entzerren empfohlen",
                    style = MaterialTheme.typography.bodySmall,
                    color = ueberlastFarbe
                )
            }

            // Minuten-Labels
            Row(Modifier.fillMaxWidth()) {
                tage.forEach { tag ->
                    Text(
                        text = if (tag.minuten > 0) "${tag.minuten}m" else "",
                        style = ChartZahlTextStyle,
                        color = when {
                            tag.ueberlastet -> ueberlastFarbe
                            tag.istHeute -> heuteFarbe
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
            ) {
                val n = tage.size
                val slotBreite = size.width / n
                val balkenBreite = (slotBreite * 0.46f).coerceAtMost(26.dp.toPx())
                val radius = CornerRadius(balkenBreite / 2f, balkenBreite / 2f)
                val bodenY = size.height - 2.dp.toPx()
                val maxHoehe = (bodenY - 6.dp.toPx()).coerceAtLeast(12f)
                val minHoehe = 5.dp.toPx()

                // Gestrichelte Schwellenlinie (z. B. 45 Min.)
                val schwelleY = bodenY - (maxHoehe * (schwelleMin.toFloat() / maxMin))
                drawLine(
                    color = schwelleFarbe,
                    start = Offset(0f, schwelleY),
                    end = Offset(size.width, schwelleY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                // Basislinie
                drawLine(
                    color = linieFarbe,
                    start = Offset(0f, bodenY),
                    end = Offset(size.width, bodenY),
                    strokeWidth = 1.dp.toPx()
                )

                tage.forEachIndexed { idx, tag ->
                    val centerX = slotBreite * idx + slotBreite / 2f
                    val left = centerX - balkenBreite / 2f
                    val ratio = tag.minuten.toFloat() / maxMin
                    val hoehe = if (tag.minuten > 0) {
                        (maxHoehe * ratio * animFaktor).coerceAtLeast(minHoehe)
                    } else {
                        minHoehe
                    }
                    val farbe = when {
                        tag.minuten == 0 -> leerFarbe
                        tag.ueberlastet -> ueberlastFarbe
                        tag.istHeute -> heuteFarbe
                        else -> normalFarbe
                    }
                    drawRoundRect(
                        color = farbe,
                        topLeft = Offset(left, bodenY - hoehe),
                        size = Size(balkenBreite, hoehe),
                        cornerRadius = radius
                    )
                }
            }

            // Tages-Labels
            Row(Modifier.fillMaxWidth()) {
                tage.forEach { tag ->
                    Text(
                        text = tag.tagLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (tag.istHeute) heuteFarbe else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
