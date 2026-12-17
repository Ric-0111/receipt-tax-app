package com.example.receipttax

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.receipttax.data.AppDatabase
import com.example.receipttax.data.Category
import com.example.receipttax.data.Receipt
import com.example.receipttax.export.CsvExporter
import com.example.receipttax.ocr.OcrRunner
import com.example.receipttax.ocr.ReceiptParser
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).receiptDao()
    private val ocr = OcrRunner(app)

    /** 撮影順に 1 件ずつ文字認識する待ち行列（撮影は止めない） */
    private val ocrQueue = Channel<Long>(Channel.UNLIMITED)

    /** 書き込みを 1 本の列に並べ、編集の順序が入れ替わらないようにする */
    private val writer = Dispatchers.IO.limitedParallelism(1)

    val imageDir: File = File(app.filesDir, "receipts").apply { mkdirs() }

    val receipts: StateFlow<List<Receipt>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch(Dispatchers.Default) {
            for (id in ocrQueue) processOcr(id)
        }
        // 前回アプリが終了して読み取りが済んでいない分を再開する
        viewModelScope.launch(Dispatchers.IO) {
            dao.pendingIds().forEach { ocrQueue.trySend(it) }
        }
    }

    fun newImageFile(): File = File(imageDir, "r_${System.currentTimeMillis()}_${(0..9999).random()}.jpg")

    fun imageFile(r: Receipt): File? = r.imageName?.let { File(imageDir, it) }?.takeIf { it.exists() }

    /** 撮影直後に呼ぶ。記録を作ってすぐ戻り、読み取りは裏で行う。 */
    fun onCaptured(file: File, category: Category) {
        viewModelScope.launch(writer) {
            val id = dao.insert(Receipt(category = category.name, imageName = file.name))
            ocrQueue.trySend(id)
        }
    }

    private suspend fun processOcr(id: Long) {
        val current = dao.get(id) ?: return
        val file = imageFile(current)
        val updated = try {
            if (file == null) throw IllegalStateException("image missing")
            val p = ReceiptParser.parse(ocr.recognize(file))
            current.copy(
                date = p.date ?: "",
                store = p.store ?: "",
                amount = p.amount,
                dateLow = p.date == null || !p.dateConfident,
                storeLow = p.store == null || !p.storeConfident,
                amountLow = p.amount == null || !p.amountConfident,
                ocrDone = true,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            current.copy(ocrDone = true) // 読み取れなかった：すべて赤のまま手入力してもらう
        }
        withContext(writer) {
            // 読み取り中に削除された場合は何もしない
            if (dao.get(id) != null) dao.update(updated)
        }
    }

    fun update(receipt: Receipt) {
        viewModelScope.launch(writer) { dao.update(receipt) }
    }

    fun delete(receipt: Receipt) {
        viewModelScope.launch(writer) {
            dao.delete(receipt)
            receipt.imageName?.let { File(imageDir, it).delete() }
        }
    }

    /** 記録は残したまま、保存してある撮影画像だけをすべて削除する。 */
    fun deleteAllImages() {
        viewModelScope.launch(writer) {
            imageDir.listFiles()?.forEach { it.delete() }
            dao.clearImageNames()
        }
    }

    /** 選んだ保存先（ストレージアクセスフレームワークの Uri）へ CSV を書き出す。 */
    suspend fun writeCsv(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val bytes = CsvExporter.toCsv(receipts.value).toByteArray(Charsets.UTF_8)
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
        } catch (e: Exception) {
            false
        }
    }

    /** 共有シート用の Intent を作る。 */
    suspend fun buildShareIntent(fileName: String): Intent? = withContext(Dispatchers.IO) {
        try {
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeBytes(CsvExporter.toCsv(receipts.value).toByteArray(Charsets.UTF_8))
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (e: Exception) {
            null
        }
    }
}
