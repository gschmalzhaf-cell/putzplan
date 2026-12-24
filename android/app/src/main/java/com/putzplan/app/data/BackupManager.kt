package com.putzplan.app.data

import androidx.room.withTransaction
import com.putzplan.app.logic.Konstanten
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Serializable
data class BackupTask(
    val id: String,
    val titel: String,
    val raum: String = "Sonstiges",
    val intervall: String = "woechentlich",
    val dauerMin: Int = 15,
    val hilfsmittel: String = "",
    val anleitung: String = "",
    val erstelltAm: Long = 0L,
    val erstelltAus: String = "manuell",
    val erledigt: Int = 0,
    val uebersprungen: Int = 0,
    val letzteDauerMin: Int? = null,
    val durchschnittDauerMin: Int? = null,
    val letzterAbschluss: Long? = null,
    val naechstesFaellig: Long = 0L,
    val intervallVorschlag: String? = null,
    val vorschlagBegruendung: String? = null
)

@Serializable
data class BackupHistoryEntry(
    val taskId: String,
    val titel: String,
    val raum: String = "Sonstiges",
    val aktion: String,
    val dauerMin: Int? = null,
    val zeitpunkt: Long
)

@Serializable
data class BackupFotoErkenntnis(
    val raum: String,
    val model: String = "mistral-vision",
    val zeitpunkt: Long,
    val analyseJson: String
)

@Serializable
data class BackupPayload(
    val schemaVersion: Int = BackupManager.CURRENT_SCHEMA_VERSION,
    val exportiertAm: Long = 0L,
    val appVersion: String = "",
    val tasks: List<BackupTask> = emptyList(),
    val history: List<BackupHistoryEntry> = emptyList(),
    val fotoErkenntnisse: List<BackupFotoErkenntnis> = emptyList()
)

enum class ImportModus {
    ZUSAMMENFUEHREN,
    ERSETZEN
}

data class ImportZusammenfassung(
    val tasksNeu: Int,
    val tasksAktualisiert: Int,
    val historyImportiert: Int,
    val fotosImportiert: Int
)

/**
 * Lokaler JSON-Backup- & Restore-Manager für Android Storage Access Framework (SAF).
 * Exportiert ausschließlich Plan-, Verlaufs- und Scan-Daten — niemals API-Keys oder Zugangsdaten.
 */
object BackupManager {

    const val CURRENT_SCHEMA_VERSION = 1

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val dateiDatumFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun vorschlagDateiname(zeitpunktMs: Long = System.currentTimeMillis()): String {
        val datum = Instant.ofEpochMilli(zeitpunktMs)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(dateiDatumFormat)
        return "putzplan-backup-$datum.json"
    }

    fun encodeBackup(
        tasks: List<Task>,
        history: List<HistoryEntry>,
        fotoErkenntnisse: List<FotoErkenntnis> = emptyList(),
        appVersion: String = "",
        exportiertAm: Long = System.currentTimeMillis()
    ): String {
        val payload = BackupPayload(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            exportiertAm = exportiertAm,
            appVersion = appVersion,
            tasks = tasks.map { it.toBackup() },
            history = history.map { it.toBackup() },
            fotoErkenntnisse = fotoErkenntnisse.map { it.toBackup() }
        )
        return json.encodeToString(BackupPayload.serializer(), payload)
    }

