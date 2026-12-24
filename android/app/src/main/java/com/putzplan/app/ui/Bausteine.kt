package com.putzplan.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.putzplan.app.ui.theme.Aqua
import com.putzplan.app.ui.theme.LocalIsDarkTheme
import com.putzplan.app.ui.theme.Midnight
import com.putzplan.app.ui.theme.onRaumFarbe
import com.putzplan.app.ui.theme.prioritaetFarben
import com.putzplan.app.ui.theme.raumAkzentFarbe
import com.putzplan.app.ui.theme.raumFarbe

/**
 * Kompakte, barrierefreie Raum-Pille ohne überschüssige Chip-Touch-Ränder.
 * Nutzt WCAG-AA-geprüfte Kontraste im Hell- und Dunkelmodus.
 */
@Composable
fun RaumPille(
    raum: String,
    modifier: Modifier = Modifier,
    dunkel: Boolean = LocalIsDarkTheme.current,
    kompakt: Boolean = false
) {
    val farbe = raumFarbe(raum, dunkel)
    val textFarbe = onRaumFarbe(raum, dunkel)
    val akzent = raumAkzentFarbe(raum, dunkel)
    Surface(
        color = farbe,
        shape = RoundedCornerShape(50),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Raum $raum"
        }
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (kompakt) 9.dp else 11.dp,
                vertical = if (kompakt) 3.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!dunkel) {
                Box(
                    Modifier
                        .size(7.dp)
                        .background(akzent, CircleShape)
                )
            }
            Text(
                text = raum,
                style = if (kompakt) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = textFarbe,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Abwärtskompatibler Alias auf [RaumPille]. */
@Composable
fun Raumbadge(
    raum: String,
    modifier: Modifier = Modifier,
    dunkel: Boolean = LocalIsDarkTheme.current
) {
    RaumPille(raum = raum, modifier = modifier, dunkel = dunkel)
}

/**
 * Animierter Wochenfortschritts-Balken mit Tabular-Numerals und barrierefreier Beschreibung.
 */
@Composable
fun FortschrittsBalken(
    erledigtWoche: Int,
    offenAufgaben: Int,
    offenMinuten: Int,
    allesErledigt: Boolean,
    modifier: Modifier = Modifier
) {
    val gesamt = erledigtWoche + offenAufgaben
    val zielRatio = when {
        allesErledigt -> 1f
        gesamt == 0 -> 0f
        else -> (erledigtWoche.toFloat() / gesamt).coerceIn(0f, 1f)
    }
    val animRatio by animateFloatAsState(
        targetValue = zielRatio,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "fortschrittBalken"
    )
    val emoji = when {
        allesErledigt -> "🎉"
        gesamt == 0 -> "✨"
        zielRatio >= 0.7f -> "😄"
        zielRatio >= 0.3f -> "😺"
        else -> "💪"
    }
    val text = when {
        allesErledigt -> "Alle fälligen Aufgaben erledigt!"
        gesamt == 0 -> "Noch keine Aufgaben offen – leg los!"
        offenMinuten > 0 -> "Noch $offenAufgaben offen (~$offenMinuten Min.) – weiter so!"
        else -> "Alles im grünen Bereich!"
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Wochenfortschritt: ${(zielRatio * 100).toInt()} Prozent, " +
                    "$erledigtWoche von $gesamt Aufgaben erledigt."
            }
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Wochenfortschritt",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "$erledigtWoche / $gesamt Aufgaben",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    "${(zielRatio * 100).toInt()} %",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { animRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
            Text(
                "$text $emoji",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Animierter Canvas-Fortschrittsring für kompakte Hero-Header (Wochenplan & Verlauf).
 */
@Composable
fun FortschrittsRing(
    erledigt: Int,
    gesamt: Int,
    allesErledigt: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 82.dp,
    strokeWidth: Dp = 9.dp
) {
    val zielRatio = when {
        allesErledigt -> 1f
        gesamt <= 0 -> 0f
        else -> (erledigt.toFloat() / gesamt).coerceIn(0f, 1f)
    }
    val animRatio by animateFloatAsState(
        targetValue = zielRatio,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "fortschrittRing"
    )
    val prozent = (zielRatio * 100).toInt()
    val trackFarbe = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f)
    val startFarbe = MaterialTheme.colorScheme.primary
    val endFarbe = Aqua

    Box(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = "Wochenfortschritt $prozent Prozent, $erledigt von $gesamt erledigt"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackFarbe,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animRatio > 0.005f) {
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(startFarbe, endFarbe),
                        start = Offset.Zero,
                        end = Offset(this.size.width, this.size.height)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animRatio,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$prozent%",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "$erledigt/$gesamt",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
            )
        }
    }
}

