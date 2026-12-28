package com.aperture.app.ui.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.app.data.preferences.AddonWatchHistoryRepository
import com.aperture.app.data.preferences.UserPreferencesRepository
import com.aperture.app.data.repository.LibraryRepository
import com.aperture.app.domain.model.MediaCategory
import com.aperture.app.domain.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EmbedPlayerViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val addonWatchHistoryRepository: AddonWatchHistoryRepository,
    preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    fun saveProgress(
        payload: EmbedPlaybackPayload,
        episode: Int,
        positionMs: Long,
        durationMs: Long,
    ) {
        if (payload.animeId.isBlank()) return
        val cleanEpisode = episode.coerceAtLeast(1)
        val cleanPos = positionMs.coerceAtLeast(0L)
        val cleanDur = durationMs.coerceAtLeast(0L)
        val subjectId = AddonWatchHistoryRepository.embedSubjectId(payload.addonId, payload.animeId)
        val sourceId = payload.sourceItemId.ifBlank { payload.animeId }
        viewModelScope.launch {
            if (payload.addonId.isNotBlank()) {
                addonWatchHistoryRepository.recordAttribution(
                    subjectId = subjectId,
                    addonId = payload.addonId,
                    sourceItemId = sourceId,
                    sourceDetailPath = payload.animeId,
                )
            }
            libraryRepository.saveWatchProgress(
                subjectId = subjectId,
                detailPath = payload.animeId,
                title = payload.title.ifBlank { "Episode $cleanEpisode" },
                posterUrl = payload.posterUrl,
                backdropUrl = payload.backdropUrl.ifBlank { payload.posterUrl },
                categoryValue = MediaCategory.ANIME.subjectTypeValue,
                season = 1,
                episode = cleanEpisode,
                positionMs = cleanPos,
                durationMs = cleanDur,
            )
        }
    }
}
