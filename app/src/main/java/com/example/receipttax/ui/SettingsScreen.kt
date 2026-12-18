package com.example.receipttax.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.receipttax.COLOR_CHOICES
import com.example.receipttax.ReceiptViewModel
import com.example.receipttax.Settings
import com.example.receipttax.data.Category

@Composable
fun SettingsScreen(vm: ReceiptViewModel, onBack: () -> Unit) {
    val s = vm.settings.data
    val update = vm.settings::update
    var confirmDeleteAll by remember { mutableStateOf(false) }

    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ ホーム", fontSize = 15.sp) }
        }
        Text("設定", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))

        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Section("分類（名前と枠の色）") {
                CategoryEditor(
                    name = s.entLabel,
                    defaultName = Category.ENTERTAINMENT.label,
                    color = s.entColor,
                    onName = { n -> update { it.copy(entLabel = n.take(12)) } },
                    onColor = { c -> update { it.copy(entColor = c) } },
                )
                CategoryEditor(
                    name = s.supLabel,
                    defaultName = Category.SUPPLIES.label,
                    color = s.supColor,
                    onName = { n -> update { it.copy(supLabel = n.take(12)) } },
                    onColor = { c -> update { it.copy(supColor = c) } },
                )
                Text(
                    "分類の名前は一覧と CSV に反映されます。名前を空にすると元の名前に戻ります。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Section("撮影") {
                SwitchRow("撮影の演出", "撮るたびに画面がフラッシュします", s.flashEffect) { v -> update { it.copy(flashEffect = v) } }
                SwitchRow("振動", "撮るたびに短く振動します", s.haptic) { v -> update { it.copy(haptic = v) } }
                Text("起動時の分類", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = s.startCategory == "LAST",
                        onClick = { update { it.copy(startCategory = "LAST") } },
                        label = { Text("前回の続き") },
                    )
                    Category.entries.forEach { c ->
                        FilterChip(
                            selected = s.startCategory == c.name,
                            onClick = { update { it.copy(startCategory = c.name) } },
                            label = { Text(s.labelOf(c)) },
                        )
                    }
                }
            }

            Section("経費の一覧") {
                Text("並び順", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !s.newestFirst,
                        onClick = { update { it.copy(newestFirst = false) } },
                        label = { Text("撮影が古い順") },
                    )
                    FilterChip(
                        selected = s.newestFirst,
                        onClick = { update { it.copy(newestFirst = true) } },
                        label = { Text("撮影が新しい順") },
                    )
                }
            }

            Section("書き出し") {
                OutlinedTextField(
                    value = s.csvPrefix,
                    onValueChange = { v -> update { it.copy(csvPrefix = v.take(30)) } },
                    label = { Text("CSV ファイル名の先頭") },
                    supportingText = { Text("例：${s.csvPrefix.ifBlank { "経費一覧" }}_20261218.csv") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Section("外観") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SYSTEM" to "端末に合わせる", "LIGHT" to "ライト", "DARK" to "ダーク").forEach { (key, label) ->
                        FilterChip(
                            selected = s.theme == key,
                            onClick = { update { it.copy(theme = key) } },
                            label = { Text(label) },
                        )
                    }
                }
            }

            Section("データ") {
                Text(
                    "撮影した画像は保存しません（読み取り後に自動で削除されます）。記録だけが端末内に残ります。",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { confirmDeleteAll = true }, shape = RoundedCornerShape(50)) {
                    Text("すべての記録を削除", color = MaterialTheme.colorScheme.error)
                }
            }

            OutlinedButton(
                onClick = { update { Settings() } },
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(bottom = 8.dp),
            ) { Text("設定を初期値に戻す") }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("すべての記録を削除しますか？") },
            text = { Text("日付・店名・金額などの記録がすべて消えます。元に戻せないので、先に CSV を書き出してください。") },
            confirmButton = {
                TextButton(onClick = { vm.deleteAllData(); confirmDeleteAll = false }) {
                    Text("削除する", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(24.dp), colors = cardColors(), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun CategoryEditor(
    name: String,
    defaultName: String,
    color: Long,
    onName: (String) -> Unit,
    onColor: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = onName,
            label = { Text("名前（初期値：$defaultName）") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            COLOR_CHOICES.forEach { (label, value) ->
                val selected = value == color
                Box(
                    Modifier
                        .size(38.dp)
                        .background(Color(value), CircleShape)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                            shape = CircleShape,
                        )
                        .clickable { onColor(value) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Text("✓", color = Color(0xFF1B2433), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
