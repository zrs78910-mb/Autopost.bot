package com.example.exopwaplayer.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@OptIn(UnstableApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val mediaControllerFuture: ListenableFuture<MediaController>
) : ViewModel() {

    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState

    private var mediaController: MediaController? = null

    init {
        viewModelScope.launch {
            try {
                mediaController = mediaControllerFuture.await()
                mediaController?.addListener(playerListener)
                _playerState.update { it.copy(isControllerReady = true) }
            } catch (e: Exception) {
                Timber.e(e, "Failed to get MediaController")
                _playerState.update { it.copy(errorMessage = "Failed to connect to player service: ${e.message}") }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onTracksChanged(tracks: Tracks) {
            val audioTracks = tracks.groups
                .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
                .flatMap { trackGroup ->
                    (0 until trackGroup.length).mapNotNull { trackIndex ->
                        if (trackGroup.getTrackFormat(trackIndex).selectionFlags and C.SELECTION_FLAG_DEFAULT != 0) {
                            // Skip default tracks if we only want to list non-default ones, but for now list all
                        }
                        if (trackGroup.getTrackFormat(trackIndex).selectionFlags and C.SELECTION_FLAG_FORCED != 0) {
                            // Skip forced tracks
                        }

                        val format = trackGroup.getTrackFormat(trackIndex)
                        val name = format.label ?: format.language ?: "Track ${trackIndex + 1}"
                        val isSelected = trackGroup.isSelected(trackIndex)

                        AudioTrackInfo(
                            id = trackGroup.mediaTrackGroup.id,
                            name = name,
                            language = format.language ?: "Unknown",
                            groupIndex = tracks.groups.indexOf(trackGroup),
                            trackIndexInGroup = trackIndex,
                            isSelected = isSelected
                        )
                    }
                }

            _playerState.update {
                it.copy(
                    availableAudioTracks = audioTracks,
                    currentTracks = tracks
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _playerState.update { it.copy(playbackState = playbackState) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playerState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            Timber.e(error, "Player error: ${error.message}")
            _playerState.update { it.copy(errorMessage = "Playback Error: ${error.message}") }
        }
    }

    fun loadMedia(url: String) {
        mediaController?.loadMedia(url)
    }

    fun switchAudioTrack(trackInfo: AudioTrackInfo) {
        // The NextPlayer logic uses a simplified index based on the filtered list of track groups.
        // We need to find the correct index in the filtered list.
        val trackGroupIndex = playerState.value.currentTracks?.groups?.indexOfFirst {
            it.mediaTrackGroup.id == trackInfo.id
        } ?: -1

        if (trackGroupIndex != -1) {
            // The NextPlayer extension function `switchTrack` expects the index of the track group
            // in the filtered list, and it handles the selection logic internally.
            // Since we are reusing the extension function, we need to pass the index of the track group.
            // The NextPlayer's TrackSelectionDialogFragment logic was:
            /*
            val audioTracks = tracks.groups
                .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
            ...
            setSingleChoiceItems(
                arrayOf(*trackNames, getString(R.string.disable)),
                selectedTrackIndex,
            ) { dialog, trackIndex ->
                onTrackSelected(trackIndex.takeIf { it < trackNames.size } ?: -1)
                dialog.dismiss()
            }
            */
            // The `switchTrack` extension function in PlayerService.kt is designed to work with the index
            // of the track group in the *filtered* list of track groups of the given type.
            // Let's simplify the ViewModel's track switching to use the index in the filtered list.

            val audioTrackGroups = playerState.value.currentTracks?.groups
                ?.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
                ?: emptyList()

            val indexInFilteredList = audioTrackGroups.indexOfFirst {
                it.mediaTrackGroup.id == trackInfo.id
            }

            if (indexInFilteredList != -1) {
                mediaController?.switchTrack(C.TRACK_TYPE_AUDIO, indexInFilteredList)
            } else {
                Timber.e("Could not find track group for ID: ${trackInfo.id}")
            }
        }
    }

    fun togglePlayPause() {
        mediaController?.let {
            if (it.isPlaying) it.pause() else it.play()
        }
    }

    override fun onCleared() {
        super.onCleared()
        mediaController?.removeListener(playerListener)
        // Note: We don't release the controller here as it's a singleton and the service manages the player lifecycle.
    }
}

data class PlayerState(
    val isControllerReady: Boolean = false,
    val playbackState: Int = Player.STATE_IDLE,
    val isPlaying: Boolean = false,
    val availableAudioTracks: List<AudioTrackInfo> = emptyList(),
    val currentTracks: Tracks? = null,
    val errorMessage: String? = null
)

data class AudioTrackInfo(
    val id: String,
    val name: String,
    val language: String,
    val groupIndex: Int,
    val trackIndexInGroup: Int,
    val isSelected: Boolean
)
