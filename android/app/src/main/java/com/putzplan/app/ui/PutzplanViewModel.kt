package com.putzplan.app.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.putzplan.app.data.BackupManager
import com.putzplan.app.data.ImportModus
import com.putzplan.app.data.PutzplanDatabase
import com.putzplan.app.data.Repository
import com.putzplan.app.data.Stats
import com.putzplan.app.data.Task
import com.putzplan.app.data.UndoSnapshot
import com.putzplan.app.logic.DuplikatErkennung
import com.putzplan.app.logic.Konstanten
import com.putzplan.app.logic.PlanIntelligenz
import com.putzplan.app.logic.PlanPrognose
import com.putzplan.app.logic.SaisonLogik
import com.putzplan.app.logic.VorratsLogik
import com.putzplan.app.net.BildKonverter
import com.putzplan.app.net.FotoAnalyse
import com.putzplan.app.net.FotoAufgabe
import com.putzplan.app.net.FotoPrompt
import com.putzplan.app.net.MistralVisionClient
import com.putzplan.app.notifications.ReminderScheduler
import com.putzplan.app.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

private fun com.putzplan.app.data.PlanZeile.toZeileUi() = PlanUi.PlanZeileUi(
    id = task.id,
    titel = task.titel,
    raum = task.raum,
    intervallKey = task.intervall,
    intervallLabel = Konstanten.intervallLabel(task.intervall),
    dauerMin = task.dauerMin,
    hilfsmittel = task.hilfsmittel.split(',').filter { it.isNotBlank() },
    anleitung = task.anleitung,
    ueberfaellig = ueberfaellig,
    tageBis = tageBis,
    prioritaet = prioritaet,
    erledigtZaehler = task.erledigt,
    durchschnittDauerMin = task.durchschnittDauerMin
)

private fun com.putzplan.app.data.Plan.toUi(): PlanUi {
    val zeilenUi = zeilen.map { it.toZeileUi() }
    val spaeterUi = spaeterZeilen.map { it.toZeileUi() }
    val besuchsUi = PlanIntelligenz.waehleBesuchsAufgaben(
        faellig = zeilenUi,
        spaeter = spaeterUi,
        tageBisOf = { it.tageBis },
        raumOf = { it.raum },
        prioOf = { it.prioritaet }
    )
    return PlanUi(
        zeilen = zeilenUi,
        spaeterZeilen = spaeterUi,
        besuchsZeilen = besuchsUi,
        vorschlaege = vorschlaege.map { v ->
            PlanUi.VorschlagUi(
                taskId = v.taskId,
                titel = v.titel,
                raum = v.raum,
                intervallAktuellLabel = Konstanten.intervallLabel(v.intervallAktuell),
                intervallVorschlagKey = v.intervallVorschlag,
                intervallVorschlagLabel = Konstanten.intervallLabel(v.intervallVorschlag),
                begruendung = v.begruendung,
                erledigtZaehler = v.erledigtZaehler
            )
        },
        gesamtMinutenOffen = gesamtMinutenOffen,
        allesErledigt = allesErledigt,
        lade = false,
        smartRunden = smartRunden,
        ueberfaelligAnzahl = ueberfaelligAnzahl,
        kannEntzerren = kannEntzerren,
        raumFrische = raumFrische,
        wochenPrognose = wochenPrognose
    )
}

private fun com.putzplan.app.data.HistoryEntry.toUi() = HistoryUi(
    id = id,
    titel = titel,
    raum = raum,
    aktion = aktion,
    dauerMin = dauerMin,
    zeitpunkt = zeitpunkt
)

data class SnackbarEvent(
    val id: Long = System.currentTimeMillis(),
    val meldung: String,
    val mitUndo: Boolean = false
)

