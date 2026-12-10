package com.example.lumiere.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.lumiere.chat.ChatViewModel
import com.example.lumiere.ui.components.*
import com.example.lumiere.ui.theme.*

@Composable
fun LumiereCompanionScreen(
    onOpenMenu: () -> Unit = {},
    onNavigateSettings: (() -> Unit)? = null,
    chat: ChatViewModel = viewModel()
) {
    val handleOpenMenu = onNavigateSettings ?: onOpenMenu
    var isListening by remember { mutableStateOf(false) }
    val selectedMood = chat.mood
    val pending = chat.pending
    val listState = rememberLazyListState()
    val history = chat.history
    LaunchedEffect(chat.model, history.size, pending) {
        // The first two list items are the orb and the welcome message.
        val lastMessage = 1 + history.size * 2 + if (pending != null) 1 else 0
        if (lastMessage > 1) listState.animateScrollToItem(lastMessage) else listState.scrollToItem(0)
    }

    if (chat.showModels) ModelPicker(chat)

    Scaffold(
        containerColor = BackgroundCanvas,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Subtle Persona Indicator with Seraphic beacon
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .shadow(2.dp, CircleShape, spotColor = Color(0x14191B23))
                            .background(SurfaceContainerLowest, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .background(
                                    if (isListening) SunrisePeach else PrimaryContainer,
                                    CircleShape
                                )
                        )
                    }
                    Column {
                        Text(
                            text = "Lumière",
                            style = MaterialTheme.typography.labelLarge,
                            color = DeepSlate
                        )
                        Text(
                            text = if (isListening) "Listening intently" else "Seraphic Presence",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedTypography
                        )
                    }
                }

                FilledTonalButton(
                    onClick = chat::openModels,
                    enabled = pending == null,
                    contentPadding = PaddingValues(start = 14.dp, end = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = SoftIrisSurface, contentColor = PrimaryDark
                    )
                ) {
                    Text(chat.model.label)
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Switch model")
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = handleOpenMenu,
                    modifier = Modifier
                        .size(40.dp)
                        .background(SurfaceContainerLowest, CircleShape)
                        .shadow(2.dp, CircleShape, spotColor = Color(0x0A191B23))
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Menu",
                        tint = OnSurfaceVariant
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // Center Stage: Scrollable conversation with Radiant Orb hero header
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item {
                    // Center Stage: Radiant Ambient Orb
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RadiantAmbientOrb(
                            isListening = isListening,
                            mood = selectedMood
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Breathing Resonance Wave
                        ResonanceWave(
                            isListening = isListening,
                            cadenceSpeed = if (isListening) 1.5f else 1.0f,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = if (isListening) "Lumière is listening..." else "Lumière is in tranquil resonance",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnSurfaceVariant
                        )
                    }
                }

                item {
                    LumiereBubble("Welcome to your sanctuary. I am here with you. How does your heart feel today?")
                }
                items(history.size * 2) { index ->
                    val turn = history[index / 2]
                    if (index % 2 == 0) UserBubble(turn.question) else LumiereBubble(turn.answer)
                }
                if (pending != null) {
                    item { UserBubble(pending) }
                }
            }

            // Bottom Section: Mood Selectors and Floating Input Dock
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                // Interactive Mood Selector Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    listOf("Calm", "Ideas", "Languages", "Reflect").forEach { mood ->
                        LumiereChip(
                            text = mood,
                            isSelected = selectedMood == mood,
                            onClick = { chat.mood = mood }
                        )
                    }
                }

                chat.error?.let { error ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = error,
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = chat::send) { Text("Retry") }
                    }
                }
                InputDock(
                    value = chat.draft,
                    onValueChange = chat::edit,
                    onSend = chat::send,
                    isSending = pending != null,
                    isListening = isListening,
                    onToggleListen = { isListening = !isListening },
                    onAttach = null
                )
            }
        }
    }
}
