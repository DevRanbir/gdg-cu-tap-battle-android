package org.gdgcu.tapbattle

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.gdgcu.tapbattle.data.PlayerScore

private enum class Tab(val label: String) { Play("Play"), Board("Leaderboard"), Settings("Settings") }

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<GameViewModel>()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.start()
        setContent {
            MaterialTheme {
                val state by viewModel.state.collectAsState()
                var tab by remember { mutableStateOf(Tab.Play) }
                var showReset by remember { mutableStateOf(false) }
                val snackbar = remember { SnackbarHostState() }
                val haptic = LocalHapticFeedback.current
                LaunchedEffect(state.tapCount) {
                    if (state.tapCount > 0 && state.tapCount % 50 == 0) snackbar.showSnackbar("${state.tapCount} taps! Keep going!")
                }
                if (showReset) AlertDialog(
                    onDismissRequest = { showReset = false },
                    title = { Text("Reset your score?") },
                    text = { Text("Your shared room score will return to zero.") },
                    confirmButton = { TextButton(onClick = { viewModel.resetScore(); showReset = false }) { Text("Reset") } },
                    dismissButton = { TextButton(onClick = { showReset = false }) { Text("Cancel") } },
                )
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("GDG Tap Battle") },
                            actions = {
                                if (tab == Tab.Board) IconButton(onClick = viewModel::refreshNow) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh leaderboard")
                                }
                            },
                        )
                    },
                    snackbarHost = { SnackbarHost(snackbar) },
                    bottomBar = {
                        NavigationBar {
                            Tab.entries.forEach { item ->
                                NavigationBarItem(
                                    selected = tab == item,
                                    onClick = { tab = item },
                                    icon = { Icon(when (item) { Tab.Play -> Icons.Default.TouchApp; Tab.Board -> Icons.Default.EmojiEvents; Tab.Settings -> Icons.Default.Settings }, item.label) },
                                    label = { Text(item.label) },
                                )
                            }
                        }
                    },
                ) { inset ->
                    Box(Modifier.fillMaxSize().padding(inset).padding(20.dp)) {
                        when (tab) {
                            Tab.Play -> PlayScreen(state, onTap = {
                                if (state.hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.tap()
                            })
                            Tab.Board -> LeaderboardScreen(state.leaderboard, state.connectionMessage)
                            Tab.Settings -> SettingsScreen(state, viewModel::updateNickname, viewModel::updateRoom, viewModel::setHaptics) { showReset = true }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayScreen(state: GameUiState, onTap: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("ROOM  ${state.roomCode.uppercase()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text(state.nickname.ifBlank { "Tapper" }, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(28.dp))
        Text(state.tapCount.toString(), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Black)
        Text("TAPS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(26.dp))
        FilledTonalButton(onClick = onTap, modifier = Modifier.size(220.dp), shape = CircleShape) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.TouchApp, null, Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text("TAP!", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("${state.tapsPerSecond} taps / sec", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(20.dp))
        Text(state.connectionMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LeaderboardScreen(scores: List<PlayerScore>, connection: String) {
    Column(Modifier.fillMaxSize()) {
        Text("Live room standings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(connection, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
        if (scores.isEmpty()) {
            Card(Modifier.fillMaxWidth()) { Text("No players yet. Be the first to tap!", Modifier.padding(20.dp)) }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(scores, key = { _, item -> item.playerId }) { index, player ->
                Card(colors = CardDefaults.cardColors(containerColor = if (index == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.size(42.dp))
                        Column(Modifier.weight(1f)) {
                            Text(player.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Updated just now", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(player.score.toString(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(state: GameUiState, onName: (String) -> Unit, onRoom: (String) -> Unit, onHaptics: (Boolean) -> Unit, onReset: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Make it yours", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("These starter controls are ready for your AI Studio redesign.", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(state.nickname, onName, Modifier.fillMaxWidth(), label = { Text("Nickname") }, singleLine = true)
        OutlinedTextField(state.roomCode, onRoom, Modifier.fillMaxWidth(), label = { Text("Battle room code") }, supportingText = { Text("Everyone must enter the same room code.") }, singleLine = true)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Haptics", fontWeight = FontWeight.SemiBold)
                Text("Vibrate on every tap", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = state.hapticsEnabled, onCheckedChange = onHaptics)
        }
        Text("Accent color", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFF9AB00), Color(0xFFEA4335)).forEach { color ->
                Box(Modifier.size(38.dp).clip(CircleShape).background(color))
            }
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = onReset, modifier = Modifier.fillMaxWidth()) { Text("Reset score") }
    }
}
