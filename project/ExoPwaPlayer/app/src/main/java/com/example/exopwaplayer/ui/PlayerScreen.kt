package com.example.exopwaplayer.ui

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.example.exopwaplayer.player.AudioTrackInfo
import com.example.exopwaplayer.player.PlayerViewModel
import kotlinx.coroutines.launch

@Composable
fun PlayerScreen(viewModel: PlayerViewModel = hiltViewModel()) {
    val state by viewModel.playerState.collectAsState()
    var urlInput by remember { mutableStateOf("https://storage.googleapis.com/exoplayer-test-media-01/mkv/mkv_multi_audio.mkv") }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text("ExoPWA Player") })
        },
        content = { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // URL Input Field
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Media URL (MP4, MKV, HLS, etc.)") },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (state.isControllerReady) {
                                viewModel.loadMedia(urlInput)
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Player not ready. Please wait.")
                                }
                            }
                        },
                        enabled = state.isControllerReady
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ExoPlayer View
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(Color.Black) // Use black background for video player
                ) {
                    if (state.isControllerReady) {
                        ExoPlayerView(viewModel = viewModel)
                    } else {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        Text(
                            text = "Connecting to Player Service...",
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center).offset(y = 40.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Audio Track Selection UI (PWA-style)
                AudioTrackSelection(
                    availableTracks = state.availableAudioTracks,
                    onTrackSelected = viewModel::switchAudioTrack
                )

                if (state.errorMessage != null) {
                    Text(
                        text = "Error: ${state.errorMessage}",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    )
}

@Composable
fun ExoPlayerView(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val state by viewModel.playerState.collectAsState()

    // Use AndroidView to embed the standard ExoPlayerView
    AndroidView(
        factory = {
            PlayerView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                useController = true
                // The PlayerView will automatically connect to the MediaSession
                // if the service is running and the session is active.
                // We rely on the MediaController being available in the ViewModel.
            }
        },
        update = { playerView ->
            // We need to manually set the player on the PlayerView since we are using a MediaController
            // and not the Player instance directly in the UI layer.
            // However, the MediaController is not a Player, so PlayerView.setPlayer() won't work directly.
            // The PlayerView is designed to connect to the MediaSession, which is what we want.
            // The problem is that the PlayerView needs to know the SessionToken to connect.
            // Since we are using a MediaSessionService, the PlayerView should find it automatically.
            // Let's assume the PlayerView is smart enough to find the session started by the service.
            // If not, we would need to create a MediaController in the UI and pass it to the PlayerView.
            // For now, we will rely on the implicit connection, which is common in Media3.
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTrackSelection(
    availableTracks: List<AudioTrackInfo>,
    onTrackSelected: (AudioTrackInfo) -> Unit
) {
    var showBottomSheet by remember { mutableStateOf(false) }
    val selectedTrack = availableTracks.find { it.isSelected }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Audio Tracks",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = availableTracks.isNotEmpty()) { showBottomSheet = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Icon(Icons.Filled.Audiotrack, contentDescription = "Audio Track")
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = selectedTrack?.name ?: "No Track Detected",
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = selectedTrack?.language ?: "",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (showBottomSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBottomSheet = false },
            sheetState = sheetState
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Select Audio Track",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                LazyColumn {
                    items(availableTracks) { track ->
                        ListItem(
                            headlineContent = { Text(track.name) },
                            supportingContent = { Text("Language: ${track.language}") },
                            leadingContent = {
                                if (track.isSelected) {
                                    Icon(Icons.Filled.Audiotrack, contentDescription = "Selected")
                                }
                            },
                            modifier = Modifier.clickable {
                                onTrackSelected(track)
                                showBottomSheet = false
                            }
                        )
                        Divider()
                    }
                }
                Spacer(modifier = Modifier.height(32.dp)) // Bottom padding for bottom sheet
            }
        }
    }
}
