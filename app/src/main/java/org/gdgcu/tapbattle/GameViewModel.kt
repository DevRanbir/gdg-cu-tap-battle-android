package org.gdgcu.tapbattle

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import org.gdgcu.tapbattle.data.FirebaseRestRepository
import org.gdgcu.tapbattle.data.PlayerScore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GameUiState(
    val tapCount: Int = 0,
    val nickname: String = "Tapper",
    val roomCode: String = "gdg-cu",
    val hapticsEnabled: Boolean = true,
    val leaderboard: List<PlayerScore> = emptyList(),
    val connectionMessage: String = "Set up Firebase to join the live room",
    val tapsPerSecond: Int = 0,
)

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("tap-battle", Context.MODE_PRIVATE)
    private val playerId = preferences.getString("playerId", null) ?: java.util.UUID.randomUUID().toString()
        .also { preferences.edit().putString("playerId", it).apply() }
    private val repository = FirebaseRestRepository(BuildConfig.FIREBASE_DATABASE_URL)
    private val _state = MutableStateFlow(
        GameUiState(
            nickname = preferences.getString("nickname", "Tapper") ?: "Tapper",
            roomCode = preferences.getString("roomCode", "gdg-cu") ?: "gdg-cu",
            hapticsEnabled = preferences.getBoolean("haptics", true),
            connectionMessage = if (repository.isConfigured) "Connecting to Firebase…" else "Add a Firebase URL to enable the live room",
        ),
    )
    val state = _state.asStateFlow()

    private var lastSyncedScore = -1
    private var tapWindowStart = System.currentTimeMillis()
    private var tapsInWindow = 0
    private var loopsStarted = false

    fun tap() {
        val now = System.currentTimeMillis()
        tapsInWindow++
        if (now - tapWindowStart >= 1_000) {
            _state.value = _state.value.copy(tapsPerSecond = tapsInWindow)
            tapsInWindow = 0
            tapWindowStart = now
        }
        _state.value = _state.value.copy(tapCount = _state.value.tapCount + 1)
    }

    fun updateNickname(value: String) {
        val clean = value.take(20)
        preferences.edit().putString("nickname", clean).apply()
        _state.value = _state.value.copy(nickname = clean)
        lastSyncedScore = -1
    }

    fun updateRoom(value: String) {
        val clean = value.lowercase().filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(32)
        preferences.edit().putString("roomCode", clean).apply()
        _state.value = _state.value.copy(roomCode = clean)
        lastSyncedScore = -1
        refreshLeaderboard()
    }

    fun setHaptics(enabled: Boolean) {
        preferences.edit().putBoolean("haptics", enabled).apply()
        _state.value = _state.value.copy(hapticsEnabled = enabled)
    }

    fun resetScore() {
        _state.value = _state.value.copy(tapCount = 0)
        lastSyncedScore = -1
        syncScore()
    }

    fun start() {
        if (loopsStarted) return
        loopsStarted = true
        viewModelScope.launch {
            while (isActive) {
                delay(1_500)
                if (_state.value.tapCount != lastSyncedScore) syncScore()
            }
        }
        viewModelScope.launch {
            while (isActive) {
                refreshLeaderboard()
                delay(2_000)
            }
        }
    }

    fun refreshNow() = refreshLeaderboard()

    private fun syncScore() {
        if (!repository.isConfigured) return
        val snapshot = _state.value
        val score = PlayerScore(playerId, snapshot.nickname.ifBlank { "Tapper" }, snapshot.tapCount, System.currentTimeMillis())
        viewModelScope.launch {
            runCatching { repository.putScore(snapshot.roomCode, score) }
                .onSuccess { lastSyncedScore = score.score; _state.value = _state.value.copy(connectionMessage = "Live · room ${snapshot.roomCode}") }
                .onFailure { _state.value = _state.value.copy(connectionMessage = it.message ?: "Firebase connection failed") }
        }
    }

    private fun refreshLeaderboard() {
        if (!repository.isConfigured) return
        val room = _state.value.roomCode
        viewModelScope.launch {
            runCatching { repository.getScores(room) }
                .onSuccess { _state.value = _state.value.copy(leaderboard = it, connectionMessage = "Live · room $room") }
                .onFailure { _state.value = _state.value.copy(connectionMessage = it.message ?: "Firebase connection failed") }
        }
    }
}
