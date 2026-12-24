package com.putzplan.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["raum"], name = "idx_tasks_raum"),
        Index(value = ["naechstesFaellig"], name = "idx_tasks_faellig")
    ]
)
data class Task(
    @PrimaryKey val id: String,
    val titel: String,
    val raum: String,
    val intervall: String,
    val dauerMin: Int,
    val hilfsmittel: String,
    val anleitung: String,
    val erstelltAm: Long,
    val erstelltAus: String,
    val erledigt: Int,
    val uebersprungen: Int,
    val letzteDauerMin: Int?,
    val durchschnittDauerMin: Int?,
    val letzterAbschluss: Long?,
    val naechstesFaellig: Long,
    // 2.2 — Intelligenter Plan: adaptiver Intervall-Vorschlag (gelernt aus echten Abständen)
    val intervallVorschlag: String? = null,
    val vorschlagBegruendung: String? = null
)

@Entity(
    tableName = "history",
    indices = [
        Index(value = ["taskId"], name = "idx_history_taskId"),
        Index(value = ["aktion", "zeitpunkt"], name = "idx_history_aktion_zeitpunkt")
    ]
)
data class HistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: String,
    val titel: String,
    val raum: String,
    val aktion: String,
    val dauerMin: Int?,
    val zeitpunkt: Long
)

@Entity(
    tableName = "foto_erkenntnisse",
    indices = [
        Index(value = ["raum", "zeitpunkt"], name = "idx_foto_raum_zeitpunkt")
    ]
)
data class FotoErkenntnis(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val raum: String,
    val model: String,
    val zeitpunkt: Long,
    val analyseJson: String
)
