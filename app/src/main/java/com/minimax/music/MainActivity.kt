package com.minimax.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.minimax.music.api.LlmApi
import com.minimax.music.api.MiniMaxApi
import com.minimax.music.data.HistoryStore
import com.minimax.music.data.SettingsStore
import com.minimax.music.ui.GenerateScreen
import com.minimax.music.ui.HistoryScreen
import com.minimax.music.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
fun App() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val settings = remember { SettingsStore(context.applicationContext) }
    val history = remember { HistoryStore(context.applicationContext) }
    val llmClient = remember { LlmApi.newClient() }
    val minimaxClient = remember { MiniMaxApi() }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // 供"再次生成"回填的配置（跨 Tab 传递）
    var reuseRequest by remember { mutableStateOf<HistoryStore.Record?>(null) }

    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(
        primary = Color(0xFF7C4DFF),
        secondary = Color(0xFFB388FF),
    )) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Text("🎵", fontSize = 18.sp) },
                        label = { Text("生成") },
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Text("🕘", fontSize = 18.sp) },
                        label = { Text("历史") },
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Text("⚙️", fontSize = 18.sp) },
                        label = { Text("设置") },
                    )
                }
            }
        ) { innerPadding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
            ) {
                when (tab) {
                    0 -> GenerateScreen(
                        settings = settings,
                        history = history,
                        llmClient = llmClient,
                        minimaxClient = minimaxClient,
                        reuse = reuseRequest,
                        onReuseConsumed = { reuseRequest = null },
                    )
                    1 -> HistoryScreen(
                        history = history,
                        onReuse = { rec ->
                            reuseRequest = rec
                            tab = 0
                        },
                    )
                    else -> SettingsScreen(settings)
                }
            }
        }
    }
}
