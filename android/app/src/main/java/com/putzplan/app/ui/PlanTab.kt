package com.putzplan.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putzplan.app.R
import com.putzplan.app.data.ImportModus
import com.putzplan.app.logic.PlanIntelligenz
import com.putzplan.app.notifications.ReminderWorker
import com.putzplan.app.ui.components.TaskKarte
import com.putzplan.app.ui.dialogs.EinstellungenSheet
import com.putzplan.app.ui.dialogs.TaskDetailSheet
import com.putzplan.app.ui.dialogs.TaskFormSheet
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PutzplanApp(vm: PutzplanViewModel = viewModel()) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var zeigeNeuSheet by remember { mutableStateOf(false) }
    var zeigeEinstellungen by remember { mutableStateOf(false) }
    var zeigeReport by remember { mutableStateOf(false) }
    var pendingImportModus by remember { mutableStateOf(ImportModus.ZUSAMMENFUEHREN) }

    val snackbarEvent by vm.snackbar.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val erinnerungAktiv by vm.erinnerungAktiv.collectAsStateWithLifecycle()
    val erinnerungStunde by vm.erinnerungStunde.collectAsStateWithLifecycle()
    val empfohleneErinnerung by vm.empfohleneErinnerung.collectAsStateWithLifecycle()
    val apiKey by vm.apiKey.collectAsStateWithLifecycle()
    val raeume by vm.raeume.collectAsStateWithLifecycle()
    val alleTasks by vm.alleTasks.collectAsStateWithLifecycle()

    var hatNotifRecht by remember {
        mutableStateOf(ReminderWorker.hatBenachrichtigungsRecht(context))
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hatNotifRecht = granted || ReminderWorker.hatBenachrichtigungsRecht(context)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportiereBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importiereBackup(uri, pendingImportModus)
    }

    // Globaler Snackbar-Host inkl. Undo-Aktion
    LaunchedEffect(snackbarEvent?.id) {
        val event = snackbarEvent ?: return@LaunchedEffect
        val ergebnis = snackbarHostState.showSnackbar(
            message = event.meldung,
            actionLabel = if (event.mitUndo) "Rückgängig" else null,
            withDismissAction = true,
            duration = if (event.mitUndo) SnackbarDuration.Long else SnackbarDuration.Short
        )
        if (ergebnis == SnackbarResult.ActionPerformed && event.mitUndo) {
            vm.undo()
        } else {
            vm.snackbarSchliessen()
        }
    }

    val tabTitel = when (tab) {
        0 -> "Wochenplan"
        1 -> "Foto-Scan"
        else -> "Verlauf & Statistik"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = tabTitel,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                actions = {
                    IconButton(onClick = {
                        hatNotifRecht = ReminderWorker.hatBenachrichtigungsRecht(context)
                        zeigeEinstellungen = true
                    }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Einstellungen öffnen"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (tab == 0) {
                val fabShape = RoundedCornerShape(24.dp)
                ExtendedFloatingActionButton(
                    onClick = { zeigeNeuSheet = true },
                    shape = fabShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Neue Aufgabe") },
                    modifier = Modifier.federPress(
                        akzent = MaterialTheme.colorScheme.primary,
                        form = fabShape,
                        ruheElevation = 6.dp,
                        haptik = true
                    )
                )
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                    label = { Text("Planer") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                    label = { Text("Foto") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.History, contentDescription = null) },
                    label = { Text("Verlauf") }
                )
            }
        }
    ) { padding ->
        Crossfade(
            targetState = tab,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            label = "tabWechsel"
        ) { aktuellerTab ->
            when (aktuellerTab) {
                0 -> PlanTab(
                    vm = vm,
                    onNeueAufgabe = { zeigeNeuSheet = true },
                    onZuFotoTab = { tab = 1 }
                )
                1 -> FotoTab(
                    vm = vm,
                    onEinstellungenOeffnen = {
                        hatNotifRecht = ReminderWorker.hatBenachrichtigungsRecht(context)
                        zeigeEinstellungen = true
                    }
                )
                else -> VerlaufTab(vm = vm)
            }
        }
    }

    if (zeigeNeuSheet) {
        TaskFormSheet(
            bestehendeRaeume = raeume,
            vorhandeneTasks = alleTasks,
            bearbeiteZeile = null,
            hatApiKey = apiKey.isNotBlank(),
            onKiErgaenzen = { titel, raum, onErgebnis ->
                vm.kiAufgabeErgaenzen(titel, raum, onErgebnis)
            },
            onDismiss = { zeigeNeuSheet = false },
            onSpeichern = { titel, raum, intervall, dauerMin, hilfsmittel, anleitung ->
                vm.neuTask(titel, raum, intervall, dauerMin, hilfsmittel, anleitung)
            }
        )
    }

    if (zeigeEinstellungen) {
        EinstellungenSheet(
            themeMode = themeMode,
            onThemeModeChange = { vm.setzeThemeMode(it) },
            erinnerungAktiv = erinnerungAktiv,
            erinnerungStunde = erinnerungStunde,
            hatBenachrichtigungsRecht = hatNotifRecht,
            empfohleneErinnerung = empfohleneErinnerung,
            onErinnerungChange = { aktiv, stunde -> vm.setzeErinnerung(aktiv, stunde) },
            onErinnerungsRechtAnfragen = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    hatNotifRecht = true
                }
            },
            onEmpfehlungUebernehmen = { vm.uebernehmeErinnerungsEmpfehlung() },
            onPlanPausieren = { tage ->
                vm.pausierePlan(tage)
                zeigeEinstellungen = false
            },
            onBackupExportieren = {
                exportLauncher.launch(vm.backupDateiname())
            },
            onBackupImportieren = { modus ->
                pendingImportModus = modus
                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            apiKey = apiKey,
            onApiKeySpeichern = {
                vm.setApiKey(it)
                zeigeEinstellungen = false
            },
            onReportOeffnen = {
                zeigeEinstellungen = false
                zeigeReport = true
            },
            appVersion = vm.appVersionName,
            onDismiss = { zeigeEinstellungen = false }
        )
    }

    if (zeigeReport) {
        ReportDialog(vm = vm) { zeigeReport = false }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanTab(
    vm: PutzplanViewModel,
    onNeueAufgabe: () -> Unit = {},
    onZuFotoTab: () -> Unit = {}
) {
    val context = LocalContext.current

    val plan by vm.plan.collectAsStateWithLifecycle()
    val raeume by vm.raeume.collectAsStateWithLifecycle()
    val raumFilter by vm.raumFilter.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val besuch by vm.besuchModus.collectAsStateWithLifecycle()
    val alleTasks by vm.alleTasks.collectAsStateWithLifecycle()
    val saisonTips by vm.saisonVorschlaege.collectAsStateWithLifecycle()
    val vorrat by vm.vorrat.collectAsStateWithLifecycle()
    val stoppuhr by vm.stoppuhr.collectAsStateWithLifecycle()
    val apiKey by vm.apiKey.collectAsStateWithLifecycle()

    // Fokus-Toggles
    var zeigeBudget by remember { mutableStateOf(false) }
    var budgetMin by remember { mutableStateOf<Int?>(null) }
    var nurKurz by remember { mutableStateOf(false) }
    var zeigeVorrat by remember { mutableStateOf(false) }
    var zeigeSaison by remember { mutableStateOf(false) }
    var zeigeSpaeter by remember { mutableStateOf(false) }
    var aufgeklappteRunde by remember { mutableStateOf<String?>(null) }

    // Detail- & Bearbeiten-Sheets
    var detailZeileId by remember { mutableStateOf<String?>(null) }
    var bearbeiteZeile by remember { mutableStateOf<PlanUi.PlanZeileUi?>(null) }

    // Zentraler 1-Sekunden-Ticker für laufende Stoppuhr
    var stoppuhrSekunden by remember { mutableLongStateOf(0L) }
    LaunchedEffect(stoppuhr?.taskId, stoppuhr?.laeuft, stoppuhr?.startzeit, stoppuhr?.akkumulierteMs) {
        val s = stoppuhr
        if (s == null) {
            stoppuhrSekunden = 0L
        } else if (s.laeuft) {
            while (true) {
                stoppuhrSekunden = s.vergangeneMs() / 1000
                delay(1000)
            }
        } else {
            stoppuhrSekunden = s.vergangeneMs() / 1000
        }
    }

    val gruss = remember { PlanIntelligenz.tagesGruss() }
    val istWochenende = remember {
        val dow = LocalDate.now().dayOfWeek
        dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY
    }

    // Echter Besuchs-Modus (nutzt plan.besuchsZeilen inkl. vorgezogener Aufgaben & Besuchsräume)
    val basisZeilen = if (besuch) plan.besuchsZeilen else plan.zeilen
    val sichtbareZeilen = if (nurKurz) basisZeilen.filter { it.dauerMin <= 10 } else basisZeilen

    val nachkaufAnzahl = remember(vorrat) { vorrat.count { it.nachkaufen } }

    val zeitplanErgebnis = remember(budgetMin, besuch, plan.zeilen, plan.besuchsZeilen, plan.spaeterZeilen) {
        budgetMin?.let { b -> vm.zeitplanFuerBudget(b, besuch) }
    }

    val alleZeilenMap = remember(plan.zeilen, plan.spaeterZeilen) {
        (plan.zeilen + plan.spaeterZeilen).associateBy { it.id }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Kompakter Hero mit animiertem Fortschrittsring
        item(key = "hero") {
            val erledigtWoche = stats?.erledigtDieseWoche ?: 0
            val gesamtWoche = erledigtWoche + plan.zeilen.size
            val statusText = when {
                alleTasks.isEmpty() -> "Bereit für deinen ersten Putzplan"
                plan.allesErledigt -> "Alle fälligen Aufgaben geschafft!"
                plan.gesamtMinutenOffen > 0 ->
                    "Noch ${plan.zeilen.size} offen · ca. ${plan.gesamtMinutenOffen} Min."
                else -> "Alles im grünen Bereich"
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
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
                            text = gruss,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f)
                        )
                        Text(
                            text = if (plan.allesErledigt && alleTasks.isNotEmpty())
                                "Alles blitzsauber!"
                            else
                                "Deine Aufgaben heute",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        val streak = stats?.wochenStreak ?: 0
                        if (streak > 0) {
                            val wort = if (streak == 1) "Woche" else "Wochen"
                            Text(
                                text = "\uD83D\uDD25 $streak $wort in Folge aktiv",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    FortschrittsRing(
                        erledigt = erledigtWoche,
                        gesamt = gesamtWoche,
                        allesErledigt = plan.allesErledigt && alleTasks.isNotEmpty()
                    )
                }
            }
        }

        // 2. Raum-Filter-Leiste (nur wenn Räume existieren)
        if (raeume.isNotEmpty()) {
            item(key = "raum-filter") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "raum-alle") {
                        FilterChip(
                            selected = raumFilter == "alle",
                            onClick = { vm.setRaumFilter("alle") },
                            label = { Text("Alle") }
                        )
                    }
                    items(raeume, key = { "raum-$it" }) { r ->
                        FilterChip(
                            selected = raumFilter == r,
                            onClick = { vm.setRaumFilter(r) },
                            label = { Text(r) }
                        )
                    }
                }
            }
        }

        // 3. Gebündelte Fokus-Leiste (Besuch, ≤ 10 Min, Zeitbudget, Vorrat, Saison)
        if (alleTasks.isNotEmpty() || saisonTips.isNotEmpty()) {
            item(key = "fokus-leiste") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "chip-besuch") {
                            FilterChip(
                                selected = besuch,
                                onClick = { vm.besuchModusUmschalten() },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Besuch kommt!") }
                            )
                        }
                        item(key = "chip-kurz") {
                            FilterChip(
                                selected = nurKurz,
                                onClick = { nurKurz = !nurKurz },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("≤ 10 Min.") }
                            )
                        }
                        item(key = "chip-budget") {
                            FilterChip(
                                selected = zeigeBudget || budgetMin != null,
                                onClick = {
                                    if (zeigeBudget && budgetMin == null) {
                                        zeigeBudget = false
                                    } else if (budgetMin != null) {
                                        budgetMin = null
                                        zeigeBudget = false
                                    } else {
                                        zeigeBudget = true
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text(budgetMin?.let { "$it Min.-Plan" } ?: "Zeitbudget")
                                }
                            )
                        }
                        if (vorrat.isNotEmpty()) {
                            item(key = "chip-vorrat") {
                                FilterChip(
                                    selected = zeigeVorrat,
                                    onClick = { zeigeVorrat = !zeigeVorrat },
                                    leadingIcon = {
                                        Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = {
                                        Text(
                                            if (nachkaufAnzahl > 0) "Vorrat ($nachkaufAnzahl)"
                                            else "Vorrat"
                                        )
                                    }
                                )
                            }
                        }
                        item(key = "chip-saison") {
                            FilterChip(
                                selected = zeigeSaison,
                                onClick = { zeigeSaison = !zeigeSaison },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Eco, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text(
                                        if (!zeigeSaison && saisonTips.isNotEmpty())
                                            "Saison (${saisonTips.size})"
                                        else "Saison"
                                    )
                                }
                            )
                        }
                    }

                    // Hinweis bei aktivem Besuchs-Modus
                    AnimatedVisibility(
                        visible = besuch,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Text(
                            text = "Besuchs-Modus aktiv: sichtbare Räume (Flur, Bad, Küche, Wohnen) & die nächsten 3 Tage werden priorisiert.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Zeitbudget-Auswahl & Synergie-Knapsack-Ergebnis
                    AnimatedVisibility(
                        visible = zeigeBudget || budgetMin != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Wie viel Zeit hast du?", style = MaterialTheme.typography.titleSmall)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(5, 10, 20, 30).forEach { min ->
                                        FilterChip(
                                            selected = budgetMin == min,
                                            onClick = { budgetMin = if (budgetMin == min) null else min },
                                            label = { Text("$min Min.") }
                                        )
                                    }
                                }
                                zeitplanErgebnis?.let { erg ->
                                    HorizontalDivider()
                                    if (erg.auswahl.isEmpty()) {
                                        Text(
                                            text = erg.fallbackHinweis ?: "Keine Aufgabe passt in $budgetMin Minuten.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        erg.fallbackAufgabe?.let { fb ->
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "Tipp: ${fb.titel} (${fb.dauerMin} Min., ${fb.raum})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(onClick = { vm.erledigt(fb.id, fb.dauerMin) }) {
                                                    Text("Erledigt")
                                                }
                                            }
                                        }
                                    } else {
                                        erg.synergieHinweis?.let { syn ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Text(
                                                    text = "✨ $syn",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                        erg.auswahl.forEach { z ->
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "• ${z.titel} (${z.dauerMin} Min., ${z.raum})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(
                                                    onClick = { vm.erledigt(z.id, z.dauerMin) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Icon(Icons.Default.TaskAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Erledigt", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                        Text(
                                            text = "Gesamt: ${erg.gesamtMin} Min.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Putzmittel- & Vorrats-Check inkl. Einkaufsliste
                    AnimatedVisibility(
                        visible = zeigeVorrat,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Benötigte Putzmittel (7 Tage)", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Markiere, was nachgekauft werden muss.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (nachkaufAnzahl > 0) {
                                        Row {
                                            IconButton(onClick = {
                                                val text = vm.einkaufslisteText()
                                                if (text.isNotBlank()) {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("Einkaufsliste", text))
                                                    Toast.makeText(context, "Einkaufsliste kopiert", Toast.LENGTH_SHORT).show()
                                                }
                                            }) {
                                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Einkaufsliste kopieren")
                                            }
                                            IconButton(onClick = {
                                                val text = vm.einkaufslisteText()
                                                if (text.isNotBlank()) {
                                                    val send = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, text)
                                                        putExtra(Intent.EXTRA_SUBJECT, "Einkaufsliste Putzmittel")
                                                    }
                                                    context.startActivity(Intent.createChooser(send, "Einkaufsliste teilen"))
                                                }
                                            }) {
                                                Icon(Icons.Outlined.Share, contentDescription = "Einkaufsliste teilen")
                                            }
                                        }
                                    }
                                }
                                vorrat.forEach { eintrag ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Checkbox(
                                            checked = eintrag.nachkaufen,
                                            onCheckedChange = { vm.toggleNachkauf(eintrag.schluessel) }
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = eintrag.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (eintrag.nachkaufen) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${eintrag.anzahlAufgaben}× benötigt (${eintrag.aufgabenTitel.take(2).joinToString(", ")})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (eintrag.nachkaufen) {
                                            Icon(
                                                imageVector = Icons.Outlined.ShoppingCart,
                                                contentDescription = "Nachkaufen markiert",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Saison-Tipps
                    AnimatedVisibility(
                        visible = zeigeSaison,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Saison-Empfehlungen", style = MaterialTheme.typography.titleSmall)
                                if (saisonTips.isEmpty()) {
                                    Text(
                                        "Alle saisonalen Aufgaben sind bereits in deinem Plan.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    saisonTips.forEach { a ->
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(a.titel, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    "${a.hinweis} · ${a.dauerMin} Min. (${a.raum})",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            FilledTonalButton(
                                                onClick = { vm.saisonTaskAnlegen(a) },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Anlegen")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Überfällig-Entzerren-Banner (Avalanche-Breaker)
        if (plan.kannEntzerren) {
            item(key = "entzerren-banner") {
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
                            imageVector = Icons.Outlined.AutoFixHigh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${plan.ueberfaelligAnzahl} Aufgaben überfällig",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Verteile weniger dringende Aufgaben sanft auf die nächsten Tage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        FilledTonalButton(onClick = { vm.entzerreUeberfaellige() }) {
                            Text("Entzerren")
                        }
                    }
                }
            }
        }

        // 5. Adaptive Intervall-Vorschläge (inkl. Cooldown-Ablehnung)
        items(plan.vorschlaege, key = { "vorschlag-${it.taskId}" }) { v ->
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "\uD83E\uDDE0 Intervall-Vorschlag",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = v.begruendung,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.uebernehmeIntervallVorschlag(v.taskId) },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Übernehmen (${v.intervallVorschlagLabel})")
                        }
                        TextButton(
                            onClick = {
                                vm.intervallVorschlagAblehnen(
                                    v.taskId,
                                    v.intervallVorschlagKey,
                                    v.erledigtZaehler
                                )
                            }
                        ) {
                            Text("Behalten")
                        }
                    }
                }
            }
        }

        // 6. Smart-Runden 2.0 (bis zu 3 gerankte Synergie-Runden)
        if (plan.smartRunden.isNotEmpty() && !nurKurz) {
            item(key = "smart-runden") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    plan.smartRunden.forEach { runde ->
                        val rundenTasks = runde.taskIds.mapNotNull { alleZeilenMap[it] }
                        if (rundenTasks.size >= 2) {
                            val offen = aufgeklappteRunde == runde.titel
                            Surface(
                                onClick = { aufgeklappteRunde = if (offen) null else runde.titel },
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = "Smart-Runde: ${runde.titel}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = runde.untertitel +
                                                    if (runde.ersparnisMin > 0) " · spart ~${runde.ersparnisMin} Min." else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (offen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = if (offen) "Einklappen" else "Ausklappen",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    AnimatedVisibility(
                                        visible = offen,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                            rundenTasks.forEach { z ->
                                                val istLookahead = z.id in runde.lookaheadTaskIds
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = "• ${z.titel} (${z.raum}, ${z.dauerMin} Min.)" +
                                                            if (istLookahead) " [Vorgezogen]" else "",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    TextButton(
                                                        onClick = { vm.erledigt(z.id, z.dauerMin) },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                                    ) {
                                                        Icon(Icons.Default.TaskAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Erledigt", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Streak-Meilenstein-Hinweis ("Noch 1 Aufgabe bis ...")
        val naechster = stats?.let { naechsterBadge(it.gesamtErledigt) }
        val kuerzeste = sichtbareZeilen.minByOrNull { it.dauerMin }
        if (naechster != null && kuerzeste != null) {
            item(key = "streak-hinweis") {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(naechster.first, style = MaterialTheme.typography.titleLarge)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Noch 1 Aufgabe bis „${naechster.second}“!",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Schnellster Weg: ${kuerzeste.titel} (${kuerzeste.dauerMin} Min., ${kuerzeste.raum})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        // 8. Wochenend-Tipp (kompakt, nur am Wochenende & wenn größere Aufgaben anstehen)
        val grosse = sichtbareZeilen.filter { it.dauerMin >= 20 }.sortedByDescending { it.dauerMin }.take(2)
        if (istWochenende && grosse.isNotEmpty() && !nurKurz) {
            item(key = "wochenende-hinweis") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Wochenend-Fokus – gut für größere Aufgaben",
                            style = MaterialTheme.typography.titleSmall
                        )
                        grosse.forEach { g ->
                            Text(
                                text = "• ${g.titel} (${g.dauerMin} Min., ${g.raum})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 9. Empty States (inkl. Nano-Banana-3-Illustrationen & Fix für ≤ 10 Min.-Filter!)
        if (sichtbareZeilen.isEmpty() && !plan.lade) {
            item(key = "empty-state") {
                when {
                    alleTasks.isEmpty() -> {
                        IllustrativeLeerKarte(
                            illustrationRes = R.drawable.illu_willkommen_leer,
                            titel = "Willkommen im Putzplan",
                            beschreibung = "Starte ganz entspannt: Lege deine erste Aufgabe mit dem Smart-Assistenten an oder scanne einfach einen Raum per Kamera.",
                            contentDescription = "Illustration eines aufgeräumten Zimmers mit Checkliste"
                        ) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onNeueAufgabe,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Aufgabe")
                                }
                                OutlinedButton(
                                    onClick = onZuFotoTab,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Foto-Scan")
                                }
                            }
                        }
                    }
                    nurKurz && basisZeilen.isNotEmpty() -> {
                        IllustrativeLeerKarte(
                            illustrationRes = null,
                            titel = "Keine Aufgabe ≤ 10 Min. offen",
                            beschreibung = "Aktuell dauern alle ${basisZeilen.size} offenen Aufgaben etwas länger als 10 Minuten."
                        ) {
                            FilledTonalButton(onClick = { nurKurz = false }) {
                                Text("Filter zurücksetzen")
                            }
                        }
                    }
                    plan.allesErledigt -> {
                        IllustrativeLeerKarte(
                            illustrationRes = R.drawable.illu_alles_erledigt,
                            titel = "Heute alles erledigt!",
                            beschreibung = if (plan.spaeterZeilen.isNotEmpty())
                                "Genieß dein sauberes Zuhause. Unten kannst du geplante Aufgaben für die nächsten Tage einsehen."
                            else
                                "Alle Aufgaben sind auf dem neuesten Stand – genieß deine freie Zeit!",
                            contentDescription = "Illustration eines sonnendurchfluteten, blitzsauberen Zimmers"
                        )
                    }
                    else -> {
                        IllustrativeLeerKarte(
                            illustrationRes = null,
                            titel = "Nichts fällig in „$raumFilter“",
                            beschreibung = "In diesem Raum steht heute nichts an."
                        ) {
                            FilledTonalButton(onClick = { vm.setRaumFilter("alle") }) {
                                Text("Alle Räume anzeigen")
                            }
                        }
                    }
                }
            }
        }

        // 10. Fällige Aufgaben (entschlackte 2-Ebenen-TaskKarte + animateItem)
        items(sichtbareZeilen, key = { it.id }) { z ->
            val zustand = stoppuhr?.takeIf { it.taskId == z.id }
            TaskKarte(
                zeile = z,
                laeuft = zustand?.laeuft == true,
                pausiert = zustand != null && !zustand.laeuft,
                sekunden = if (zustand != null) stoppuhrSekunden else 0L,
                imBesuchModus = besuch,
                onErledigt = { vm.erledigt(z.id, z.dauerMin) },
                onStartPause = {
                    when {
                        zustand == null -> vm.stoppuhrStart(z.id)
                        zustand.laeuft -> vm.stoppuhrPause(z.id)
                        else -> vm.stoppuhrFortsetzen(z.id)
                    }
                },
                onStop = { vm.stoppuhrStop(z.id) },
                onDetails = { detailZeileId = z.id },
                onSpaeter = { vm.ueberspringen(z.id) },
                onBearbeiten = { bearbeiteZeile = z },
                onLoeschen = { vm.loeschen(z.id) },
                modifier = Modifier.animateItem()
            )
        }

        // 11. Aufklappbarer Bereich für später fällige Aufgaben
        if (plan.spaeterZeilen.isNotEmpty()) {
            item(key = "spaeter-header") {
                Surface(
                    onClick = { zeigeSpaeter = !zeigeSpaeter },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Später fällig (${plan.spaeterZeilen.size})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Bereits erledigte & kommende Aufgaben im Überblick",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (zeigeSpaeter) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (zeigeSpaeter) "Einklappen" else "Ausklappen"
                        )
                    }
                }
            }
            if (zeigeSpaeter) {
                items(plan.spaeterZeilen, key = { "spaeter-${it.id}" }) { z ->
                    val zustand = stoppuhr?.takeIf { it.taskId == z.id }
                    TaskKarte(
                        zeile = z,
                        laeuft = zustand?.laeuft == true,
                        pausiert = zustand != null && !zustand.laeuft,
                        sekunden = if (zustand != null) stoppuhrSekunden else 0L,
                        imBesuchModus = besuch,
                        onErledigt = { vm.erledigt(z.id, z.dauerMin) },
                        onStartPause = {
                            when {
                                zustand == null -> vm.stoppuhrStart(z.id)
                                zustand.laeuft -> vm.stoppuhrPause(z.id)
                                else -> vm.stoppuhrFortsetzen(z.id)
                            }
                        },
                        onStop = { vm.stoppuhrStop(z.id) },
                        onDetails = { detailZeileId = z.id },
                        onSpaeter = { vm.ueberspringen(z.id) },
                        onBearbeiten = { bearbeiteZeile = z },
                        onLoeschen = { vm.loeschen(z.id) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }

    // Aufgaben-Detail-Sheet
    val aktuelleDetailZeile = detailZeileId?.let { alleZeilenMap[it] }
    if (aktuelleDetailZeile != null) {
        val zustand = stoppuhr?.takeIf { it.taskId == aktuelleDetailZeile.id }
        TaskDetailSheet(
            zeile = aktuelleDetailZeile,
            laeuft = zustand?.laeuft == true,
            pausiert = zustand != null && !zustand.laeuft,
            sekunden = if (zustand != null) stoppuhrSekunden else 0L,
            onDismiss = { detailZeileId = null },
            onErledigt = { dauer -> vm.erledigt(aktuelleDetailZeile.id, dauer) },
            onStartPause = {
                when {
                    zustand == null -> vm.stoppuhrStart(aktuelleDetailZeile.id)
                    zustand.laeuft -> vm.stoppuhrPause(aktuelleDetailZeile.id)
                    else -> vm.stoppuhrFortsetzen(aktuelleDetailZeile.id)
                }
            },
            onStop = { vm.stoppuhrStop(aktuelleDetailZeile.id) },
            onSpaeter = { vm.ueberspringen(aktuelleDetailZeile.id) },
            onBearbeiten = { bearbeiteZeile = aktuelleDetailZeile },
            onLoeschen = { vm.loeschen(aktuelleDetailZeile.id) }
        )
    }

    // Bearbeiten-Sheet
    bearbeiteZeile?.let { z ->
        TaskFormSheet(
            bestehendeRaeume = raeume,
            vorhandeneTasks = alleTasks,
            bearbeiteZeile = z,
            hatApiKey = apiKey.isNotBlank(),
            onKiErgaenzen = { titel, raum, onErgebnis ->
                vm.kiAufgabeErgaenzen(titel, raum, onErgebnis)
            },
            onDismiss = { bearbeiteZeile = null },
            onSpeichern = { titel, raum, intervall, dauerMin, hilfsmittel, anleitung ->
                vm.taskBearbeiten(z.id, titel, raum, intervall, dauerMin, hilfsmittel, anleitung)
            }
        )
    }
}

/**
 * 2.4 - Report-Funktion: zeigt den generierten Markdown-Report an,
 * zum Kopieren in die Zwischenablage oder Teilen über Android-Share.
 */
@Composable
fun ReportDialog(vm: PutzplanViewModel, onDismiss: () -> Unit) {
    val report by vm.report.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.reportErstellen() }
    AlertDialog(
        onDismissRequest = { vm.reportSchliessen(); onDismiss() },
        title = { Text("Diagnose-Report") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    report ?: "Report wird erstellt …",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(
                    ClipData.newPlainText("Putzplan Report", report ?: "")
                )
                Toast.makeText(context, "Report in Zwischenablage kopiert", Toast.LENGTH_SHORT).show()
            }) { Text("Kopieren") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, report ?: "")
                        putExtra(Intent.EXTRA_SUBJECT, "Putzplan Report")
                    }
                    context.startActivity(Intent.createChooser(send, "Report teilen"))
                }) { Text("Teilen") }
                TextButton(onClick = { vm.reportSchliessen(); onDismiss() }) { Text("Schließen") }
            }
        }
    )
}
