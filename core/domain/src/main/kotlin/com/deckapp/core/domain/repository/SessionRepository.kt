package com.deckapp.core.domain.repository

import com.deckapp.core.model.DrawEvent
import com.deckapp.core.model.RandomTable
import com.deckapp.core.model.Scene
import com.deckapp.core.model.Session
import com.deckapp.core.model.SessionDeckRef
import com.deckapp.core.model.SessionStatus
import kotlinx.coroutines.flow.Flow

interface SessionRepository {
    fun getAllSessions(): Flow<List<Session>>
    fun getActiveSession(): Flow<Session?>
    fun getSessionsByStatus(status: SessionStatus): Flow<List<Session>>
    fun getSessionById(id: Long): Flow<Session?>
    suspend fun createSession(session: Session): Long
    suspend fun updateSessionStatus(sessionId: Long, status: SessionStatus)
    suspend fun endSession(sessionId: Long)
    suspend fun deleteSession(sessionId: Long)
    suspend fun renameSession(sessionId: Long, newName: String)
    suspend fun updateDmNotes(sessionId: Long, notes: String)
    suspend fun updateSessionSummary(sessionId: Long, summary: String)

    /** Cambia el ajuste de visibilidad de títulos de cartas en la sesión. */
    suspend fun toggleCardTitles(sessionId: Long, show: Boolean)

    fun getDecksForSession(sessionId: Long): Flow<List<SessionDeckRef>>
    suspend fun addDeckToSession(ref: SessionDeckRef)
    suspend fun removeDeckFromSession(sessionId: Long, stackId: Long)
    suspend fun updateSessionDeckOrder(sessionId: Long, stackId: Long, sortOrder: Int) {}

    fun getTablesForSession(sessionId: Long): Flow<List<RandomTable>>
    suspend fun addTableToSession(sessionId: Long, tableId: Long)
    suspend fun removeTableFromSession(sessionId: Long, tableId: Long)

    // Event log — append only
    suspend fun logEvent(event: DrawEvent)
    fun getEventsForSession(sessionId: Long): Flow<List<DrawEvent>>
    fun getAllEvents(): Flow<List<DrawEvent>>
    suspend fun getLastEventForSession(sessionId: Long): DrawEvent?
    suspend fun deleteLastEvent(sessionId: Long)  // para Undo

    suspend fun updateGameSystems(sessionId: Long, gameSystems: List<String>)
    suspend fun updateLinkedMythicSession(sessionId: Long, mythicSessionId: Long?)
    suspend fun updateHotbarActions(sessionId: Long, actions: List<com.deckapp.core.model.SessionHotbarAction>)
    suspend fun updateTensionClocks(sessionId: Long, clocks: List<com.deckapp.core.model.TensionClock>)

    // Scenes (Planning)
    fun getScenesForSession(sessionId: Long): Flow<List<Scene>>
    suspend fun upsertScene(scene: Scene): Long
    suspend fun deleteScene(sceneId: Long)
    suspend fun updateSceneOrder(sceneId: Long, order: Int)
    suspend fun updateSceneCompletion(sceneId: Long, completed: Boolean)
    /** Atomically append the journal entry, close the scene and optionally create its successor. */
    suspend fun closeSceneAndAppendJournal(sceneId: Long, sessionId: Long, entry: String, nextScene: Scene?): Long?
}
