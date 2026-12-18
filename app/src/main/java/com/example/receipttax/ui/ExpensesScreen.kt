package com.example.receipttax.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.receipttax.ReceiptViewModel
import com.example.receipttax.Settings
import com.example.receipttax.data.Category
import com.example.receipttax.data.Receipt
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

private val RED = Color(0xFFD32F2F)

private fun validDate(s: String) = try {
    LocalDate.parse(s); true
} catch (e: Exception) {
    false
}

private fun yenMark(n: Int) = String.format(Locale.JAPAN, "¥%,d", n)

@Composable
fun ExpensesScreen(vm: ReceiptViewModel, onBack: () -> Unit) {
    val all by vm.receipts.collectAsState()
    val settings = vm.settings.data
    val receipts = if (settings.newestFirst) all.asReversed() else all
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val ok = vm.writeCsv(uri)
            Toast.makeText(context, if (ok) "CSVを保存しました" else "保存に失敗しました", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ ホーム", fontSize = 15.sp) }
        }
        Text("経費", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Summary(all, settings) }
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = { saveLauncher.launch(vm.csvFileName()) },
                        enabled = all.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                    ) { Text("CSVを保存") }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val intent = vm.buildShareIntent()
                                if (intent != null) context.startActivity(Intent.createChooser(intent, "CSVを共有"))
                                else Toast.makeText(context, "書き出しに失敗しました", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = all.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                    ) { Text("共有") }
                }
            }
            if (all.isEmpty()) {
                item {
                    Text(
                        "まだ記録がありません。ホームの「撮影」からレシートを撮影してください。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else {
                item {
                    Text(
                        "タップすると詳細を開いて、編集・メモ・削除ができます。赤い項目は読み取りに自信がありません。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            items(receipts, key = { it.id }) { r ->
                ReceiptRow(r = r, settings = settings, onClick = { selectedId = r.id })
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    val selected = all.firstOrNull { it.id == selectedId }
    if (selected != null) {
        DetailDialog(
            r = selected,
            settings = settings,
            onChange = vm::update,
            onDelete = { vm.delete(selected); selectedId = null },
            onClose = { selectedId = null },
        )
    }
}

@Composable
private fun Summary(receipts: List<Receipt>, settings: Settings) {
    val pending = receipts.count { !it.ocrDone }
    val needsCheck = receipts.count { it.ocrDone && (it.dateLow || it.storeLow || it.amountLow) }
    Card(shape = RoundedCornerShape(24.dp), colors = cardColors(), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Category.entries.forEach { c ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.padding(end = 10.dp).size(12.dp).background(settings.colorOf(c), CircleShape))
                        Text(settings.labelOf(c))
                    }
                    Text(yen(receipts.filter { it.category == c.name }.sumOf { it.amount ?: 0 }))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("合計（${receipts.size}件）", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(yen(receipts.sumOf { it.amount ?: 0 }), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            if (pending > 0) Text("読み取り中：${pending}件", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (needsCheck > 0) Text("要確認：${needsCheck}件", fontSize = 12.sp, color = RED)
        }
    }
}

/** 1 行の横長表示：日付・店名・金額。 */
@Composable
private fun ReceiptRow(r: Receipt, settings: Settings, onClick: () -> Unit) {
    val ok = MaterialTheme.colorScheme.onSurface
    val dateColor = if (r.ocrDone && (r.dateLow || !validDate(r.date))) RED else ok
    val storeColor = if (r.ocrDone && (r.storeLow || r.store.isBlank())) RED else ok
    val amountColor = if (r.ocrDone && (r.amountLow || r.amount == null)) RED else ok

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(settings.colorOf(Category.fromName(r.category)), CircleShape))
            Spacer(Modifier.width(10.dp))
            if (!r.ocrDone) {
                Text("読み取り中…", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    if (r.date.isBlank()) "日付なし" else r.date.replace("-", "/"),
                    fontSize = 12.sp,
                    color = dateColor,
                    maxLines = 1,
                    modifier = Modifier.width(76.dp),
                )
                Text(
                    r.store.ifBlank { "店名なし" },
                    fontSize = 15.sp,
                    color = storeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Text(
                    r.amount?.let(::yenMark) ?: "金額なし",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = amountColor,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/** タップで開く詳細。編集・メモ・削除ができる。 */
@Composable
private fun DetailDialog(
    r: Receipt,
    settings: Settings,
    onChange: (Receipt) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    // 読み取り完了時に入力欄を最新の結果で作り直す
    var date by remember(r.id, r.ocrDone) { mutableStateOf(r.date) }
    var store by remember(r.id, r.ocrDone) { mutableStateOf(r.store) }
    var amount by remember(r.id, r.ocrDone) { mutableStateOf(r.amount?.toString() ?: "") }
    var memo by remember(r.id, r.ocrDone) { mutableStateOf(r.memo) }
    var category by remember(r.id, r.ocrDone) { mutableStateOf(Category.fromName(r.category)) }
    var dateLow by remember(r.id, r.ocrDone) { mutableStateOf(r.dateLow) }
    var storeLow by remember(r.id, r.ocrDone) { mutableStateOf(r.storeLow) }
    var amountLow by remember(r.id, r.ocrDone) { mutableStateOf(r.amountLow) }
    var showText by remember(r.id) { mutableStateOf(false) }
    var confirmDelete by remember(r.id) { mutableStateOf(false) }

    fun save() = onChange(
        r.copy(
            date = date, store = store, amount = amount.toIntOrNull(), category = category.name, memo = memo,
            dateLow = dateLow, storeLow = storeLow, amountLow = amountLow,
        ),
    )

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = cardColors(),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("詳細", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text("閉じる") }
                }
                if (!r.ocrDone) {
                    Text("読み取り中です。少しお待ちください。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Category.entries.forEach { c ->
                            FilterChip(
                                selected = category == c,
                                onClick = { category = c; save() },
                                label = { Text(settings.labelOf(c)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = settings.colorOf(c).copy(alpha = 0.45f),
                                ),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it.take(10); dateLow = false; save() },
                        label = { Text("日付（例 2026-12-18）") },
                        isError = dateLow || !validDate(date),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = store,
                        onValueChange = { store = it; storeLow = false; save() },
                        label = { Text("店名") },
                        isError = storeLow || store.isBlank(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter(Char::isDigit).take(9); amountLow = false; save() },
                        label = { Text("金額（円）") },
                        isError = amountLow || amount.isEmpty(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = memo,
                        onValueChange = { memo = it; save() },
                        label = { Text("メモ（相手・目的など自由に）") },
                        minLines = 3,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!r.ocrText.isNullOrBlank()) {
                        TextButton(onClick = { showText = !showText }) {
                            Text(if (showText) "読み取った文字を隠す" else "読み取った文字を見る（確認用）")
                        }
                        if (showText) {
                            SelectionContainer {
                                Text(
                                    r.ocrText,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = { confirmDelete = true }) { Text("この記録を削除", color = RED) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("この記録を削除しますか？") },
            text = { Text("元に戻せません。") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("削除する", color = RED) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("キャンセル") } },
        )
    }
}
