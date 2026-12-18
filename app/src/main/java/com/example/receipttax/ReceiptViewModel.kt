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
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 読み取りが終わった直後に撮影画面へ知らせる内容（金額をその場で確認するため）。 */
data class OcrNotice(
    val id: Long,
    val category: Category,
    val store: String,
    val amount: Int?,
    /** 金額に自信がない（赤で表示する） */
    val amountLow: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).receiptDao()
    private val ocr = OcrRunner(app)

    val settings = AppSettings(app)

    /** 撮影順に 1 件ずつ文字認識する待ち行列（撮影は止めない） */
    private val ocrQueue = Channel<Long>(Channel.UNLIMITED)

    /** 書き込みを 1 本の列に並べ、編集の順序が入れ替わらないようにする */
    private val writer = Dispatchers.IO.limitedParallelism(1)

    /** 文字認識が終わるまでの一時画像置き場。読み取り後は画像を削除し、保存しない。 */
    private val tempDir: File = File(app.filesDir, "receipts").apply { mkdirs() }

    private val _notices = MutableSharedFlow<OcrNotice>(extraBufferCapacity = 16)

    /** 文字認識が終わるたびに流れる。撮影画面がポップアップで金額を見せる。 */
    val notices: SharedFlow<OcrNotice> = _notices.asSharedFlow()

    val receipts: StateFlow<List<Receipt>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch(Dispatchers.Default) {
            for (id in ocrQueue) processOcr(id)
        }
        viewModelScope.launch(writer) {
            // 読み取り待ちでない画像（以前の版で保存した画像など）を削除して、容量を空ける
            val keep = dao.pendingImageNames().toSet()
            tempDir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
            dao.clearDoneImageNames()
            // 前回アプリが終了して読み取りが済んでいない分を再開する
            dao.pendingIds().forEach { ocrQueue.trySend(it) }
        }
    }

    fun newImageFile(): File = File(tempDir, "r_${System.currentTimeMillis()}_${(0..9999).random()}.jpg")

    /** 撮影直後に呼ぶ。記録を作ってすぐ戻り、読み取りは裏で行う。 */
    fun onCaptured(file: File, category: Category) {
        viewModelScope.launch(writer) {
            val id = dao.insert(Receipt(category = category.name, imageName = file.name))
            ocrQueue.trySend(id)
        }
    }

    private suspend fun processOcr(id: Long) {
        val current = dao.get(id) ?: return
        val file = current.imageName?.let { File(tempDir, it) }?.takeIf { it.exists() }
        val updated = try {
            if (file == null) throw IllegalStateException("image missing")
            val text = ocr.recognize(file)
            val p = ReceiptParser.parse(text)
            current.copy(
                ocrText = text,
                date = p.date ?: "",
                store = p.store ?: "",
                amount = p.amount,
                dateLow = p.date == null || !p.dateConfident,
                storeLow = p.store == null || !p.storeConfident,
                amountLow = p.amount == null || !p.amountConfident,
                ocrDone = true,
                imageName = null,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            current.copy(ocrDone = true, imageName = null) // 読み取れなかった：赤のまま手入力してもらう
        }
        withContext(writer) {
            // 読み取り中に削除された場合は何もしない
            if (dao.get(id) != null) dao.update(updated)
            file?.delete()
        }
        _notices.tryEmit(
            OcrNotice(
                id = updated.id,
                category = Category.fromName(updated.category),
                store = updated.store,
                amount = updated.amount,
                amountLow = updated.amountLow || updated.amount == null,
            ),
        )
    }

    fun update(receipt: Receipt) {
        viewModelScope.launch(writer) { dao.update(receipt) }
    }

    fun delete(receipt: Receipt) {
        viewModelScope.launch(writer) {
            dao.delete(receipt)
            receipt.imageName?.let { File(tempDir, it).delete() }
        }
    }

    /** 記録をすべて削除する。 */
    fun deleteAllData() {
        viewModelScope.launch(writer) {
            dao.deleteAll()
            tempDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun csvText(): String =
        CsvExporter.toCsv(receipts.value) { settings.data.labelOf(it) }

    fun csvFileName(): String {
        val prefix = settings.data.csvPrefix.trim().ifEmpty { "経費一覧" }
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
        return "${prefix}_${LocalDate.now().toString().replace("-", "")}.csv"
    }

    /** 選んだ保存先（ストレージアクセスフレームワークの Uri）へ CSV を書き出す。 */
    suspend fun writeCsv(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val bytes = csvText().toByteArray(Charsets.UTF_8)
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
        } catch (e: Exception) {
            false
        }
    }

    /** 共有シート用の Intent を作る。 */
    suspend fun buildShareIntent(): Intent? = withContext(Dispatchers.IO) {
        try {
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, csvFileName())
            file.writeBytes(csvText().toByteArray(Charsets.UTF_8))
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
