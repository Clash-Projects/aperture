package com.aperture.app.ui.screens.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.data.preferences.UserPreferencesRepository
import com.aperture.app.domain.model.MangaPageAnimation
import com.aperture.app.domain.model.MangaReaderTheme
import com.aperture.app.domain.model.MangaReadingModePref
import com.aperture.app.domain.model.MangaSpreadMode
import com.aperture.app.domain.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MangaReaderViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val appLogger: AppLogger,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    fun logPageError(pageNumber: Int, url: String, error: Throwable?) {
        val reason = error?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" } ?: "unknown error"
        appLogger.w("MangaReader", "Page $pageNumber failed ($url): $reason")
    }

    fun setReadingMode(mode: MangaReadingModePref) = viewModelScope.launch {
        preferencesRepository.updateMangaReadingMode(mode.key)
    }

    fun setPageAnimation(animation: MangaPageAnimation) = viewModelScope.launch {
        preferencesRepository.updateMangaPageAnimation(animation.key)
    }

    fun setSpreadMode(spread: MangaSpreadMode) = viewModelScope.launch {
        preferencesRepository.updateMangaSpreadMode(spread.key)
    }

    fun setReaderTheme(theme: MangaReaderTheme) = viewModelScope.launch {
        preferencesRepository.updateMangaReaderTheme(theme.key)
    }

    fun setPageDim(dim: Float) = viewModelScope.launch {
        preferencesRepository.updateMangaPageDim(dim.coerceIn(0f, 0.55f))
    }

    fun setNovelFontSizeSp(sizeSp: Float) = viewModelScope.launch {
        preferencesRepository.updateNovelFontSizeSp(sizeSp.coerceIn(14f, 26f))
    }

    fun setNovelLineSpacing(spacingKey: String) = viewModelScope.launch {
        preferencesRepository.updateNovelLineSpacing(spacingKey)
    }
}
