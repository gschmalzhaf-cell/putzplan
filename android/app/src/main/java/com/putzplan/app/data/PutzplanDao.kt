package com.putzplan.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.putzplan.app.logic.PlanPrognose
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek

@Dao
interface PutzplanDao {

    @Query("SELECT * FROM tasks ORDER BY titel")
    fun alleTasks(): Flow<List<Task>>

    @Query("SELECT DISTINCT raum FROM tasks WHERE raum != '' ORDER BY raum")
    fun distinkteRaeume(): Flow<List<String>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun taskById(id: String): Task?

    @Insert
    suspend fun insertTask(task: Task)

    @Insert
    suspend fun insertTasks(tasks: List<Task>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: Task)

    @Update
    suspend fun updateTask(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTask(id: String)

    @Query("UPDATE tasks SET raum = :neu WHERE raum = :alt")
    suspend fun renameRaumInTasks(alt: String, neu: String)

    @Query("UPDATE history SET raum = :neu WHERE raum = :alt")
    suspend fun renameRaumInHistory(alt: String, neu: String)

    @Query("DELETE FROM history WHERE taskId = :id")
    suspend fun deleteHistoryForTask(id: String)

    @Query("SELECT * FROM history WHERE taskId = :id ORDER BY zeitpunkt ASC")
    suspend fun historyForTask(id: String): List<HistoryEntry>

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("SELECT COUNT(*) FROM tasks")
    suspend fun taskCount(): Int

    @Query("SELECT * FROM history ORDER BY zeitpunkt DESC LIMIT :limit")
    fun history(limit: Int = 50): Flow<List<HistoryEntry>>

    @Insert
    suspend fun insertHistory(entry: HistoryEntry)

    @Insert
    suspend fun insertHistoryReturningId(entry: HistoryEntry): Long

    @Insert
    suspend fun insertHistoryAll(entries: List<HistoryEntry>)

    @Query("SELECT COUNT(*) FROM history WHERE aktion = 'erledigt'")
    suspend fun anzahlErledigt(): Int

    @Query("SELECT raum, COUNT(*) as anzahl FROM history WHERE aktion = 'erledigt' GROUP BY raum")
    suspend fun erledigtProRaum(): List<RaumStat>

    @Insert
    suspend fun insertFotoErkenntnis(e: FotoErkenntnis)

    @Query("SELECT COUNT(*) FROM foto_erkenntnisse")
    suspend fun fotoErkenntnisCount(): Int

    @Query("SELECT * FROM foto_erkenntnisse WHERE raum = :raum ORDER BY zeitpunkt DESC LIMIT 1")
    suspend fun letzteFotoErkenntnis(raum: String): FotoErkenntnis?

    @Query("SELECT * FROM history ORDER BY zeitpunkt DESC LIMIT 10")
    suspend fun letzteAktionen(): List<HistoryEntry>

    // 2.4 - Report-Funktion
    @Query("SELECT * FROM tasks ORDER BY raum, titel")
    suspend fun tasksSnapshot(): List<Task>

    @Query("SELECT * FROM history ORDER BY zeitpunkt DESC LIMIT :limit")
    suspend fun historySnapshot(limit: Int): List<HistoryEntry>

    // 2.3 - Wochenziel
    @Query("SELECT COUNT(*) FROM history WHERE aktion = 'erledigt' AND zeitpunkt >= :seit")
    suspend fun anzahlErledigtSeit(seit: Long): Int

    @Query("SELECT COUNT(*) FROM tasks WHERE naechstesFaellig > 0 AND naechstesFaellig <= :bis")
    suspend fun anzahlFaelligBis(bis: Long): Int

    // 2.2 — Intelligenter Plan: Lern-Daten
    @Query("SELECT zeitpunkt FROM history WHERE taskId = :id AND aktion = 'erledigt' ORDER BY zeitpunkt ASC")
    suspend fun erledigtZeiten(id: String): List<Long>

    @Query("SELECT * FROM tasks WHERE raum = :raum")
    suspend fun tasksInRaum(raum: String): List<Task>

    // 2.6 — Gewohnheits-Analyse
    @Query("SELECT zeitpunkt FROM history WHERE aktion = 'erledigt' ORDER BY zeitpunkt ASC")
    suspend fun alleErledigtZeitpunkte(): List<Long>

    @Query("SELECT SUM(dauerMin) FROM history WHERE aktion = 'erledigt' AND dauerMin IS NOT NULL")
    suspend fun gesamtMinutenErledigt(): Int?
}

data class RaumStat(val raum: String, val anzahl: Int)

data class Stats(
    val gesamtErledigt: Int,
    val proRaum: Map<String, Int>,
    val taskCount: Int,
    val fotoErkenntnisse: Int,
    // 2.3 - Wochenziel
    val erledigtDieseWoche: Int = 0,
    val geplantDieseWoche: Int = 0,
    // 2.6 - Gewohnheits-Analyse
    val wochenStreak: Int = 0,
    val lieblingsTag: String? = null,
    val lieblingsZeit: String? = null,
    val gesamtMinutenErledigt: Int = 0,
    // 2.7 - Erweiterte Intelligenz & Empfehlungen
    val empfohlenerWochentag: DayOfWeek? = null,
    val empfohleneStunde: Int? = null,
    val zeitGenauigkeit: PlanPrognose.ZeitGenauigkeit? = null
)
