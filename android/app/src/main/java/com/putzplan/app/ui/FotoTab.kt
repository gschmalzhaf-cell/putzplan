package com.putzplan.app.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.putzplan.app.R
import com.putzplan.app.logic.DuplikatErkennung
import com.putzplan.app.logic.Konstanten
import com.putzplan.app.ui.theme.LocalIsDarkTheme
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FotoTab(
    vm: PutzplanViewModel,
    onEinstellungenOeffnen: () -> Unit = {}
) {
    val context = LocalContext.current
    val dunkel = LocalIsDarkTheme.current

    val analyse by vm.fotoAnalyse.collectAsStateWithLifecycle()
    val raeume by vm.raeume.collectAsStateWithLifecycle()
    val uebernommen by vm.uebernommeneFotoTitel.collectAsStateWithLifecycle()
    val alleTasks by vm.alleTasks.collectAsStateWithLifecycle()
    val fotos by vm.ausgewaehlteFotos.collectAsStateWithLifecycle()
    val apiKey by vm.apiKey.collectAsStateWithLifecycle()
    val planHinweis by vm.fotoPlanHinweis.collectAsStateWithLifecycle()

    var gewaehlterRaum by rememberSaveable { mutableStateOf("") }
    var aktiveKameraPfad by rememberSaveable { mutableStateOf<String?>(null) }

    // Vollauflösende Kamera via FileProvider + Off-Main-Thread EXIF-Konvertierung
    val kameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { erfolg ->
        val datei = aktiveKameraPfad?.let(::File)
        aktiveKameraPfad = null
        if (erfolg && datei != null) {
            vm.fotoAusKameraDateiHinzufuegen(datei) { ok ->
                if (!ok) {
                    Toast.makeText(
                        context,
                        "Foto konnte nicht verarbeitet werden oder Limit (8) erreicht",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } else {
            datei?.delete()
        }
    }

    // Galerie-Auswahl komplett Off-Main-Thread via BildKonverter
    val galerieLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        val verbleibend = (8 - fotos.size).coerceAtLeast(0)
        if (verbleibend == 0 && uris.isNotEmpty()) {
            Toast.makeText(context, "Limit von 8 Fotos erreicht", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        uris.take(verbleibend).forEach { uri ->
            vm.fotoAusUriHinzufuegen(uri) { ok ->
                if (!ok) {
                    Toast.makeText(
                        context,
                        "Bild nicht lesbar oder Limit (8) erreicht",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(2.dp))

        // Proaktiver Hinweis bei fehlendem Mistral API-Key
        AnimatedVisibility(
            visible = apiKey.isBlank(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Mistral API-Key benötigt",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "Für die Foto-Analyse hinterlege einmalig deinen lokalen Key in den Einstellungen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    FilledTonalButton(onClick = onEinstellungenOeffnen) {
                        Text("Eintragen")
                    }
                }
            }
        }

        // Nano-Banana-3-Illustration im Idle-State ohne Fotos
        AnimatedVisibility(
            visible = fotos.isEmpty() && analyse is FotoAnalyseUi.Idle,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            IllustrativeLeerKarte(
                illustrationRes = R.drawable.illu_foto_scan,
                titel = "Raum per Foto scannen",
                beschreibung = "Nimm bis zu 8 Fotos in voller Auflösung auf. Mistral Vision erkennt Raum, Verschmutzungen und Veränderungen – und schlägt passende Aufgaben vor.",
                contentDescription = "Illustration eines Smartphones beim Scannen eines Zimmers"
            )
        }

        // Zielraum-Chips (optional – Standard: Automatisch)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Zielraum (optional)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "foto-raum-auto") {
                    FilterChip(
                        selected = gewaehlterRaum.isBlank(),
                        onClick = { gewaehlterRaum = "" },
                        label = { Text("Automatisch") }
                    )
                }
                items(raeume, key = { "foto-raum-$it" }) { r ->
                    FilterChip(
                        selected = gewaehlterRaum == r,
                        onClick = { gewaehlterRaum = r },
                        label = { Text(r) }
                    )
                }
            }
        }

        // Kamera- & Galerie-Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val kameraShape = RoundedCornerShape(20.dp)
            Button(
                onClick = {
                    if (fotos.size >= 8) {
                        Toast.makeText(context, "Limit von 8 Fotos erreicht", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    runCatching { vm.erstelleKameraZiel() }.fold(
                        onSuccess = { (uri, file) ->
                            aktiveKameraPfad = file.absolutePath
                            kameraLauncher.launch(uri)
                        },
                        onFailure = {
                            Toast.makeText(context, "Kamera konnte nicht gestartet werden", Toast.LENGTH_SHORT).show()
                        }
                    )
                },
                shape = kameraShape,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .federPress(
                        akzent = MaterialTheme.colorScheme.primary,
                        form = kameraShape,
                        ruheElevation = 4.dp,
                        haptik = true
                    )
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Kamera")
            }
            OutlinedButton(
                onClick = { galerieLauncher.launch("image/*") },
                shape = kameraShape,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .federDruck()
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Galerie (${fotos.size}/8)")
            }
        }

        // Ausgewählte Foto-Thumbnails (mit 48dp barrierefreier Touch-Area zum Entfernen)
        AnimatedVisibility(
            visible = fotos.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${fotos.size} / 8 Fotos ausgewählt",
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(onClick = { vm.fotosLeeren() }) {
                        Text("Alle entfernen")
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fotos.forEachIndexed { index, bytes ->
                        val bmp = remember(bytes) {
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        }
                        Box(
                            modifier = Modifier
                                .size(100.dp)
                                .clip(RoundedCornerShape(18.dp))
                        ) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "Ausgewähltes Foto ${index + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            // 48dp barrierefreie Touch-Area um kompakten visuellen Close-Button
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(48.dp)
                                    .clickable(
                                        role = Role.Button,
                                        onClick = { vm.fotoEntfernen(index) }
                                    )
                                    .semantics {
                                        contentDescription = "Foto ${index + 1} entfernen"
                                    },
                                contentAlignment = Alignment.TopEnd
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(26.dp)
                                        .background(
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                val zielRaum = gewaehlterRaum.ifBlank { "Automatisch" }
                val analyzeShape = RoundedCornerShape(20.dp)
                Button(
                    onClick = { vm.fotoAnalysierenAlle(zielRaum, fotos) },
                    enabled = analyse !is FotoAnalyseUi.Laeuft && apiKey.isNotBlank(),
                    shape = analyzeShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .federPress(
                            akzent = MaterialTheme.colorScheme.primary,
                            form = analyzeShape,
                            ruheElevation = 4.dp,
                            haptik = true
                        )
                ) {
                    Text(
                        if (fotos.size == 1) "Foto mit Mistral Vision analysieren"
                        else "Alle ${fotos.size} Fotos analysieren"
                    )
                }
            }
        }

        // Foto→Plan-Kopplung-Hinweis
        AnimatedVisibility(
            visible = planHinweis != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            planHinweis?.let { hinweis ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = hinweis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Analyse-Zustände
        when (val a = analyse) {
            is FotoAnalyseUi.Laeuft -> {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Analysiere mit Mistral Vision …",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Erkenne Objekte, Verschmutzungen & Veränderungen zum letzten Scan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is FotoAnalyseUi.Fehler -> {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Analyse fehlgeschlagen",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = a.meldung,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        TextButton(onClick = { vm.fotoAnalyseZuruecksetzen() }) {
                            Text("Schließen")
                        }
                    }
                }
            }

            is FotoAnalyseUi.Ergebnis -> {
                val zielRaum = a.raum.ifBlank { a.analyse.raum }.ifBlank { "Sonstiges" }
                val offeneAufgaben = a.analyse.aufgaben.filter { aufg ->
                    aufg.titel !in uebernommen &&
                        !DuplikatErkennung.istDuplikat(aufg.titel, zielRaum, alleTasks)
                }

                // Zusammenfassungs-Karte
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Scan-Ergebnis", style = MaterialTheme.typography.titleMedium)
                            RaumPille(raum = zielRaum, dunkel = dunkel)
                        }

                        if (gewaehlterRaum.isNotBlank() &&
                            a.analyse.raum.isNotBlank() &&
                            !a.analyse.raum.equals(gewaehlterRaum, ignoreCase = true) &&
                            raeume.any { it.equals(gewaehlterRaum, ignoreCase = true) }
                        ) {
                            Text(
                                text = "Mistral hat „${a.analyse.raum}“ erkannt statt „$gewaehlterRaum“.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(onClick = {
                                vm.raumUmbenennen(gewaehlterRaum, a.analyse.raum)
                                gewaehlterRaum = a.analyse.raum
                            }) {
                                Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Raum in „${a.analyse.raum}“ umbenennen")
                            }
                        }

                        if (a.analyse.beobachtungen.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Beobachtungen", style = MaterialTheme.typography.titleSmall)
                                a.analyse.beobachtungen.forEach { b ->
                                    Text(
                                        text = "• $b",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (a.analyse.veraenderungen.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Veränderungen zum letzten Scan", style = MaterialTheme.typography.titleSmall)
                                a.analyse.veraenderungen.forEach { v ->
                                    val label = when (v.typ) {
                                        "hinzugefuegt" -> "Neu"
                                        "entfernt" -> "Weggefallen"
                                        "veraendert" -> "Verändert"
                                        else -> v.typ
                                    }
                                    val farbe = when (v.typ) {
                                        "hinzugefuegt" -> MaterialTheme.colorScheme.primary
                                        "entfernt" -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.tertiary
                                    }
                                    Text(
                                        text = "• [$label] ${v.objekt}" +
                                            if (v.bemerkung.isNotBlank()) " – ${v.bemerkung}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = farbe
                                    )
                                }
                            }
                        }

                        if (a.analyse.aufgaben.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Vorschläge (${a.analyse.aufgaben.size})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                if (offeneAufgaben.size > 1) {
                                    FilledTonalButton(
                                        onClick = { vm.fotoAufgabenAlleUebernehmen(a.analyse.aufgaben, zielRaum) }
                                    ) {
                                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Alle übernehmen (${offeneAufgaben.size})")
                                    }
                                }
                            }
                        }
                    }
                }

                // Einzelne Aufgaben-Vorschläge mit PrioritaetBadge & Fuzzy-Duplikat-Schutz
                a.analyse.aufgaben.forEach { aufgabe ->
                    val bereitsUebernommen = aufgabe.titel in uebernommen
                    val duplikat = remember(aufgabe.titel, zielRaum, alleTasks) {
                        DuplikatErkennung.findeDuplikat(aufgabe.titel, zielRaum, alleTasks)
                    }
                    val gesperrt = bereitsUebernommen || duplikat != null

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = aufgabe.titel,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                PrioritaetBadge(prioritaet = aufgabe.prioritaet, dunkel = dunkel)
                            }
                            Text(
                                text = "${aufgabe.bereich} · ${aufgabe.dauerMin} Min. · ${Konstanten.intervallLabel(aufgabe.intervall)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (aufgabe.hilfsmittel.isNotEmpty()) {
                                Text(
                                    text = "Hilfsmittel: ${aufgabe.hilfsmittel.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (aufgabe.anleitung.isNotBlank()) {
                                Text(
                                    text = aufgabe.anleitung,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            FilledTonalButton(
                                onClick = { vm.fotoAufgabeUebernehmen(aufgabe, zielRaum) },
                                enabled = !gesperrt,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .federDruck(haptik = !gesperrt)
                            ) {
                                Icon(
                                    imageVector = if (gesperrt) Icons.Default.Check else Icons.Default.AddTask,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    when {
                                        bereitsUebernommen -> "Im Plan übernommen"
                                        duplikat != null -> "Ähnlich im Plan („${duplikat.titel}“)"
                                        else -> "In Plan übernehmen"
                                    }
                                )
                            }
                        }
                    }
                }

                // Neuer-Scan-Reset am Ende der Ergebnisse
                OutlinedButton(
                    onClick = {
                        vm.fotosLeeren()
                        vm.fotoAnalyseZuruecksetzen()
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Neuer Scan")
                }
            }

            FotoAnalyseUi.Idle -> {}
        }

        Spacer(Modifier.height(24.dp))
    }
}