/** Meilenstein-Eintrag für die Erfolgs-Badge-Ansicht inkl. Fortschritt. */
data class BadgeMeilenstein(
    val schwelle: Int,
    val emoji: String,
    val name: String,
    val freigeschaltet: Boolean,
    val fortschritt: Float
)

private val BADGE_DEFINITIONEN = listOf(
    Triple(1, "\uD83C\uDF31", "Erster Putz"),
    Triple(7, "\u26A1", "Blitz-Woche"),
    Triple(14, "\uD83E\uDDFD", "Fenster-Profi"),
    Triple(30, "\uD83C\uDFC6", "Monats-Champion"),
    Triple(100, "\uD83D\uDC51", "Putz-Legende")
)

/** Liefert alle 5 Erfolgs-Meilensteine inkl. Freischalt-Status und Fortschritt (0..1). */
fun alleBadgeMeilensteine(gesamtErledigt: Int): List<BadgeMeilenstein> =
    BADGE_DEFINITIONEN.map { (schwelle, emoji, name) ->
        BadgeMeilenstein(
            schwelle = schwelle,
            emoji = emoji,
            name = name,
            freigeschaltet = gesamtErledigt >= schwelle,
            fortschritt = (gesamtErledigt.toFloat() / schwelle).coerceIn(0f, 1f)
        )
    }

/**
 * 2.3 - Streak-Intelligenz: Badge, der mit genau einer weiteren Aufgabe
 * erreicht wird (für die "Noch 1 Aufgabe bis ..."-Hinweiskarte).
 */
fun naechsterBadge(gesamtErledigt: Int): Pair<String, String>? {
    val treffer = BADGE_DEFINITIONEN.firstOrNull { it.first == gesamtErledigt + 1 }
    return treffer?.let { "\uD83C\uDFC1" to it.third }
}

fun streakBadges(gesamtErledigt: Int): List<Pair<String, String>> =
    BADGE_DEFINITIONEN
        .filter { gesamtErledigt >= it.first }
        .map { it.second to it.third }

/** Kompakte Dringlichkeits-Pille (ersetzt deaktivierten SuggestionChip). */
@Composable
fun DringlichkeitBadge(
    text: String,
    modifier: Modifier = Modifier,
    kritisch: Boolean = true
) {
    val container = if (kritisch) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.tertiaryContainer
    val content = if (kritisch) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onTertiaryContainer

    Surface(
        color = container,
        shape = RoundedCornerShape(50),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = text
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** Farbcodierte Prioritäts-Pille (Hoch / Mittel / Niedrig) z. B. für Foto-Analyse-Ergebnisse. */
@Composable
fun PrioritaetBadge(
    prioritaet: Double,
    modifier: Modifier = Modifier,
    dunkel: Boolean = LocalIsDarkTheme.current
) {
    val farben = prioritaetFarben(prioritaet, dunkel)
    val label = when {
        prioritaet >= 0.7 -> "Hoch"
        prioritaet >= 0.4 -> "Mittel"
        else -> "Niedrig"
    }
    Surface(
        color = farben.container,
        shape = RoundedCornerShape(50),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Priorität $label"
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(farben.akzent, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = farben.inhalt,
                maxLines = 1
            )
        }
    }
}

/**
 * Zentrierte KPI-Kachel mit Tabular-Numerals (behebt Linksbündigkeit in VerlaufTab-Cards).
 */
@Composable
fun StatKachel(
    wert: String,
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$label: $wert"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.height(2.dp))
        }
        Text(
            text = wert,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Harmonische Empty-State- & Erfolgs-Karte für Nano-Banana-3-Illustrationen (`drawable-nodpi`).
 * Passt Helligkeit/Rahmen im Dark Mode per dezentem Scrim an Midnight an.
 */
@Composable
fun IllustrativeLeerKarte(
    @DrawableRes illustrationRes: Int?,
    titel: String,
    beschreibung: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    aktionen: @Composable ColumnScope.() -> Unit = {}
) {
    val dunkel = LocalIsDarkTheme.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (illustrationRes != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 2f)
                        .clip(RoundedCornerShape(20.dp))
                ) {
                    Image(
                        painter = painterResource(id = illustrationRes),
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (dunkel) {
                        // Sanfte Abdunklung, damit helle Soft-Mint-Illustrationen im Midnight-Theme nicht blenden
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Midnight.copy(alpha = 0.20f))
                        )
                    }
                }
            }
            Text(
                text = titel,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = beschreibung,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            aktionen()
        }
    }
}
