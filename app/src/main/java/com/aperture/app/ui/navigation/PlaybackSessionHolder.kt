package com.aperture.app.ui.navigation

import com.aperture.app.ui.screens.details.PlaybackLaunchPayload
import com.aperture.app.ui.screens.player.EmbedPlaybackPayload
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackSessionHolder @Inject constructor() {
    @Volatile
    var currentPayload: PlaybackLaunchPayload? = null

    @Volatile
    var currentEmbedPayload: EmbedPlaybackPayload? = null
}
