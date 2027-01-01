package com.example.melody.feature.musicbrainz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.melody.core.common.UiState
import com.example.melody.data.remote.musicbrainz.MusicBrainzSearchResponse
import com.example.melody.data.repository.musicbrainz.MusicBrainzRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class MusicBrainzViewModel @Inject constructor(
    private val repository: javax.inject.Provider<MusicBrainzRepository>,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<MusicBrainzSearchResponse>>(UiState.Empty)
    val state: StateFlow<UiState<MusicBrainzSearchResponse>> = _state.asStateFlow()

    fun search(entityType: String, query: String) {
        clear()
        active = viewModelScope.launch {
            _state.value = UiState.Loading
            try {
                var response = repository.get().search(entityType, query)
                val jobId = response.jobId
                if (response.status == "queued" && jobId != null) {
                    for (attempt in 0 until MAX_POLLS) {
                        delay(POLL_INTERVAL_MS)
                        response = repository.get().result(jobId)
                        if (response.status != "queued" && response.status != "processing") break
                    }
                }
                _state.value = UiState.Success(response)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.value = UiState.Error(error.message ?: "Pencarian MusicBrainz gagal.", error)
            }
        }
    }

    fun refresh(jobId: String) {
        clear()
        active = viewModelScope.launch {
            try {
                _state.value = UiState.Loading
                _state.value = UiState.Success(repository.get().result(jobId))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.value = UiState.Error(error.message ?: "Status pencarian belum tersedia.", error)
            }
        }
    }

    private var active: kotlinx.coroutines.Job? = null
    fun clear() { active?.cancel(); _state.value = UiState.Empty }

    private companion object {
        const val MAX_POLLS = 18
        const val POLL_INTERVAL_MS = 1_000L
    }
}
