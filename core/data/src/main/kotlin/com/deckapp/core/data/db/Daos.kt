package com.deckapp.core.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CardStackDao {
    @Query("SELECT * FROM card_stacks ORDER BY createdAt DESC")
    fun getAllStacks(): Flow<List<CardStackEntity>>

    @Query("SELECT * FROM card_stacks WHERE id = :id")
    fun getStackById(id: Long): Flow<CardStackEntity?>

    @Query("SELECT * FROM card_stacks WHERE type = 'DECK' AND isArchived = 0 ORDER BY sortOrder ASC, createdAt DESC")
    fun getAllDecks(): Flow<List<CardStackEntity>>

    @Query("SELECT * FROM card_stacks WHERE type = 'DECK' AND isArchived = 1 ORDER BY sortOrder ASC, createdAt DESC")
    fun getArchivedDecks(): Flow<List<CardStackEntity>>

    @Query("UPDATE card_stacks SET sortOrder = :sortOrder WHERE id = :stackId")
    suspend fun updateSortOrder(stackId: Long, sortOrder: Int)

    @Query("UPDATE card_stacks SET isArchived = :archived WHERE id = :deckId")
    suspend fun setArchived(deckId: Long, archived: Boolean)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStack(stack: CardStackEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStacks(stacks: List<CardStackEntity>)

    @Update
    suspend fun updateStack(stack: CardStackEntity)

    @Query("DELETE FROM card_stacks WHERE id = :id")
    suspend fun deleteStack(id: Long)

    @Query("UPDATE card_stacks SET isArchived = :archived WHERE id IN (:deckIds)")
    suspend fun bulkSetArchived(deckIds: List<Long>, archived: Boolean)

    @Query("DELETE FROM card_stacks WHERE id IN (:deckIds)")
    suspend fun bulkDeleteStacks(deckIds: List<Long>)

    @Query("SELECT * FROM card_stacks")
    suspend fun getAllStacksSync(): List<CardStackEntity>

    @Query("SELECT * FROM card_stacks WHERE name = :name LIMIT 1")
    suspend fun getStackByName(name: String): CardStackEntity?
}

@Dao
interface CardDao {
    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun getRecoveryCard(id: Long): CardEntity?

    @Insert
    suspend fun insertRecoveryEvent(event: DrawEventEntity)

    @Query("SELECT MAX(timestamp) FROM draw_events WHERE sessionId = :sessionId")
    suspend fun latestRecoveryTimestamp(sessionId: Long): Long?

    @Transaction
    suspend fun restorePlaymatCards(sessionId: Long, states: List<com.deckapp.core.model.PlaymatCardState>) {
        // Use increasing timestamps so discard markers remain later than return markers.
        val now = maxOf(System.currentTimeMillis(), (latestRecoveryTimestamp(sessionId) ?: 0L) + 1L)
        states.forEach { saved ->
            val card = getRecoveryCard(saved.cardId) ?: return@forEach
            if (card.stackId != saved.stackId) return@forEach
            updateCard(card.copy(isDrawn = saved.isDrawn, sortOrder = saved.sortOrder,
                currentRotation = saved.rotation, currentFaceIndex = saved.faceIndex,
                isReversed = saved.isReversed, isRevealed = saved.isRevealed, lastDrawnAt = saved.lastDrawnAt))
            insertRecoveryEvent(DrawEventEntity(sessionId = sessionId, cardId = card.id,
                action = "SHUFFLE_BACK", metadata = "Recuperar mesa", timestamp = now))
            if (saved.isDiscarded && !saved.isDrawn) insertRecoveryEvent(DrawEventEntity(
                sessionId = sessionId, cardId = card.id, action = "DISCARD", metadata = "Recuperar mesa",
                timestamp = now + 1))
        }
    }
    @Update
    suspend fun updateCard(card: CardEntity)
    @Query("SELECT * FROM cards WHERE stackId = :stackId ORDER BY sortOrder ASC")
    fun getCardsForStack(stackId: Long): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards WHERE id = :id")
    fun getCardById(id: Long): Flow<CardEntity?>

    @Query("SELECT * FROM cards WHERE stackId = :stackId AND isDrawn = 0 ORDER BY sortOrder ASC")
    suspend fun getAvailableCards(stackId: Long): List<CardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: CardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(cards: List<CardEntity>)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun deleteCard(id: Long)

    @Query("SELECT * FROM cards WHERE stackId = :stackId ORDER BY sortOrder ASC")
    suspend fun getCardsForStackSync(stackId: Long): List<CardEntity>

    @Query("DELETE FROM cards WHERE stackId = :stackId")
    suspend fun deleteCardsByStackId(stackId: Long)

    @Query("UPDATE cards SET isDrawn = :isDrawn, last_drawn_at = :lastDrawnAt WHERE id = :cardId")
    suspend fun updateDrawnState(cardId: Long, isDrawn: Boolean, lastDrawnAt: Long?)

    @Query("UPDATE cards SET currentRotation = :rotation WHERE id = :cardId")
    suspend fun updateRotation(cardId: Long, rotation: Int)

    @Query("UPDATE cards SET isReversed = :isReversed WHERE id = :cardId")
    suspend fun updateReversed(cardId: Long, isReversed: Boolean)

    @Query("UPDATE cards SET currentFaceIndex = :faceIndex WHERE id = :cardId")
    suspend fun updateFaceIndex(cardId: Long, faceIndex: Int)

    @Query("UPDATE cards SET isRevealed = :isRevealed WHERE id = :cardId")
    suspend fun updateRevealed(cardId: Long, isRevealed: Boolean)

    @Query("UPDATE cards SET dm_notes = :notes WHERE id = :cardId")
    suspend fun updateDmNotes(cardId: Long, notes: String?)

    @Query("UPDATE cards SET sortOrder = :sortOrder WHERE id = :cardId")
    suspend fun updateSortOrder(cardId: Long, sortOrder: Int)

    @Query("UPDATE cards SET isDrawn = 0, last_drawn_at = NULL WHERE stackId = :deckId")
    suspend fun resetDeck(deckId: Long)

    @Query("SELECT COUNT(*) FROM cards WHERE stackId = :stackId AND isDrawn = 0")
    fun getAvailableCount(stackId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM cards WHERE stackId = :stackId")
    fun getTotalCardCount(stackId: Long): Flow<Int>

    /** Devuelve la primera carta disponible del mazo (sin modificar su estado). Para Peek. */
    @Query("SELECT * FROM cards WHERE stackId = :stackId AND isDrawn = 0 ORDER BY sortOrder ASC LIMIT 1")
    suspend fun getTopCard(stackId: Long): CardEntity?

    @Query("SELECT * FROM cards WHERE isDrawn = 1 ORDER BY last_drawn_at ASC")
    fun getDrawnCards(): Flow<List<CardEntity>>

    /**
     * Cartas en la pila de descarte de la sesión.
     * = cartas con un evento DISCARD posterior a la última devolución aplicable a
     *   esa carta o mazo (incluidos los eventos históricos de toda la pila),
     *   que actualmente no están en mano (isDrawn = 0).
     */
    @Query("""
        SELECT DISTINCT c.* FROM cards c
        WHERE c.id IN (
            SELECT de.cardId FROM draw_events de
            WHERE de.sessionId = :sessionId
              AND de.action = 'DISCARD'
              AND de.timestamp > COALESCE(
                  (SELECT MAX(de2.timestamp) FROM draw_events de2
                   WHERE de2.sessionId = :sessionId 
                     AND de2.action IN ('RESET', 'SHUFFLE_BACK')
                     AND (
                         de2.cardId = c.id OR
                         (de2.cardId IS NULL AND (
                             de2.metadata = '' OR
                             de2.metadata = 'Toda la pila' OR
                             de2.metadata = 'Mazo: ' || c.stackId OR
                             REPLACE(de2.metadata, ' ', '') = '{"deckId":' || c.stackId || '}'
                         ))
                     )),
                  0
              )
        )
        AND c.isDrawn = 0
        ORDER BY (
            SELECT MAX(de3.timestamp) FROM draw_events de3
            WHERE de3.sessionId = :sessionId
              AND de3.cardId = c.id
              AND de3.action = 'DISCARD'
        ) ASC
    """)
    fun getPiledCards(sessionId: Long): Flow<List<CardEntity>>
}

@Dao
interface CardFaceDao {
    @Update
    suspend fun updateFace(face: CardFaceEntity)
    @Query("SELECT * FROM card_faces WHERE cardId = :cardId ORDER BY faceIndex ASC")
    fun getFacesForCard(cardId: Long): Flow<List<CardFaceEntity>>

    @Query("SELECT * FROM card_faces WHERE cardId = :cardId ORDER BY faceIndex ASC")
    suspend fun getFacesForCardSync(cardId: Long): List<CardFaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFace(face: CardFaceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFaces(faces: List<CardFaceEntity>)

    @Query("DELETE FROM card_faces WHERE cardId = :cardId")
    suspend fun deleteFacesForCard(cardId: Long)

    @Query("DELETE FROM card_faces WHERE cardId IN (SELECT id FROM cards WHERE stackId = :stackId)")
    suspend fun deleteFacesForStack(stackId: Long)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun getAllTags(): Flow<List<TagEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTag(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTags(tags: List<TagEntity>)

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getTagByName(name: String): TagEntity?

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTag(id: Long)

    @Query("SELECT t.* FROM tags t INNER JOIN card_stack_tags st ON t.id = st.tagId WHERE st.stackId = :stackId")
    suspend fun getTagsForStack(stackId: Long): List<TagEntity>

    @Query("SELECT t.* FROM tags t INNER JOIN card_tags ct ON t.id = ct.tagId WHERE ct.cardId = :cardId")
    suspend fun getTagsForCard(cardId: Long): List<TagEntity>

    @Query("SELECT stackId FROM card_stack_tags WHERE tagId = :tagId")
    suspend fun getStackIdsForTag(tagId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStackTagRef(ref: CardStackTagCrossRef)

    @Query("DELETE FROM card_stack_tags WHERE stackId = :stackId")
    suspend fun deleteTagsForStack(stackId: Long)

    @Query("DELETE FROM card_stack_tags WHERE stackId = :stackId AND tagId = :tagId")
    suspend fun removeStackTagRef(stackId: Long, tagId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCardTagRef(ref: CardTagCrossRef)

    @Query("DELETE FROM card_tags WHERE cardId = :cardId")
    suspend fun deleteTagsForCard(cardId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTableTagRef(ref: RandomTableTagCrossRef)

    @Query("DELETE FROM random_table_tags WHERE tableId = :tableId")
    suspend fun deleteTagsForTable(tableId: Long)

    @Query("DELETE FROM random_table_tags WHERE tableId = :tableId AND tagId = :tagId")
    suspend fun removeTableTagRef(tableId: Long, tagId: Long)

    @Query("SELECT t.* FROM tags t INNER JOIN random_table_tags rt ON t.id = rt.tagId WHERE rt.tableId = :tableId")
    suspend fun getTagsForTable(tableId: Long): List<TagEntity>
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY createdAt DESC")
    fun getAllSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE status = 'ACTIVE' LIMIT 1")
    fun getActiveSession(): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE status = :status ORDER BY createdAt DESC")
    fun getSessionsByStatus(status: String): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE id = :id")
    fun getSessionById(id: Long): Flow<SessionEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<SessionEntity>)

    @Query("UPDATE sessions SET status = 'COMPLETED', endedAt = :endedAt WHERE id = :sessionId")
    suspend fun endSession(sessionId: Long, endedAt: Long)

    @Query("UPDATE sessions SET summary = :summary WHERE id = :sessionId")
    suspend fun updateSessionSummary(sessionId: Long, summary: String)

    @Query("UPDATE sessions SET status = :status WHERE id = :sessionId")
    suspend fun updateSessionStatus(sessionId: Long, status: String)

    @Query("SELECT * FROM session_deck_refs WHERE sessionId = :sessionId ORDER BY sortOrder ASC")
    fun getDecksForSession(sessionId: Long): Flow<List<SessionDeckRefEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionDeckRef(ref: SessionDeckRefEntity)

    @Query("UPDATE session_deck_refs SET sortOrder = :sortOrder WHERE sessionId = :sessionId AND stackId = :stackId")
    suspend fun updateSessionDeckOrder(sessionId: Long, stackId: Long, sortOrder: Int)

    @Query("DELETE FROM session_deck_refs WHERE sessionId = :sessionId AND stackId = :stackId")
    suspend fun removeSessionDeckRef(sessionId: Long, stackId: Long)

    @Query("SELECT * FROM session_table_refs WHERE sessionId = :sessionId ORDER BY sortOrder ASC")
    fun getTablesForSession(sessionId: Long): Flow<List<SessionTableRefEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionTableRef(ref: SessionTableRefEntity)

    @Query("DELETE FROM session_table_refs WHERE sessionId = :sessionId AND tableId = :tableId")
    suspend fun removeSessionTableRef(sessionId: Long, tableId: Long)

    @Query("DELETE FROM sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("UPDATE sessions SET name = :name WHERE id = :sessionId")
    suspend fun updateSessionName(sessionId: Long, name: String)

    @Query("UPDATE sessions SET showCardTitles = :show WHERE id = :sessionId")
    suspend fun updateCardTitlesVisibility(sessionId: Long, show: Boolean)

    @Query("UPDATE sessions SET dm_notes = :notes WHERE id = :sessionId")
    suspend fun updateDmNotes(sessionId: Long, notes: String)

    @Query("UPDATE sessions SET gameSystemsJson = :gameSystemsJson WHERE id = :sessionId")
    suspend fun updateGameSystems(sessionId: Long, gameSystemsJson: String)

    @Query("UPDATE sessions SET linkedMythicSessionId = :mythicSessionId WHERE id = :sessionId")
    suspend fun updateLinkedMythicSession(sessionId: Long, mythicSessionId: Long?)

    @Query("UPDATE sessions SET hotbarActionsJson = :actionsJson WHERE id = :sessionId")
    suspend fun updateHotbarActions(sessionId: Long, actionsJson: String)

    @Query("UPDATE sessions SET tensionClocksJson = :clocksJson WHERE id = :sessionId")
    suspend fun updateTensionClocks(sessionId: Long, clocksJson: String)
}

@Dao
interface RandomTableDao {
    @Query("SELECT * FROM random_tables ORDER BY sortOrder ASC, name ASC")
    fun getAllTables(): Flow<List<RandomTableEntity>>

    @Transaction
    @Query("SELECT * FROM random_tables WHERE id = :id")
    suspend fun getTableWithEntries(id: Long): TableWithEntries?

    @Transaction
    @Query("SELECT * FROM random_tables ORDER BY name ASC")
    fun getAllTablesWithEntries(): Flow<List<TableWithEntries>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTable(table: RandomTableEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTables(tables: List<RandomTableEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<TableEntryEntity>)

    @Update
    suspend fun updateTable(table: RandomTableEntity)

    @Query("DELETE FROM random_tables WHERE id = :id")
    suspend fun deleteTable(id: Long)

    @Query("UPDATE random_tables SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("UPDATE random_tables SET isPinned = :isPinned WHERE id = :id")
    suspend fun updatePinnedState(id: Long, isPinned: Boolean)

    @Query("UPDATE random_tables SET isPinned = :isPinned WHERE id IN (:ids)")
    suspend fun bulkUpdatePinnedState(ids: List<Long>, isPinned: Boolean)

    @Query("DELETE FROM random_tables WHERE id IN (:ids)")
    suspend fun bulkDeleteTables(ids: List<Long>)

    @Query("UPDATE random_tables SET imageUrl = :imageUrl WHERE id = :tableId")
    suspend fun updateTableImage(tableId: Long, imageUrl: String?)

    @Query("DELETE FROM table_entries WHERE tableId = :tableId")
    suspend fun deleteEntriesForTable(tableId: Long)

    @Query("SELECT COUNT(*) FROM random_tables WHERE isBuiltIn = 1")
    suspend fun countBuiltInTables(): Int

    @Query("SELECT * FROM random_tables WHERE name = :name LIMIT 1")
    suspend fun getTableByName(name: String): RandomTableEntity?

    @Query("DELETE FROM random_tables WHERE sourcePack = :packName")
    suspend fun deleteByPack(packName: String)

    @Query("SELECT * FROM random_tables WHERE name = :name AND (sourcePack = :packName OR sourcePack IS NULL) ORDER BY CASE WHEN sourcePack = :packName THEN 0 ELSE 1 END LIMIT 1")
    suspend fun getTableByPackAndName(packName: String, name: String): RandomTableEntity?

    @Query("SELECT * FROM random_tables WHERE name = :name AND sourcePack = :packName LIMIT 1")
    suspend fun getOwnedTableByPackAndName(packName: String, name: String): RandomTableEntity?

    @Query("SELECT DISTINCT sourcePack FROM random_tables WHERE sourcePack IS NOT NULL AND sourcePack != ''")
    fun getDistinctSourcePacks(): Flow<List<String>>
}

@Dao
interface TableBundleDao {
    @Query("SELECT * FROM table_bundles ORDER BY createdAt DESC")
    fun getAllBundles(): Flow<List<TableBundleEntity>>

    @Query("SELECT * FROM table_bundles WHERE id = :id")
    fun getBundleById(id: Long): Flow<TableBundleEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBundle(bundle: TableBundleEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBundles(bundles: List<TableBundleEntity>)

    @Update
    suspend fun updateBundle(bundle: TableBundleEntity)

    @Query("DELETE FROM table_bundles WHERE id = :id")
    suspend fun deleteBundle(id: Long)

    @Query("UPDATE table_bundles SET imageUrl = :imageUrl WHERE id = :bundleId")
    suspend fun updateBundleImage(bundleId: Long, imageUrl: String?)

    @Query("SELECT * FROM random_tables WHERE bundleId = :bundleId ORDER BY name ASC")
    fun getTablesForBundle(bundleId: Long): Flow<List<RandomTableEntity>>
}

@Dao
interface TableRollResultDao {
    @Query("SELECT * FROM table_roll_results WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun getResultsForSession(sessionId: Long): Flow<List<TableRollResultEntity>>

    @Query("SELECT * FROM table_roll_results WHERE sessionId = :sessionId AND tableId = :tableId ORDER BY timestamp DESC LIMIT 5")
    fun getRecentResultsForTable(sessionId: Long, tableId: Long): Flow<List<TableRollResultEntity>>

    @Query("SELECT * FROM table_roll_results WHERE sessionId = :sessionId AND tableId = :tableId ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentResultsForTableSync(sessionId: Long, tableId: Long, limit: Int): List<TableRollResultEntity>

    @Insert
    suspend fun insertResult(result: TableRollResultEntity): Long

    @Query("DELETE FROM table_roll_results WHERE sessionId = :sessionId")
    suspend fun clearSessionHistory(sessionId: Long)

    @Query("SELECT * FROM table_roll_results ORDER BY timestamp DESC")
    fun getAllResults(): Flow<List<TableRollResultEntity>>
}

@Dao
interface DrawEventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: DrawEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<DrawEventEntity>)

    @Query("SELECT * FROM draw_events WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getEventsForSession(sessionId: Long): Flow<List<DrawEventEntity>>

    @Query("SELECT * FROM draw_events WHERE sessionId = :sessionId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastEvent(sessionId: Long): DrawEventEntity?

    @Query("DELETE FROM draw_events WHERE id = (SELECT id FROM draw_events WHERE sessionId = :sessionId ORDER BY timestamp DESC LIMIT 1)")
    suspend fun deleteLastEvent(sessionId: Long)

    @Query("SELECT * FROM draw_events ORDER BY timestamp DESC")
    fun getAllEvents(): Flow<List<DrawEventEntity>>
}

@Dao
interface RecentFileDao {
    @Query("SELECT * FROM recent_files ORDER BY lastAccessed DESC LIMIT :limit")
    fun getRecentFiles(limit: Int): Flow<List<RecentFileRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: RecentFileRecord)

    @Query("UPDATE recent_files SET lastAccessed = :timestamp WHERE uri = :uri")
    suspend fun updateLastAccessed(uri: String, timestamp: Long)

    @Query("SELECT * FROM recent_files WHERE uri = :uri LIMIT 1")
    suspend fun getRecordByUri(uri: String): RecentFileRecord?

    @Query("DELETE FROM recent_files WHERE uri = :uri")
    suspend fun deleteRecord(uri: String)

    /** Mantiene limpia la tabla eliminando los registros más antiguos que excedan el límite. */
    @Query("""
        DELETE FROM recent_files WHERE id NOT IN (
            SELECT id FROM recent_files ORDER BY lastAccessed DESC LIMIT :limit
        )
    """)
    suspend fun pruneOldRecords(limit: Int)
}

@Dao
interface MythicDao {
    // Sessions
    @Query("SELECT * FROM mythic_sessions ORDER BY createdAt DESC")
    fun getSessions(): Flow<List<MythicSessionEntity>>

    @Query("SELECT * FROM mythic_sessions WHERE id = :id")
    fun getSessionById(id: Long): Flow<MythicSessionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: MythicSessionEntity): Long

    @Query("DELETE FROM mythic_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("UPDATE mythic_sessions SET chaosFactor = :chaosFactor WHERE id = :id")
    suspend fun updateChaosFactor(id: Long, chaosFactor: Int)

    @Query("UPDATE mythic_sessions SET sceneNumber = :sceneNumber WHERE id = :id")
    suspend fun updateSceneNumber(id: Long, sceneNumber: Int)

    // Characters
    @Query("SELECT * FROM mythic_characters WHERE sessionId = :sessionId ORDER BY sortOrder ASC")
    fun getCharacters(sessionId: Long): Flow<List<MythicCharacterEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCharacter(character: MythicCharacterEntity): Long

    @Query("DELETE FROM mythic_characters WHERE id = :id")
    suspend fun deleteCharacter(id: Long)

    @Query("UPDATE mythic_characters SET notes = :notes WHERE id = :id")
    suspend fun updateCharacterNotes(id: Long, notes: String)

    // Threads
    @Query("SELECT * FROM mythic_threads WHERE sessionId = :sessionId ORDER BY sortOrder ASC")
    fun getThreads(sessionId: Long): Flow<List<MythicThreadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThread(thread: MythicThreadEntity): Long

    @Query("UPDATE mythic_threads SET isResolved = :isResolved WHERE id = :id")
    suspend fun updateThreadStatus(id: Long, isResolved: Boolean)

    @Query("DELETE FROM mythic_threads WHERE id = :id")
    suspend fun deleteThread(id: Long)

    // Rolls
    @Query("SELECT * FROM mythic_rolls WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun getRolls(sessionId: Long): Flow<List<MythicRollEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoll(roll: MythicRollEntity): Long

    @Query("DELETE FROM mythic_rolls WHERE sessionId = :sessionId")
    suspend fun deleteRolls(sessionId: Long)
}

@Dao
interface ManualDao {
    @Query("SELECT * FROM manuals ORDER BY lastOpened DESC, title ASC")
    fun getAllManuals(): kotlinx.coroutines.flow.Flow<List<ManualEntity>>

    @Query("SELECT * FROM manuals WHERE id = :id")
    fun getManualById(id: Long): kotlinx.coroutines.flow.Flow<ManualEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertManual(manual: ManualEntity): Long

    @Query("UPDATE manuals SET lastOpened = :timestamp WHERE id = :id")
    suspend fun updateLastOpened(id: Long, timestamp: Long)

    @Delete
    suspend fun deleteManual(manual: ManualEntity)

    @Query("SELECT DISTINCT gameSystem FROM manuals")
    fun getDistinctSystems(): kotlinx.coroutines.flow.Flow<List<String>>

    // Bookmarks
    @Query("SELECT * FROM manual_bookmarks WHERE manualId = :manualId ORDER BY pageIndex ASC")
    fun getBookmarksForManual(manualId: Long): kotlinx.coroutines.flow.Flow<List<ManualBookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: ManualBookmarkEntity): Long

    @Query("DELETE FROM manual_bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)

    @Query("DELETE FROM manual_bookmarks WHERE manualId = :manualId AND pageIndex = :pageIndex")
    suspend fun deleteBookmarkAtPage(manualId: Long, pageIndex: Int)
}

@Dao
interface SceneDao {
    @Query("SELECT * FROM scenes WHERE id = :id")
    suspend fun getSceneForClosure(id: Long): SceneEntity?

    @Query("UPDATE sessions SET dm_notes = CASE WHEN COALESCE(dm_notes, '') = '' THEN :entry ELSE dm_notes || char(10) || char(10) || :entry END WHERE id = :sessionId")
    suspend fun appendSceneJournal(sessionId: Long, entry: String)

    @Transaction
    suspend fun closeWithJournal(sceneId: Long, sessionId: Long, entry: String, nextScene: SceneEntity?): Long? {
        val scene = checkNotNull(getSceneForClosure(sceneId)) { "La escena ya no existe." }
        check(scene.sessionId == sessionId && !scene.isCompleted) { "La escena ya está cerrada." }
        check(nextScene == null || nextScene.sessionId == sessionId)
        appendSceneJournal(sessionId, entry)
        updateCompletion(sceneId, true)
        return nextScene?.let { insertScene(it) }
    }

    @Query("SELECT * FROM scenes WHERE sessionId = :sessionId ORDER BY sortOrder ASC")
    fun getScenesForSession(sessionId: Long): Flow<List<SceneEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScene(scene: SceneEntity): Long

    @Update
    suspend fun updateScene(scene: SceneEntity)

    @Query("DELETE FROM scenes WHERE id = :id")
    suspend fun deleteScene(id: Long)

    @Query("UPDATE scenes SET sortOrder = :order WHERE id = :id")
    suspend fun updateSortOrder(id: Long, order: Int)

    @Query("UPDATE scenes SET isCompleted = :completed WHERE id = :id")
    suspend fun updateCompletion(id: Long, completed: Boolean)
}

@Dao
interface SessionLogDao {
    @Query("SELECT * FROM session_logs WHERE sessionId = :sessionId ORDER BY timestamp DESC")
    fun getLogsForSession(sessionId: Long): Flow<List<SessionLogEntryEntity>>

    @Query("SELECT * FROM session_logs WHERE sessionId = :sessionId AND sceneId = :sceneId ORDER BY timestamp DESC")
    fun getLogsForScene(sessionId: Long, sceneId: Long): Flow<List<SessionLogEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(entry: SessionLogEntryEntity): Long

    @Query("DELETE FROM session_logs WHERE id = :logId")
    suspend fun deleteLog(logId: Long)

    @Query("DELETE FROM session_logs WHERE sessionId = :sessionId")
    suspend fun clearLogsForSession(sessionId: Long)

    @Query("SELECT * FROM session_notes WHERE sessionId = :sessionId")
    fun getAllNotesForSession(sessionId: Long): Flow<List<SessionNoteEntity>>

    @Query("SELECT * FROM session_notes WHERE sessionId = :sessionId AND sceneId IS :sceneId LIMIT 1")
    fun getNoteForScene(sessionId: Long, sceneId: Long?): Flow<SessionNoteEntity?>

    @Query("SELECT * FROM session_notes WHERE sessionId = :sessionId AND sceneId IS :sceneId LIMIT 1")
    suspend fun getNoteForSceneOnce(sessionId: Long, sceneId: Long?): SessionNoteEntity?

    @Upsert
    suspend fun upsertNote(note: SessionNoteEntity)

    @Query("DELETE FROM session_notes WHERE sessionId = :sessionId AND sceneId IS :sceneId")
    suspend fun deleteNoteForScene(sessionId: Long, sceneId: Long?)
}