data class PlanUi(
    val zeilen: List<PlanZeileUi> = emptyList(),
    val spaeterZeilen: List<PlanZeileUi> = emptyList(),
    val vorschlaege: List<VorschlagUi> = emptyList(),
    val gesamtMinutenOffen: Int = 0,
    val allesErledigt: Boolean = true,
    val lade: Boolean = true,
    // 2.7 - Erweiterte Intelligenz-Daten
    val besuchsZeilen: List<PlanZeileUi> = emptyList(),
    val smartRunden: List<PlanIntelligenz.SmartRunde> = emptyList(),
    val ueberfaelligAnzahl: Int = 0,
    val kannEntzerren: Boolean = false,
    val raumFrische: List<PlanPrognose.RaumFrische> = emptyList(),
    val wochenPrognose: List<PlanPrognose.TagesBelastung> = emptyList()
) {
    data class PlanZeileUi(
        val id: String,
        val titel: String,
        val raum: String,
        val intervallKey: String,
        val intervallLabel: String,
        val dauerMin: Int,
        val hilfsmittel: List<String>,
        val anleitung: String,
        val ueberfaellig: Boolean,
        val tageBis: Long,
        val prioritaet: Double,
        val erledigtZaehler: Int,
        val durchschnittDauerMin: Int?
    )

    data class VorschlagUi(
        val taskId: String,
        val titel: String,
        val raum: String,
        val intervallAktuellLabel: String,
        val intervallVorschlagLabel: String,
        val begruendung: String,
        val intervallVorschlagKey: String = "",
        val erledigtZaehler: Int = 0
    )
}

data class HistoryUi(
    val id: Long,
    val titel: String,
    val raum: String,
    val aktion: String,
    val dauerMin: Int?,
    val zeitpunkt: Long
)

sealed class FotoAnalyseUi {
    object Idle : FotoAnalyseUi()
    object Laeuft : FotoAnalyseUi()
    data class Ergebnis(val raum: String, val analyse: FotoAnalyse) : FotoAnalyseUi()
    data class Fehler(val meldung: String) : FotoAnalyseUi()
}

class PutzplanViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private const val PREF_THEME_MODE = "theme_mode"
        private const val PREF_NACHKAUF_SET = "vorrat_nachkaufen"
        private const val PREF_ABLEHNUNG_PREFIX = "iv_abgelehnt_"
    }

    private val db = PutzplanDatabase.get(app)
    private val dao = db.dao()
    private val repo = Repository(dao, db)
    private val prefs = app.getSharedPreferences("putzplan", Context.MODE_PRIVATE)

    val appVersionName: String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull() ?: "2.7.0"

    private val _raumFilter = MutableStateFlow("alle")
    val raumFilter: StateFlow<String> = _raumFilter

    val alleTasks: StateFlow<List<Task>> = repo.tasks
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val raeume: StateFlow<List<String>> = repo.raeume
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 2.7 - Theme-Modus (System / Hell / Dunkel)
    private val _themeMode = MutableStateFlow(ThemeMode.fromKey(prefs.getString(PREF_THEME_MODE, null)))
    val themeMode: StateFlow<ThemeMode> = _themeMode

    // 2.7 - Globaler Snackbar- & Undo-State
    private val _snackbar = MutableStateFlow<SnackbarEvent?>(null)
    val snackbar: StateFlow<SnackbarEvent?> = _snackbar
    private var letzterUndoSnapshot: UndoSnapshot? = null

    private val _apiKey = MutableStateFlow(prefs.getString("mistral_key", "") ?: "")
    val apiKey: StateFlow<String> = _apiKey

    private val _fotoAnalyse = MutableStateFlow<FotoAnalyseUi>(FotoAnalyseUi.Idle)
    val fotoAnalyse: StateFlow<FotoAnalyseUi> = _fotoAnalyse

    // 2.2 - Foto->Plan-Kopplung: Hinweis nach Anwendung auf den Plan
    private val _fotoPlanHinweis = MutableStateFlow<String?>(null)
    val fotoPlanHinweis: StateFlow<String?> = _fotoPlanHinweis

    private val _uebernommeneFotoTitel = MutableStateFlow<Set<String>>(emptySet())
    val uebernommeneFotoTitel: StateFlow<Set<String>> = _uebernommeneFotoTitel

    private val _ausgewaehlteFotos = MutableStateFlow<List<ByteArray>>(emptyList())
    val ausgewaehlteFotos: StateFlow<List<ByteArray>> = _ausgewaehlteFotos

    private val _stats = MutableStateFlow<Stats?>(null)
    val stats: StateFlow<Stats?> = _stats

    // 2.3 / 2.7 - Saison-/Kontext-Modul
    val taskTitel: StateFlow<Set<String>> = alleTasks
        .map { liste -> liste.map { it.titel.trim().lowercase() }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptySet())

    val saisonVorschlaege: StateFlow<List<SaisonLogik.SaisonAufgabe>> = combine(alleTasks, raeume) { tasks, r ->
        SaisonLogik.offeneSaisonVorschlaege(
            monat = LocalDate.now().monthValue,
            vorhandeneTasks = tasks,
            vorhandeneRaeume = r
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // 2.7 - Putzmittel- & Vorrats-Check
    private val _nachkaufSchluessel = MutableStateFlow(
        prefs.getStringSet(PREF_NACHKAUF_SET, emptySet())?.toSet() ?: emptySet()
    )

    val vorrat: StateFlow<List<VorratsLogik.VorratsEintrag>> = combine(alleTasks, _nachkaufSchluessel) { tasks, nachkauf ->
        VorratsLogik.benoetigteHilfsmittel(
            tasks = tasks,
            horizontTage = 7,
            nachkaufSchluessel = nachkauf
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // 2.7 - Smarte Erinnerungen (WorkManager)
    private val _erinnerungAktiv = MutableStateFlow(ReminderScheduler.istAktiv(app))
    val erinnerungAktiv: StateFlow<Boolean> = _erinnerungAktiv

    private val _erinnerungStunde = MutableStateFlow(ReminderScheduler.gespeicherteStunde(app))
    val erinnerungStunde: StateFlow<Int> = _erinnerungStunde

    private val _empfohleneErinnerung = MutableStateFlow(
        PlanPrognose.empfohleneErinnerung(emptyList())
    )
    val empfohleneErinnerung: StateFlow<PlanPrognose.ErinnerungsEmpfehlung> = _empfohleneErinnerung

    private val _besuchModus = MutableStateFlow(false)
    val besuchModus: StateFlow<Boolean> = _besuchModus

    // 2.4 - Report-Funktion (Markdown zur Fehleranalyse)
    private val _report = MutableStateFlow<String?>(null)
    val report: StateFlow<String?> = _report

    @OptIn(ExperimentalCoroutinesApi::class)
    val plan: StateFlow<PlanUi> = _raumFilter
        .flatMapLatest { raum ->
            repo.planFlow(raum).map { p -> p.toUi() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlanUi())

    val history: StateFlow<List<HistoryUi>> = repo.history
        .map { liste -> liste.map { it.toUi() } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        aktualisiereStatsUndEmpfehlung()
    }

    private fun aktualisiereStatsUndEmpfehlung() = viewModelScope.launch {
        _stats.value = repo.stats()
        _empfohleneErinnerung.value = PlanPrognose.empfohleneErinnerung(repo.alleErledigtZeitpunkte())
    }

    private fun zeigeSnackbar(meldung: String, undoSnapshot: UndoSnapshot? = null) {
        letzterUndoSnapshot = undoSnapshot
        _snackbar.value = SnackbarEvent(
            id = System.nanoTime(),
            meldung = meldung,
            mitUndo = undoSnapshot != null
        )
    }

    fun snackbarSchliessen() {
        _snackbar.value = null
    }

    fun undo() = viewModelScope.launch {
        val snapshot = letzterUndoSnapshot ?: return@launch
        letzterUndoSnapshot = null
        _snackbar.value = null
        if (repo.undo(snapshot)) {
            aktualisiereStatsUndEmpfehlung()
            zeigeSnackbar("Rückgängig gemacht")
        }
    }

    fun setzeThemeMode(mode: ThemeMode) {
        prefs.edit().putString(PREF_THEME_MODE, mode.key).apply()
        _themeMode.value = mode
    }

    fun setRaumFilter(raum: String) {
        _raumFilter.value = raum
    }

    fun raumUmbenennen(alt: String, neu: String) = viewModelScope.launch {
        repo.raumUmbenennen(alt, neu)
        if (_raumFilter.value == alt) _raumFilter.value = "alle"
        aktualisiereStatsUndEmpfehlung()
    }

    fun setApiKey(key: String) {
        val k = key.trim()
        prefs.edit().putString("mistral_key", k).apply()
        _apiKey.value = k
    }

    // 2.7 - Vorrats-Check & Einkaufsliste
    fun toggleNachkauf(schluessel: String) {
        val norm = VorratsLogik.normalisiereHilfsmittel(schluessel)
        val aktuell = _nachkaufSchluessel.value
        val neu = if (norm in aktuell) aktuell - norm else aktuell + norm
        prefs.edit().putStringSet(PREF_NACHKAUF_SET, neu).apply()
        _nachkaufSchluessel.value = neu
    }

    fun einkaufslisteText(): String = VorratsLogik.einkaufslisteText(vorrat.value)

    // 2.7 - Smarte Erinnerungen
    fun setzeErinnerung(aktiv: Boolean, stunde: Int = _erinnerungStunde.value) {
        val sicher = stunde.coerceIn(6, 22)
        ReminderScheduler.aktualisiere(getApplication(), aktiv, sicher)
        _erinnerungAktiv.value = aktiv
        _erinnerungStunde.value = sicher
    }

    fun uebernehmeErinnerungsEmpfehlung() {
        val empf = _empfohleneErinnerung.value
        setzeErinnerung(aktiv = true, stunde = empf.stunde)
        zeigeSnackbar("Erinnerung aktiv: täglich um %02d:00 Uhr".format(empf.stunde))
    }

    // 2.7 - Synergie-Knapsack-Helfer für Zeitbudget-Modus
    fun zeitplanFuerBudget(
        budgetMin: Int,
        besuchAktiv: Boolean = _besuchModus.value
    ): PlanIntelligenz.ZeitplanErgebnis<PlanUi.PlanZeileUi> {
        val p = plan.value
        val basis = if (besuchAktiv) p.besuchsZeilen else p.zeilen
        return PlanIntelligenz.zeitplanMitSynergie(
            zeilen = basis,
            budgetMin = budgetMin,
            prioritaet = { it.prioritaet },
            dauer = { it.dauerMin },
            raumOf = { it.raum },
            hilfsmittelOf = { it.hilfsmittel },
            spaeterZeilen = p.spaeterZeilen,
            tageBisOf = { it.tageBis }
        )
    }

    private val _stoppuhr = MutableStateFlow<StoppuhrZustand?>(null)
    val stoppuhr: StateFlow<StoppuhrZustand?> = _stoppuhr

    fun stoppuhrStart(taskId: String) {
        _stoppuhr.value = StoppuhrZustand(taskId = taskId, startzeit = System.currentTimeMillis())
    }

    fun stoppuhrPause(taskId: String) {
        val s = _stoppuhr.value ?: return
        if (s.taskId != taskId || !s.laeuft) return
        _stoppuhr.value = s.copy(
            laeuft = false,
            akkumulierteMs = s.vergangeneMs()
        )
    }

    fun stoppuhrFortsetzen(taskId: String) {
        val s = _stoppuhr.value ?: return
        if (s.taskId != taskId || s.laeuft) return
        _stoppuhr.value = s.copy(laeuft = true, startzeit = System.currentTimeMillis())
    }

    fun stoppuhrStop(taskId: String) {
        val s = _stoppuhr.value?.takeIf { it.taskId == taskId } ?: return
        _stoppuhr.value = null
        val sek = s.vergangeneMs() / 1000
        val minuten = maxOf(1, (sek / 60).toInt())
        erledigt(taskId, minuten)
    }

    fun erledigt(taskId: String, dauerMin: Int?) = viewModelScope.launch {
        if (_stoppuhr.value?.taskId == taskId) _stoppuhr.value = null
        val (abgelehnt, beiErledigt) = leseAblehnung(taskId)
        val snapshot = repo.erledigt(
            taskId = taskId,
            dauerMin = dauerMin,
            abgelehnteIntervalle = abgelehnt,
            abgelehntBeiErledigt = beiErledigt
        )
        aktualisiereStatsUndEmpfehlung()
        snapshot?.let { zeigeSnackbar(it.meldung, it) }
    }

    fun ueberspringen(taskId: String) = viewModelScope.launch {
        if (_stoppuhr.value?.taskId == taskId) _stoppuhr.value = null
        val snapshot = repo.ueberspringen(taskId)
        aktualisiereStatsUndEmpfehlung()
        snapshot?.let { zeigeSnackbar(it.meldung, it) }
    }

    // 2.7 - Urlaubs-Pause & Überfällig-Entzerrung (Avalanche-Breaker)
    fun pausierePlan(tage: Int) = viewModelScope.launch {
        val snapshot = repo.pausierePlan(tage)
        aktualisiereStatsUndEmpfehlung()
        if (snapshot != null) {
            zeigeSnackbar(snapshot.meldung, snapshot)
        } else {
            zeigeSnackbar("Keine Aufgaben zum Pausieren vorhanden")
        }
    }

    fun entzerreUeberfaellige() = viewModelScope.launch {
        val tag = _stats.value?.empfohlenerWochentag
        val snapshot = repo.entzerreUeberfaellige(bevorzugterTag = tag)
        aktualisiereStatsUndEmpfehlung()
        if (snapshot != null) {
            zeigeSnackbar(snapshot.meldung, snapshot)
        } else {
            zeigeSnackbar("Aktuell keine Entzerrung nötig")
        }
    }

    // 2.2 / 2.7 - Adaptive Intervall-Vorschläge (inkl. Ablehnungs-Cooldown)
    fun vorschlagUebernehmen(taskId: String) = uebernehmeIntervallVorschlag(taskId)

    fun uebernehmeIntervallVorschlag(taskId: String) = viewModelScope.launch {
        loescheAblehnung(taskId)
        repo.vorschlagUebernehmen(taskId)
        aktualisiereStatsUndEmpfehlung()
        zeigeSnackbar("Intervall angepasst")
    }

    fun vorschlagAblehnen(taskId: String) = viewModelScope.launch {
        val vorschlag = plan.value.vorschlaege.firstOrNull { it.taskId == taskId }
        if (vorschlag != null && vorschlag.intervallVorschlagKey.isNotBlank()) {
            speichereAblehnung(taskId, vorschlag.intervallVorschlagKey, vorschlag.erledigtZaehler)
        }
        repo.vorschlagAblehnen(taskId)
    }

    fun intervallVorschlagAblehnen(taskId: String, intervall: String, erledigtAnzahl: Int) = viewModelScope.launch {
        if (intervall.isNotBlank()) {
            speichereAblehnung(taskId, intervall, erledigtAnzahl)
        }
        repo.vorschlagAblehnen(taskId)
    }

    private fun speichereAblehnung(taskId: String, intervallKey: String, erledigtAnzahl: Int) {
        prefs.edit().putString("$PREF_ABLEHNUNG_PREFIX$taskId", "$intervallKey|$erledigtAnzahl").apply()
    }

    private fun loescheAblehnung(taskId: String) {
        prefs.edit().remove("$PREF_ABLEHNUNG_PREFIX$taskId").apply()
    }

    private fun leseAblehnung(taskId: String): Pair<Set<String>, Int?> {
        val roh = prefs.getString("$PREF_ABLEHNUNG_PREFIX$taskId", null) ?: return emptySet<String>() to null
        val teile = roh.split('|')
        val key = teile.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return emptySet<String>() to null
        val count = teile.getOrNull(1)?.toIntOrNull()
        return setOf(key) to count
    }

    // 2.3 - Saison-/Kontext-Modul
    fun saisonTaskAnlegen(a: SaisonLogik.SaisonAufgabe) = viewModelScope.launch {
        val ok = repo.neuTask(
            titel = a.titel, raum = a.raum, intervall = a.intervall, dauerMin = a.dauerMin,
            hilfsmittel = a.hilfsmittel, anleitung = a.anleitung, erstelltAus = "saison"
        )
        if (ok) {
            aktualisiereStatsUndEmpfehlung()
            zeigeSnackbar("„${a.titel}“ in ${a.raum} angelegt")
        }
    }

    fun besuchModusUmschalten() {
        _besuchModus.value = !_besuchModus.value
    }

    // 2.4 - Report-Funktion
    fun reportErstellen() = viewModelScope.launch {
        val app = getApplication<Application>()
        val pi = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0)
        }.getOrNull()
        val versionCodeText = pi?.let { PackageInfoCompat.getLongVersionCode(it).toString() } ?: "?"
        _report.value = repo.reportErstellen(
            appVersion = pi?.versionName ?: "?",
            versionCode = versionCodeText,
            androidVersion = "Android " + android.os.Build.VERSION.RELEASE +
                " (SDK " + android.os.Build.VERSION.SDK_INT + ")",
            geraet = android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL,
            apiKeyGesetzt = _apiKey.value.isNotBlank()
        )
    }

    fun reportSchliessen() {
        _report.value = null
    }

    // 2.7 - JSON Backup & Restore über Android SAF
    fun backupDateiname(): String = BackupManager.vorschlagDateiname()

    fun exportiereBackup(uri: Uri) = viewModelScope.launch {
        val app = getApplication<Application>()
        val erfolg = runCatching {
            val payload = BackupManager.exportiereAusDatenbank(db, appVersionName)
            withContext(Dispatchers.IO) {
                app.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                } ?: error("Datei konnte nicht zum Schreiben geöffnet werden.")
            }
        }
        erfolg.fold(
            onSuccess = { zeigeSnackbar("Backup erfolgreich gespeichert") },
            onFailure = { e -> zeigeSnackbar("Backup fehlgeschlagen: ${e.message ?: "Fehler"}") }
        )
    }

    fun importiereBackup(uri: Uri, modus: ImportModus = ImportModus.ZUSAMMENFUEHREN) = viewModelScope.launch {
        val app = getApplication<Application>()
        val rawResult = withContext(Dispatchers.IO) {
            runCatching {
                app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("Backup-Datei konnte nicht gelesen werden.")
            }
        }
        val raw = rawResult.getOrElse { e ->
            zeigeSnackbar("Import fehlgeschlagen: ${e.message ?: "Fehler"}")
            return@launch
        }
        BackupManager.importiereInDatenbank(db, raw, modus).fold(
            onSuccess = { z ->
                aktualisiereStatsUndEmpfehlung()
                val teile = buildList {
                    if (z.tasksNeu > 0) add("${z.tasksNeu} neu")
                    if (z.tasksAktualisiert > 0) add("${z.tasksAktualisiert} aktualisiert")
                    if (z.historyImportiert > 0) add("${z.historyImportiert} Verlauf")
                }
                val detail = if (teile.isEmpty()) "keine neuen Einträge" else teile.joinToString(", ")
                zeigeSnackbar("Backup importiert ($detail)")
            },
            onFailure = { e ->
                zeigeSnackbar("Import fehlgeschlagen: ${e.message ?: "Ungültige Datei"}")
            }
        )
    }

    fun loeschen(taskId: String) = viewModelScope.launch {
        if (_stoppuhr.value?.taskId == taskId) _stoppuhr.value = null
        val snapshot = repo.loeschen(taskId)
        aktualisiereStatsUndEmpfehlung()
        snapshot?.let { zeigeSnackbar(it.meldung, it) }
    }

    fun historyLoeschen(historyId: Long) = viewModelScope.launch {
        repo.historyLoeschen(historyId)
        aktualisiereStatsUndEmpfehlung()
    }

    fun taskBearbeiten(
        taskId: String,
        titel: String,
        raum: String,
        intervall: String,
        dauerMin: Int,
        hilfsmittel: List<String>,
        anleitung: String
    ) = viewModelScope.launch {
        repo.taskBearbeiten(taskId, titel, raum, intervall, dauerMin, hilfsmittel, anleitung)
        aktualisiereStatsUndEmpfehlung()
    }

    fun neuTask(
        titel: String, raum: String, intervall: String, dauerMin: Int,
        hilfsmittel: List<String>, anleitung: String
    ) = viewModelScope.launch {
        repo.neuTask(titel, raum, intervall, dauerMin, hilfsmittel, anleitung, "manuell")
        aktualisiereStatsUndEmpfehlung()
    }

    fun fotoAufgabeUebernehmen(a: FotoAufgabe, raum: String) = viewModelScope.launch {
        val intervall = if (Konstanten.istGueltigesIntervall(a.intervall)) a.intervall else "woechentlich"
        val ok = repo.neuTask(a.titel, raum, intervall, a.dauerMin, a.hilfsmittel, a.anleitung, "foto")
        if (ok) {
            _uebernommeneFotoTitel.value = _uebernommeneFotoTitel.value + a.titel
            aktualisiereStatsUndEmpfehlung()
            zeigeSnackbar("„${a.titel}“ in $raum übernommen")
        }
    }

    fun fotoAufgabenAlleUebernehmen(aufgaben: List<FotoAufgabe>, raum: String) = viewModelScope.launch {
        val bereits = _uebernommeneFotoTitel.value
        val vorhandeneTasks = alleTasks.value
        val neuUebernommen = mutableSetOf<String>()
        for (a in aufgaben) {
            if (a.titel in bereits) continue
            if (DuplikatErkennung.istDuplikat(a.titel, raum, vorhandeneTasks)) continue
            val intervall = if (Konstanten.istGueltigesIntervall(a.intervall)) a.intervall else "woechentlich"
            val ok = repo.neuTask(a.titel, raum, intervall, a.dauerMin, a.hilfsmittel, a.anleitung, "foto")
            if (ok) neuUebernommen += a.titel
        }
        if (neuUebernommen.isNotEmpty()) {
            _uebernommeneFotoTitel.value = bereits + neuUebernommen
            aktualisiereStatsUndEmpfehlung()
            zeigeSnackbar("${neuUebernommen.size} Aufgabe(n) in $raum übernommen")
        }
    }

    // 2.6 / 2.7 — KI-Assistent für Aufgaben-Details inkl. bestehender Nutzerräume
    fun kiAufgabeErgaenzen(
        titel: String,
        raum: String?,
        onErgebnis: (Result<FotoAufgabe>) -> Unit
    ) = viewModelScope.launch {
        val key = _apiKey.value
        if (key.isBlank()) {
            onErgebnis(Result.failure(IllegalStateException("Kein Mistral API-Key gesetzt.")))
            return@launch
        }
        val res = MistralVisionClient(key).ergaenzeAufgabe(
            titel = titel.trim(),
            raum = raum?.trim(),
            vorhandeneRaeume = raeume.value
        )
        onErgebnis(res)
    }

    // 2.7 — Off-Main-Thread Foto-Pipeline via BildKonverter + vollauflösende Kamera
    fun erstelleKameraZiel(): Pair<Uri, File> =
        BildKonverter.erstelleKameraDateiUri(getApplication())

    fun fotoAusKameraDateiHinzufuegen(datei: File, onErgebnis: (Boolean) -> Unit = {}) = viewModelScope.launch {
        if (_ausgewaehlteFotos.value.size >= 8) {
            datei.delete()
            onErgebnis(false)
            return@launch
        }
        val bytes = BildKonverter.verarbeiteDatei(datei, loeschenDanach = true)
        if (bytes != null && _ausgewaehlteFotos.value.size < 8) {
            _ausgewaehlteFotos.value = _ausgewaehlteFotos.value + bytes
            onErgebnis(true)
        } else {
            onErgebnis(false)
        }
    }

    fun fotoAusUriHinzufuegen(uri: Uri, onErgebnis: (Boolean) -> Unit = {}) = viewModelScope.launch {
        if (_ausgewaehlteFotos.value.size >= 8) {
            onErgebnis(false)
            return@launch
        }
        val bytes = BildKonverter.verarbeiteUri(getApplication(), uri)
        if (bytes != null && _ausgewaehlteFotos.value.size < 8) {
            _ausgewaehlteFotos.value = _ausgewaehlteFotos.value + bytes
            onErgebnis(true)
        } else {
            onErgebnis(false)
        }
    }

    fun fotoAusBitmapHinzufuegen(bmp: Bitmap, onErgebnis: (Boolean) -> Unit = {}) = viewModelScope.launch {
        if (_ausgewaehlteFotos.value.size >= 8) {
            onErgebnis(false)
            return@launch
        }
        val bytes = BildKonverter.normalisiereBitmap(bmp)
        if (_ausgewaehlteFotos.value.size < 8) {
            _ausgewaehlteFotos.value = _ausgewaehlteFotos.value + bytes
            onErgebnis(true)
        } else {
            onErgebnis(false)
        }
    }

    // Abwärtskompatible Wrapper für bestehende Aufrufer (Off-Main-Thread)
    fun fotoHinzufuegenBitmap(bmp: Bitmap): Boolean {
        if (_ausgewaehlteFotos.value.size >= 8) return false
        fotoAusBitmapHinzufuegen(bmp)
        return true
    }

    fun fotoHinzufuegen(bytes: ByteArray): Boolean {
        if (_ausgewaehlteFotos.value.size >= 8 || bytes.isEmpty()) return false
        viewModelScope.launch {
            val normalisiert = BildKonverter.normalisiereBildBytes(bytes) ?: return@launch
            if (_ausgewaehlteFotos.value.size < 8) {
                _ausgewaehlteFotos.value = _ausgewaehlteFotos.value + normalisiert
            }
        }
        return true
    }

    fun fotoEntfernen(index: Int) {
        val aktuell = _ausgewaehlteFotos.value
        if (index !in aktuell.indices) return
        _ausgewaehlteFotos.value = aktuell.toMutableList().also { it.removeAt(index) }
    }

    fun fotosLeeren() {
        _ausgewaehlteFotos.value = emptyList()
    }

    fun fotoAnalyseZuruecksetzen() {
        _fotoPlanHinweis.value = null
        _fotoAnalyse.value = FotoAnalyseUi.Idle
        _uebernommeneFotoTitel.value = emptySet()
    }

    fun fotoAnalysieren(raum: String, imageBytes: ByteArray) {
        fotoAnalysierenAlle(raum, listOf(imageBytes))
    }

    fun fotoAnalysierenAlle(raum: String, images: List<ByteArray>) {
        if (images.isEmpty()) return
        _fotoAnalyse.value = FotoAnalyseUi.Laeuft
        viewModelScope.launch {
            if (_apiKey.value.isBlank()) {
                _fotoAnalyse.value = FotoAnalyseUi.Fehler(
                    "Kein Mistral-API-Key gesetzt. In den Einstellungen hinterlegen."
                )
                return@launch
            }
            val dataUrls = images.mapNotNull { runCatching { BildKonverter.zuDataUrl(it) }.getOrNull() }
            if (dataUrls.isEmpty()) {
                _fotoAnalyse.value = FotoAnalyseUi.Fehler(
                    "Keines der ausgewählten Bilder konnte gelesen werden."
                )
                return@launch
            }
            val bekannteRaeume = raeume.value
            val expliziterRaum = raum.trim().takeIf {
                it.isNotEmpty() && !it.equals("Automatisch", ignoreCase = true)
            }
            // Vorherige Erkenntnis nur abrufen, wenn ein konkreter Raum gewählt wurde
            val bisherJson = expliziterRaum?.let { repo.letzteFotoErkenntnis(it)?.analyseJson }
            val bisher = if (bisherJson != null && bisherJson != "ok") {
                runCatching {
                    val a = json.decodeFromString<FotoAnalyse>(bisherJson)
                    buildString {
                        appendLine("Raum: ${a.raum}")
                        a.beobachtungen.forEach { appendLine("- $it") }
                    }
                }.getOrNull()
            } else null

            MistralVisionClient(_apiKey.value).analysiereFotos(
                raum = expliziterRaum ?: "Automatisch",
                imageDataUrls = dataUrls,
                bisherigeObjekte = bisher,
                vorhandeneRaeume = bekannteRaeume
            ).fold(
                onSuccess = { analyse ->
                    val zielRaum = FotoPrompt.loeseZielRaum(analyse.raum, expliziterRaum, bekannteRaeume)
                    repo.fotoErkenntnisSpeichern(
                        zielRaum, "mistral-vision",
                        json.encodeToString(FotoAnalyse.serializer(), analyse)
                    )
                    // 2.7: Selektive Foto→Plan-Kopplung mit real aufgelöstem Zielraum
                    _fotoPlanHinweis.value = repo.fotoAufPlanAnwenden(zielRaum, analyse, bekannteRaeume)
                    aktualisiereStatsUndEmpfehlung()
                    _fotoAnalyse.value = FotoAnalyseUi.Ergebnis(zielRaum, analyse)
                },
                onFailure = { e ->
                    _fotoAnalyse.value = FotoAnalyseUi.Fehler(e.message ?: "Unbekannter Fehler")
                }
            )
        }
    }
}

data class StoppuhrZustand(
    val taskId: String,
    val laeuft: Boolean = true,
    val startzeit: Long = 0L,
    val akkumulierteMs: Long = 0L
) {
    fun vergangeneMs(now: Long = System.currentTimeMillis()): Long =
        akkumulierteMs + if (laeuft) (now - startzeit).coerceAtLeast(0L) else 0L
}
