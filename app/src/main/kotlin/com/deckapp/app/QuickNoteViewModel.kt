package com.deckapp.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deckapp.core.domain.repository.SessionRepository
import com.deckapp.core.domain.usecase.AddQuickNoteUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class QuickNoteViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val addQuickNoteUseCase: AddQuickNoteUseCase,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) : ViewModel() {
    val returnSession = combine(sessionRepository.getAllSessions(), com.deckapp.feature.session.SessionLaunchHistory.observe(context)) { sessions, lastId ->
        sessions.firstOrNull { it.id == lastId && it.status == com.deckapp.core.model.SessionStatus.ACTIVE }
            ?: sessions.filter { it.status == com.deckapp.core.model.SessionStatus.ACTIVE }.maxByOrNull { it.createdAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _actionError = MutableStateFlow<String?>(null)
    val actionError = _actionError.asStateFlow()
    fun clearActionError() { _actionError.value = null }

    fun addDeckToSession(deckId: Long, sessionId: Long, onAdded: () -> Unit) = viewModelScope.launch {
        try {
            val session = sessionRepository.getSessionById(sessionId).first()
            if (session?.status != com.deckapp.core.model.SessionStatus.ACTIVE) {
                _actionError.value = "Esa partida ya no está activa."
                return@launch
            }
            val decks = sessionRepository.getDecksForSession(sessionId).first()
            if (decks.none { it.stackId == deckId }) {
                sessionRepository.addDeckToSession(com.deckapp.core.model.SessionDeckRef(sessionId, deckId, sortOrder = (decks.maxOfOrNull { it.sortOrder } ?: -1) + 1))
            }
            onAdded()
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { _actionError.value = "No se pudo añadir el mazo a la partida." }
    }

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId = _activeSessionId.asStateFlow()

    init {
        // Observar sesión activa
        sessionRepository.getActiveSession()
            .onEach { session ->
                _activeSessionId.value = session?.id
            }
            .launchIn(viewModelScope)
    }

    fun saveNote(content: String, manualSessionId: Long? = null, mythicSessionId: Long? = null) {
        viewModelScope.launch {
            addQuickNoteUseCase(
                content = content,
                sessionId = manualSessionId ?: _activeSessionId.value,
                mythicSessionId = mythicSessionId
            )
        }
    }
}
