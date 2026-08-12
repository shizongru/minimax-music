package com.minimax.music.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimax.music.data.HistoryStore

/**
 * 历史页：完整配置列表，永不自动删除。
 * 点击条目查看详情 / 复用配置；可单条删除或清空（带确认）。
 */
@Composable
fun HistoryScreen(
    history: HistoryStore,
    onReuse: (HistoryStore.Record) -> Unit,
) {
    var detail by remember { mutableStateOf<HistoryStore.Record?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<HistoryStore.Record?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "历史记录（${history.records.size} 条）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (history.records.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text("清空全部", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Text(
            "记录永不自动删除，除非你手动清理",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(8.dp))

        if (history.records.isEmpty()) {
            Text(
                "还没有记录。生成一次音乐后，你的想法、参数、歌词都会存在这里。",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 32.dp),
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(history.records, key = { it.ts }) { rec ->
                    HistoryItem(rec, onClick = { detail = rec }, onDelete = { confirmDelete = rec })
                }
            }
        }
    }

    // 详情弹窗
    detail?.let { rec ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(rec.idea.ifBlank { "（无想法）" }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🕐 ${formatTs(rec.ts)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    Text("状态：${statusLabel(rec.status)}", fontSize = 13.sp)
                    Text("模型 ${rec.model} · ${rec.sampleRate}Hz · ${rec.format} · ${durationLabel(rec.duration)} · ${if (rec.instrumental) "纯音乐" else "带歌词"}", fontSize = 12.sp)
                    if (rec.userLyrics.isNotBlank()) {
                        Text("我的歌词（精简前）：", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(rec.userLyrics, fontSize = 12.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    }
                    Text("精简后 Prompt：", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(rec.prompt, fontSize = 12.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    if (!rec.instrumental && rec.lyrics.isNotBlank()) {
                        Text("精简后歌词：", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(rec.lyrics, fontSize = 12.sp, maxLines = 8, overflow = TextOverflow.Ellipsis)
                    }
                    if (rec.error.isNotBlank()) {
                        Text("错误：${rec.error}", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { confirmDelete = rec; detail = null }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { onReuse(rec); detail = null }) {
                        Text("再次生成")
                    }
                    TextButton(onClick = { detail = null }) { Text("关闭") }
                }
            },
        )
    }

    // 单条删除确认
    confirmDelete?.let { rec ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("删除这条记录？") },
            text = { Text("「${rec.idea.take(20)}…」将被删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    history.delete(rec.ts)
                    confirmDelete = null
                    detail = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("取消") }
            },
        )
    }

    // 清空确认
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空全部记录？") },
            text = { Text("共 ${history.records.size} 条记录将被删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    history.clear()
                    confirmClear = false
                }) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun HistoryItem(
    rec: HistoryStore.Record,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable { onClick() }) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    rec.idea.ifBlank { "（无想法）" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "🕐 ${formatTs(rec.ts)}  ${statusLabel(rec.status)}  ${rec.model}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            TextButton(onClick = onDelete) { Text("✕", color = MaterialTheme.colorScheme.outline) }
        }
    }
}

fun statusLabel(status: String): String = when (status) {
    "success" -> "✅ 已生成"
    "failed" -> "❌ 失败"
    else -> "⏸ 已出参数"
}

fun durationLabel(d: String): String = when (d) {
    "short" -> "短歌"
    "long" -> "长歌"
    else -> "标准"
}
