package com.example.receipttax.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.receipttax.ReceiptViewModel
import com.example.receipttax.data.Category
import com.example.receipttax.data.Receipt
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RED = Color(0xFFD32F2F)

private fun yen(n: Int) = String.format(Locale.JAPAN, "%,d 円", n)

private fun validDate(s: String) = try {
    LocalDate.parse(s); true
} catch (e: Exception) {
    false
}

@Composable
fun ListScreen(vm: ReceiptViewModel, onBackToCamera: () -> Unit) {
    val receipts by vm.receipts.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmClearImages by remember { mutableStateOf(false) }
    val today = remember { LocalDate.now().toString().replace("-", "") }
    val fileName = "経費一覧_$today.csv"

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val ok = vm.writeCsv(uri)
            Toast.makeText(context, if (ok) "CSVを保存しました" else "保存に失敗しました", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = onBackToCamera) { Text("撮影に戻る") }
            OutlinedButton(onClick = { saveLauncher.launch(fileName) }, enabled = receipts.isNotEmpty()) { Text("CSV保存") }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val intent = vm.buildShareIntent(fileName)
                        if (intent != null) context.startActivity(Intent.createChooser(intent, "CSVを共有"))
                        else Toast.makeText(context, "書き出しに失敗しました", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = receipts.isNotEmpty(),
            ) { Text("共有") }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Summary(receipts) }
            item {
                Text(
                    "赤い項目は読み取りに自信がありません。確認して直してください。",
                    fontSize = 12.sp,
                    color = Color.Gray,
                )
            }
            items(receipts, key = { it.id }) { r ->
                ReceiptCard(
                    r = r,
                    imageFile = vm.imageFile(r),
                    onChange = vm::update,
                    onDelete = { vm.delete(r) },
                )
            }
            item {
                OutlinedButton(
                    onClick = { confirmClearImages = true },
                    modifier = Modifier.padding(vertical = 12.dp),
                ) { Text("保存した撮影画像をすべて削除") }
            }
        }
    }

    if (confirmClearImages) {
        AlertDialog(
            onDismissRequest = { confirmClearImages = false },
            title = { Text("画像をすべて削除しますか？") },
            text = { Text("記録（日付・店名・金額など）は残り、撮影した画像だけが消えます。元に戻せません。") },
            confirmButton = {
                TextButton(onClick = { vm.deleteAllImages(); confirmClearImages = false }) { Text("削除する") }
            },
            dismissButton = { TextButton(onClick = { confirmClearImages = false }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun Summary(receipts: List<Receipt>) {
    val byCategory = Category.entries.associateWith { c ->
        receipts.filter { it.category == c.name }.sumOf { it.amount ?: 0 }
    }
    val pending = receipts.count { !it.ocrDone }
    val needsCheck = receipts.count { it.ocrDone && (it.dateLow || it.storeLow || it.amountLow) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            byCategory.forEach { (c, sum) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(c.label); Text(yen(sum))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("合計（${receipts.size}件）", fontWeight = FontWeight.Bold)
                Text(yen(byCategory.values.sum()), fontWeight = FontWeight.Bold)
            }
            if (pending > 0) Text("読み取り中：${pending}件", fontSize = 12.sp)
            if (needsCheck > 0) Text("要確認：${needsCheck}件", fontSize = 12.sp, color = RED)
        }
    }
}

@Composable
private fun ReceiptCard(r: Receipt, imageFile: File?, onChange: (Receipt) -> Unit, onDelete: () -> Unit) {
    // 読み取り完了時に入力欄を最新の結果で作り直す
    var date by remember(r.id, r.ocrDone) { mutableStateOf(r.date) }
    var store by remember(r.id, r.ocrDone) { mutableStateOf(r.store) }
    var amount by remember(r.id, r.ocrDone) { mutableStateOf(r.amount?.toString() ?: "") }
    var partner by remember(r.id, r.ocrDone) { mutableStateOf(r.partner) }
    var purpose by remember(r.id, r.ocrDone) { mutableStateOf(r.purpose) }
    var category by remember(r.id, r.ocrDone) { mutableStateOf(Category.fromName(r.category)) }
    var dateLow by remember(r.id, r.ocrDone) { mutableStateOf(r.dateLow) }
    var storeLow by remember(r.id, r.ocrDone) { mutableStateOf(r.storeLow) }
    var amountLow by remember(r.id, r.ocrDone) { mutableStateOf(r.amountLow) }
    var showImage by remember(r.id) { mutableStateOf(false) }
    var confirmDelete by remember(r.id) { mutableStateOf(false) }

    fun save() = onChange(
        r.copy(
            date = date, store = store, amount = amount.toIntOrNull(),
            partner = partner, purpose = purpose, category = category.name,
            dateLow = dateLow, storeLow = storeLow, amountLow = amountLow,
        ),
    )

    val anyLow = r.ocrDone && (dateLow || storeLow || amountLow)
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (anyLow) Color(0xFFFFF1F1) else MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(2.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!r.ocrDone) {
                Text("読み取り中…（${Category.fromName(r.category).label}）", color = Color.Gray)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Category.entries.forEach { c ->
                        FilterChip(
                            selected = category == c,
                            onClick = { category = c; save() },
                            label = { Text(c.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it.take(10); dateLow = false; save() },
                    label = { Text("日付（例 2026-12-18）") },
                    isError = dateLow || !validDate(date),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = store,
                    onValueChange = { store = it; storeLow = false; save() },
                    label = { Text("店名") },
                    isError = storeLow || store.isBlank(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter(Char::isDigit).take(9); amountLow = false; save() },
                    label = { Text("金額（円）") },
                    isError = amountLow || amount.isEmpty(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (category == Category.ENTERTAINMENT) {
                    OutlinedTextField(
                        value = partner,
                        onValueChange = { partner = it; save() },
                        label = { Text("相手") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = purpose,
                        onValueChange = { purpose = it; save() },
                        label = { Text("目的") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (imageFile != null) {
                    TextButton(onClick = { showImage = !showImage }) { Text(if (showImage) "画像を閉じる" else "画像を見る") }
                }
                TextButton(onClick = { confirmDelete = true }) { Text("削除", color = RED) }
            }
            if (showImage && imageFile != null) ReceiptImage(imageFile)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("この記録を削除しますか？") },
            text = { Text("撮影した画像も一緒に削除されます。元に戻せません。") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("削除する", color = RED) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun ReceiptImage(file: File) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2000) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?.asImageBitmap()
        }
    }
    bitmap?.let { Image(it, contentDescription = "レシート画像", contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth()) }
}
