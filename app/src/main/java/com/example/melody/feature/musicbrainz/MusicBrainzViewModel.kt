package com.example.melody.feature.musicbrainz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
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
import java.io.IOException
import java.util.UUID
import retrofit2.HttpException

@HiltViewModel
class MusicBrainzViewModel @Inject constructor(
    private val repository: javax.inject.Provider<MusicBrainzRepository>,
) : ViewModel() {
    private val _state = MutableStateFlow<UiState<MusicBrainzSearchResponse>>(UiState.Empty)
    val state: StateFlow<UiState<MusicBrainzSearchResponse>> = _state.asStateFlow()

    fun search(entityType: String, query: String) {
        clear()
        val operationId = UUID.randomUUID().toString()
        active = viewModelScope.launch {
            _state.value = UiState.Loading
            var requestStage = "search"
            Log.i(TAG, "musicbrainz_stage=search result=started operation_id=$operationId entity=$entityType")
            try {
                var response = repository.get().search(entityType, query)
                val jobId = response.jobId
                if (response.status == "queued" && jobId != null) {
                    for (attempt in 0 until MAX_POLLS) {
                        delay(POLL_INTERVAL_MS)
                        requestStage = "result_poll"
                        response = repository.get().result(jobId)
                        if (response.status != "queued" && response.status != "processing") break
                    }
                }
                Log.i(TAG, "musicbrainz_stage=search result=${response.status} operation_id=$operationId")
                _state.value = UiState.Success(response)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val failure = MusicBrainzFailure.from(error, requestStage)
                Log.w(TAG, "musicbrainz_stage=$requestStage result=failed code=${failure.code} exception=${error.javaClass.simpleName} operation_id=$operationId")
                _state.value = UiState.Error(failure.message, error)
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
                val failure = MusicBrainzFailure.from(error, "result_poll")
                Log.w(TAG, "musicbrainz_stage=result_poll result=failed code=${failure.code} exception=${error.javaClass.simpleName}")
                _state.value = UiState.Error(failure.message, error)
            }
        }
    }

    private var active: kotlinx.coroutines.Job? = null
    fun clear() { active?.cancel(); _state.value = UiState.Empty }

    private companion object {
        const val TAG = "MelodyMusicBrainz"
        const val MAX_POLLS = 18
        const val POLL_INTERVAL_MS = 1_000L
    }
}

data class MusicBrainzUiFailure(val code: String, val message: String)

object MusicBrainzFailure {
    fun from(error: Throwable, stage: String = "search"): MusicBrainzUiFailure {
        var current: Throwable? = error
        while (current != null) {
            if (current is HttpException) return when (current.code()) {
                401, 403 -> MusicBrainzUiFailure("authorization", "Akses pencarian metadata ditolak. Login Admin kembali lalu coba lagi.")
                404 -> if (stage == "result_poll") {
                    MusicBrainzUiFailure(
                        "job_or_result_route_not_found",
                        "HTTP 404 saat membaca status job. Periksa route hasil dan job pencarian; ini bukan bukti MusicBrainz upstream 404.",
                    )
                } else {
                    MusicBrainzUiFailure(
                        "search_route_not_found",
                        "Endpoint pencarian MusicBrainz pada Supabase membalas HTTP 404. Periksa route/function; ini bukan bukti MusicBrainz upstream 404.",
                    )
                }
                in 500..599 -> MusicBrainzUiFailure("service_unavailable", "Layanan pencarian metadata sedang bermasalah. Coba lagi nanti.")
                else -> MusicBrainzUiFailure("http_${current.code()}", "Pencarian metadata gagal (HTTP ${current.code()}).")
            }
            if (current is IOException) {
                return MusicBrainzUiFailure("network", "Koneksi pencarian metadata gagal. Periksa jaringan lalu coba lagi.")
            }
            current = current.cause
        }
        return MusicBrainzUiFailure("request_failed", "Pencarian metadata belum dapat diproses.")
    }
}