    fun decodeBackup(rawJson: String): Result<BackupPayload> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Backup-Datei ist leer." }
        val payload = json.decodeFromString(BackupPayload.serializer(), trimmed)
        require(payload.schemaVersion in 1..CURRENT_SCHEMA_VERSION) {
            "Nicht unterstützte Backup-Version (${payload.schemaVersion}). Bitte App aktualisieren."
        }
        val bereinigteTasks = payload.tasks
            .filter { it.id.isNotBlank() && it.titel.isNotBlank() }
            .distinctBy { it.id }
            .map { t ->
                val gueltigesIntervall = if (Konstanten.istGueltigesIntervall(t.intervall)) {
                    t.intervall
                } else {
                    "woechentlich"
                }
                val gueltigerVorschlag = t.intervallVorschlag?.takeIf {
                    Konstanten.istGueltigesIntervall(it) && it != gueltigesIntervall
                }
                t.copy(
                    id = t.id.trim(),
                    titel = t.titel.trim(),
                    raum = t.raum.trim().ifBlank { "Sonstiges" },
                    intervall = gueltigesIntervall,
                    dauerMin = t.dauerMin.coerceAtLeast(1),
                    erledigt = t.erledigt.coerceAtLeast(0),
                    uebersprungen = t.uebersprungen.coerceAtLeast(0),
                    intervallVorschlag = gueltigerVorschlag,
                    vorschlagBegruendung = if (gueltigerVorschlag != null) t.vorschlagBegruendung else null
                )
            }
        val bereinigteHistory = payload.history
            .filter { it.titel.isNotBlank() && it.aktion.isNotBlank() && it.zeitpunkt > 0L }
            .map { h ->
                h.copy(
                    taskId = h.taskId.trim(),
                    titel = h.titel.trim(),
                    raum = h.raum.trim().ifBlank { "Sonstiges" },
                    aktion = h.aktion.trim(),
                    dauerMin = h.dauerMin?.takeIf { it > 0 }
                )
            }
        val bereinigteFotos = payload.fotoErkenntnisse
            .filter { it.raum.isNotBlank() && it.analyseJson.isNotBlank() && it.zeitpunkt > 0L }
            .map { f ->
                f.copy(
                    raum = f.raum.trim(),
                    model = f.model.trim().ifBlank { "mistral-vision" }
                )
            }
        payload.copy(
            tasks = bereinigteTasks,
            history = bereinigteHistory,
            fotoErkenntnisse = bereinigteFotos
        )
    }

    fun toEntities(payload: BackupPayload): Triple<List<Task>, List<HistoryEntry>, List<FotoErkenntnis>> {
        val tasks = payload.tasks.map { it.toEntity() }
        val history = payload.history.map { it.toEntity() }
        val fotos = payload.fotoErkenntnisse.map { it.toEntity() }
        return Triple(tasks, history, fotos)
    }

    suspend fun exportiereAusDatenbank(
        db: PutzplanDatabase,
        appVersion: String = ""
    ): String = withContext(Dispatchers.IO) {
        val dao = db.dao()
        val tasks = dao.tasksSnapshot()
        val history = dao.historySnapshot(limit = 5000)
        val raeume = tasks.map { it.raum }.distinct()
        val fotos = raeume.mapNotNull { dao.letzteFotoErkenntnis(it) }
        encodeBackup(
            tasks = tasks,
            history = history,
            fotoErkenntnisse = fotos,
            appVersion = appVersion
        )
    }

    suspend fun importiereInDatenbank(
        db: PutzplanDatabase,
        rawJson: String,
        modus: ImportModus = ImportModus.ZUSAMMENFUEHREN
    ): Result<ImportZusammenfassung> = withContext(Dispatchers.IO) {
        decodeBackup(rawJson).mapCatching { payload ->
            val (tasks, history, fotos) = toEntities(payload)
            val dao = db.dao()
            var neu = 0
            var aktualisiert = 0
            var historyImportiert = 0
            var fotosImportiert = 0

            db.withTransaction {
                if (modus == ImportModus.ERSETZEN) {
                    val bestehendeTasks = dao.tasksSnapshot()
                    for (t in bestehendeTasks) {
                        dao.deleteTask(t.id)
                    }
                    val bestehendeHistory = dao.historySnapshot(limit = 10000)
                    for (h in bestehendeHistory) {
                        dao.deleteHistoryById(h.id)
                    }
                }

                val existierendeIds = dao.tasksSnapshot().mapTo(mutableSetOf()) { it.id }
                for (task in tasks) {
                    if (task.id in existierendeIds) {
                        dao.updateTask(task)
                        aktualisiert++
                    } else {
                        dao.insertTask(task)
                        existierendeIds += task.id
                        neu++
                    }
                }

                val bekannteHistory = dao.historySnapshot(limit = 10000)
                    .mapTo(mutableSetOf()) { Triple(it.taskId, it.aktion, it.zeitpunkt) }
                for (entry in history) {
                    val key = Triple(entry.taskId, entry.aktion, entry.zeitpunkt)
                    if (key !in bekannteHistory) {
                        dao.insertHistory(entry)
                        bekannteHistory += key
                        historyImportiert++
                    }
                }

                for (foto in fotos) {
                    val letzte = dao.letzteFotoErkenntnis(foto.raum)
                    if (letzte == null || letzte.zeitpunkt != foto.zeitpunkt) {
                        dao.insertFotoErkenntnis(foto)
                        fotosImportiert++
                    }
                }
            }

            ImportZusammenfassung(
                tasksNeu = neu,
                tasksAktualisiert = aktualisiert,
                historyImportiert = historyImportiert,
                fotosImportiert = fotosImportiert
            )
        }
    }

    private fun Task.toBackup() = BackupTask(
        id = id,
        titel = titel,
        raum = raum,
        intervall = intervall,
        dauerMin = dauerMin,
        hilfsmittel = hilfsmittel,
        anleitung = anleitung,
        erstelltAm = erstelltAm,
        erstelltAus = erstelltAus,
        erledigt = erledigt,
        uebersprungen = uebersprungen,
        letzteDauerMin = letzteDauerMin,
        durchschnittDauerMin = durchschnittDauerMin,
        letzterAbschluss = letzterAbschluss,
        naechstesFaellig = naechstesFaellig,
        intervallVorschlag = intervallVorschlag,
        vorschlagBegruendung = vorschlagBegruendung
    )

    private fun BackupTask.toEntity() = Task(
        id = id,
        titel = titel,
        raum = raum,
        intervall = intervall,
        dauerMin = dauerMin,
        hilfsmittel = hilfsmittel,
        anleitung = anleitung,
        erstelltAm = erstelltAm,
        erstelltAus = erstelltAus,
        erledigt = erledigt,
        uebersprungen = uebersprungen,
        letzteDauerMin = letzteDauerMin,
        durchschnittDauerMin = durchschnittDauerMin,
        letzterAbschluss = letzterAbschluss,
        naechstesFaellig = naechstesFaellig,
        intervallVorschlag = intervallVorschlag,
        vorschlagBegruendung = vorschlagBegruendung
    )

    private fun HistoryEntry.toBackup() = BackupHistoryEntry(
        taskId = taskId,
        titel = titel,
        raum = raum,
        aktion = aktion,
        dauerMin = dauerMin,
        zeitpunkt = zeitpunkt
    )

    private fun BackupHistoryEntry.toEntity() = HistoryEntry(
        id = 0,
        taskId = taskId,
        titel = titel,
        raum = raum,
        aktion = aktion,
        dauerMin = dauerMin,
        zeitpunkt = zeitpunkt
    )

    private fun FotoErkenntnis.toBackup() = BackupFotoErkenntnis(
        raum = raum,
        model = model,
        zeitpunkt = zeitpunkt,
        analyseJson = analyseJson
    )

    private fun BackupFotoErkenntnis.toEntity() = FotoErkenntnis(
        id = 0,
        raum = raum,
        model = model,
        zeitpunkt = zeitpunkt,
        analyseJson = analyseJson
    )
}
