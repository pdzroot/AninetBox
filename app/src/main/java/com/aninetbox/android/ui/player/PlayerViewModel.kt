package com.aninetbox.android.ui.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.aninetbox.android.core.AppContainer
import com.aninetbox.android.core.network.userMessage
import com.aninetbox.android.data.repository.AppSettings
import com.aninetbox.android.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/** A track that really exists in the current stream. */
data class TrackOption(val label: String, val group: TrackGroup, val index: Int, val selected: Boolean, val height: Int = 0)

data class PlayerUiState(
    val title: String = "",
    val label: String = "",
    val rating: String? = null,
    val year: Int? = null,
    val currentEpisodeId: String = "",
    val seasonNumber: Int = 1,
    val episodeNumber: Int = 1,
    val episodes: List<Episode> = emptyList(),
    val seasons: List<SeasonRef> = emptyList(),
    val activeSeasonId: String = "",
    val moreMovies: List<Content> = emptyList(),
    val playing: Boolean = false,
    val buffering: Boolean = true,
    val statusText: String = "Loading Servers...",
    val position: Long = 0,
    val duration: Long = 0,
    val error: String? = null,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val servers: List<String> = emptyList(),
    val manualServer: Int? = null,
    val selectedAudio: String = "ja",
    val video: List<TrackOption> = emptyList(),
    val audio: List<TrackOption> = emptyList(),
    val text: List<TrackOption> = emptyList(),
    val speed: Float = 1f,
)

class PlayerViewModel(
    context: Context,
    private val container: AppContainer,
    private val contentId: String,
    private val firstEpisodeId: String,
) : ViewModel() {
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(container.downloads.dataSourceFactory))
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    private val _state = MutableStateFlow(PlayerUiState())
    val state = _state.asStateFlow()

    private var settings = AppSettings()
    private var content: Content? = null
    private var episode: Episode? = null
    private var sources: List<VideoSource> = emptyList()
    private var activeSource = 0
    private var offlineItem: MediaItem? = null
    private var loadJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()

        override fun onTracksChanged(tracks: Tracks) {
            _state.update {
                it.copy(video = options(tracks, C.TRACK_TYPE_VIDEO), audio = options(tracks, C.TRACK_TYPE_AUDIO), text = options(tracks, C.TRACK_TYPE_TEXT))
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // Auto server: move to the next source and keep the position.
            if (_state.value.manualServer == null && activeSource < sources.lastIndex) {
                startSource(activeSource + 1, player.currentPosition)
            } else {
                val message = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "No internet connection."
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "This episode is unavailable on the server."
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "This video format is not supported."
                    else -> "Playback failed."
                }
                _state.update { it.copy(error = message, buffering = false) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                save()
                if (settings.autoNext && _state.value.hasNext) next()
            }
        }
    }

    init {
        player.addListener(listener)
        load(firstEpisodeId)
        viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                delay(500)
                refresh()
                if (++ticks % 10 == 0 && player.isPlaying) save()
            }
        }
    }

    private fun load(episodeId: String) {
        loadJob?.cancel()
        player.stop()
        player.clearMediaItems()
        _state.update { it.copy(buffering = true, error = null, statusText = "Loading Servers...") }
        loadJob = viewModelScope.launch {
            try {
                settings = container.settings.current()
                offlineItem = container.downloads.completedMediaItem(episodeId)
                val found = try {
                    container.content.details(contentId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A downloaded file stays playable even if its catalogue entry is gone.
                    offlineContent(episodeId) ?: throw e
                }
                val current = found.episodes.firstOrNull { it.id == episodeId }
                    ?: found.episodes.firstOrNull()
                    ?: error("Episode not found.")
                content = found
                episode = current
                val index = found.episodes.indexOf(current)
                val isStreamableSeries = contentId.startsWith("al-") || contentId.startsWith("tmdb-movie-") || contentId.startsWith("tmdb-tv-")
                // Show title, metadata, and episode grid immediately while the stream source resolves.
                _state.update {
                    PlayerUiState(
                        title = found.title,
                        label = container.library.episodeLabel(found, current),
                        rating = found.rating?.let { r -> "%.1f".format(r / 10f) },
                        year = found.year,
                        currentEpisodeId = current.id,
                        seasonNumber = current.season,
                        episodeNumber = current.number,
                        episodes = found.episodes,
                        seasons = found.seasons,
                        activeSeasonId = found.id,
                        buffering = true,
                        statusText = "Loading Servers...",
                        hasPrevious = found.episodes.getOrNull(index - 1)?.let { ep -> isStreamableSeries || ep.sources.isNotEmpty() } == true,
                        hasNext = found.episodes.getOrNull(index + 1)?.let { ep -> isStreamableSeries || ep.sources.isNotEmpty() } == true,
                        speed = settings.speed,
                    )
                }
                val isMovie = contentId.startsWith("tmdb-movie-") || contentId.startsWith("open-")
                if (isMovie) {
                    viewModelScope.launch {
                        val related = runCatching { container.content.trendingIndia("movie") }
                            .getOrDefault(emptyList())
                            .filter { it.id != contentId }
                            .take(12)
                        _state.update { it.copy(moreMovies = related) }
                    }
                }
                sources = when {
                    offlineItem != null -> listOf(VideoSource("Downloaded", ""))
                    current.sources.isNotEmpty() -> current.sources.filter { it.url.startsWith("https://") }
                    isStreamableSeries -> container.content.resolveEpisodeSources(contentId, current, _state.value.selectedAudio)
                    else -> emptyList()
                }
                if (sources.isEmpty()) error("No playable stream found for this episode.")
                _state.update { it.copy(servers = sources.map { s -> s.name }) }
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .clearOverrides()
                    .setMaxVideoSize(Int.MAX_VALUE, if (settings.quality > 0) settings.quality else Int.MAX_VALUE)
                    .setPreferredTextLanguage(if (settings.subtitles) settings.subtitleLanguage else null)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !settings.subtitles)
                    .build()
                player.setPlaybackSpeed(settings.speed)
                val saved = container.library.position(episodeId)
                val resume = saved?.takeIf { it.positionMs < it.durationMs * 0.95 }?.positionMs ?: 0L
                startSource(0, resume)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(buffering = false, error = e.userMessage()) }
            }
        }
    }

    private suspend fun offlineContent(episodeId: String): Content? {
        val item = container.library.downloads.first().firstOrNull { it.episodeId == episodeId } ?: return null
        return Content(
            id = item.contentId, title = item.title, type = ContentType.MY_VIDEO, poster = item.poster,
            episodes = listOf(Episode(episodeId, 1, 1, item.title)),
        )
    }

    private fun startSource(index: Int, position: Long) {
        activeSource = index
        val source = sources[index]
        val item = offlineItem ?: MediaItem.Builder()
            .setUri(source.url)
            .apply {
                if (source.isHls || source.url.contains(".m3u8", ignoreCase = true) || source.url.contains("/api/proxy/m3u8", ignoreCase = true)) {
                    setMimeType(MimeTypes.APPLICATION_M3U8)
                }
                if (source.subtitles.isNotEmpty()) {
                    setSubtitleConfigurations(
                        source.subtitles.map { sub ->
                            MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(sub.url))
                                .setLabel(sub.label)
                                .setLanguage(sub.language)
                                .setMimeType(if (sub.url.contains(".srt", ignoreCase = true)) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT)
                                .build()
                        },
                    )
                }
            }
            .build()
        _state.update { it.copy(error = null, buffering = true, statusText = "Preparing video...") }
        player.setMediaItem(item, position)
        player.prepare()
        player.play()
    }

    private fun refresh() {
        _state.update {
            it.copy(
                playing = player.isPlaying,
                buffering = it.error == null && (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE),
                position = player.currentPosition.coerceAtLeast(0),
                duration = player.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0,
            )
        }
    }

    private fun options(tracks: Tracks, type: Int): List<TrackOption> =
        tracks.groups.filter { it.type == type }.flatMap { group ->
            (0 until group.length).filter { group.isTrackSupported(it) }.map { i ->
                val format = group.getTrackFormat(i)
                val label = if (type == C.TRACK_TYPE_VIDEO) "${format.height}p"
                else format.label
                    ?: format.language?.takeIf { it != "und" }?.let { Locale.forLanguageTag(it).displayLanguage }
                    ?: "Track ${i + 1}"
                TrackOption(label, group.mediaTrackGroup, i, group.isTrackSelected(i), format.height)
            }
        }

    fun togglePlay() {
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        if (player.isPlaying) { player.pause(); save() } else player.play()
    }

    fun pause() { player.pause(); save() }
    fun seekTo(position: Long) = player.seekTo(position)
    fun rewind() = player.seekBack()
    fun forward() = player.seekForward()
    fun skipIntro() {
        val dur = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + 85_000L).coerceAtMost(dur))
    }

    fun retry() {
        val current = episode
        if (current == null || sources.isEmpty()) load(firstEpisodeId)
        else startSource(_state.value.manualServer ?: 0, player.currentPosition)
    }

    fun next() = step(1)
    fun previous() = step(-1)

    fun playEpisode(episodeId: String) {
        if (episodeId == episode?.id) return
        save()
        load(episodeId)
    }

    fun playOther(newContentId: String, newEpisodeId: String) {
        save()
        loadJob?.cancel()
        player.stop()
        player.clearMediaItems()
        val cached = _state.value.moreMovies.firstOrNull { it.id == newContentId }
        _state.update { it.copy(buffering = true, error = null, statusText = "Loading Servers...") }
        loadJob = viewModelScope.launch {
            try {
                // Reuse already-loaded movie metadata to avoid duplicate API calls and 429 rate limits.
                val found = cached ?: container.content.details(newContentId)
                val targetEp = found.episodes.firstOrNull { it.id == newEpisodeId } ?: found.episodes.firstOrNull() ?: error("Movie not found.")
                content = found
                episode = targetEp
                _state.update {
                    it.copy(
                        title = found.title,
                        label = found.type.label,
                        rating = found.rating?.let { r -> "%.1f".format(r / 10f) },
                        year = found.year,
                        currentEpisodeId = targetEp.id,
                        episodes = found.episodes,
                        moreMovies = it.moreMovies.filter { m -> m.id != newContentId },
                    )
                }
                val resolved = container.content.resolveEpisodeSources(newContentId, targetEp, _state.value.selectedAudio)
                if (resolved.isEmpty()) error("No playable stream found.")
                sources = resolved
                _state.update { it.copy(servers = resolved.map { s -> s.name }, manualServer = null) }
                startSource(0, 0L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(buffering = false, error = e.userMessage()) }
            }
        }
    }

    /** Switches to another AniList season (different contentId) and updates the episode grid. */
    fun selectSeason(seasonContentId: String) {
        if (seasonContentId == _state.value.activeSeasonId) return
        viewModelScope.launch {
            runCatching {
                val seasonContent = container.content.details(seasonContentId)
                _state.update {
                    it.copy(
                        episodes = seasonContent.episodes,
                        seasons = seasonContent.seasons.ifEmpty { it.seasons },
                        activeSeasonId = seasonContent.id,
                    )
                }
            }
        }
    }

    fun toggleList() {
        val c = content ?: return
        viewModelScope.launch {
            val saved = container.library.myList.first().any { it.contentId == c.id }
            container.library.toggleList(c, saved)
        }
    }

    fun downloadCurrent(context: Context, audioCode: String = _state.value.selectedAudio, selectedQuality: Int = 0) {
        val c = content ?: return
        val e = episode ?: return
        viewModelScope.launch {
            val quality = if (selectedQuality > 0) selectedQuality else container.settings.current().quality
            val resolved = if (audioCode != _state.value.selectedAudio &&
                (contentId.startsWith("al-") || contentId.startsWith("tmdb-movie-") || contentId.startsWith("tmdb-tv-"))
            ) {
                runCatching { container.content.resolveEpisodeSources(contentId, e, audioCode) }.getOrNull()
            } else null
            val url = resolved?.firstOrNull { it.url.startsWith("https://") }?.url
                ?: sources.getOrNull(activeSource)?.url?.takeIf { it.startsWith("https://") }
                ?: sources.firstOrNull { it.url.startsWith("https://") }?.url
                ?: return@launch
            container.library.saveDownload(c, e)
            android.widget.Toast.makeText(context, "Starting download…", android.widget.Toast.LENGTH_SHORT).show()
            container.downloads.start(e.id, url, quality) { message ->
                container.scope.launch { container.library.deleteDownload(e.id) }
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun step(offset: Int) {
        val episodes = content?.episodes ?: return
        val target = episodes.getOrNull(episodes.indexOf(episode) + offset) ?: return
        save()
        load(target.id)
    }

    /** Switches audio language (ja, en, hi, ta, te) and re-resolves the current episode stream. */
    fun selectAudio(audioCode: String) {
        if (audioCode == _state.value.selectedAudio) return
        val current = episode ?: return
        val pos = player.currentPosition.coerceAtLeast(0)
        _state.update { it.copy(selectedAudio = audioCode, buffering = true, error = null, statusText = "Switching audio...") }
        // Tell ExoPlayer to prefer the selected audio track on multi-audio HLS streams.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(audioCode)
            .build()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val resolved = container.content.resolveEpisodeSources(contentId, current, audioCode)
                if (resolved.isEmpty()) error("No stream available for this audio language.")
                sources = resolved
                _state.update { it.copy(servers = resolved.map { s -> s.name }, manualServer = null) }
                startSource(0, pos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(buffering = false, error = e.userMessage()) }
            }
        }
    }

    /** null = automatic. */
    fun selectServer(index: Int?) {
        _state.update { it.copy(manualServer = index) }
        startSource(index ?: 0, player.currentPosition)
    }

    fun setSpeed(speed: Float) {
        player.setPlaybackSpeed(speed)
        _state.update { it.copy(speed = speed) }
    }

    fun selectTrack(option: TrackOption) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(option.group.type, false)
            .setOverrideForType(TrackSelectionOverride(option.group, option.index))
            .build()
    }

    fun autoQuality() {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
            .build()
    }

    fun subtitlesOff() {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    private fun save() {
        val c = content ?: return
        val e = episode ?: return
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: return
        val position = player.currentPosition
        if (position <= 0) return
        // App scope, so the last save survives leaving the screen.
        container.scope.launch { container.library.saveProgress(c, e, position, duration) }
    }

    override fun onCleared() {
        save()
        player.removeListener(listener)
        player.release()
    }
}
