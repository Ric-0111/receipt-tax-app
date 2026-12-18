package com.example.receipttax.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 分類。税務上の判断はアプリでは行わず、撮影時に選んだ分類と入力欄の内容をそのまま保存する。 */
enum class Category(val label: String) {
    ENTERTAINMENT("接待交際費"),
    SUPPLIES("消耗品費");

    companion object {
        fun fromName(name: String): Category = entries.firstOrNull { it.name == name } ?: SUPPLIES
    }
}

@Entity(tableName = "receipts")
data class Receipt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** [Category] の name */
    val category: String,
    /** 文字認識待ちの一時画像のファイル名。読み取りが終わると画像ごと削除して null になる（画像は保存しない）。 */
    val imageName: String? = null,
    /** yyyy-MM-dd（未入力なら空） */
    val date: String = "",
    val store: String = "",
    val amount: Int? = null,
    /** 以前の版の「相手」「目的」。画面と CSV からは外したが、既存データを壊さないよう列だけ残している。 */
    val partner: String = "",
    val purpose: String = "",
    /** 文字認識が完了したか */
    val ocrDone: Boolean = false,
    /** true の項目は一覧で赤く表示する */
    val dateLow: Boolean = true,
    val storeLow: Boolean = true,
    val amountLow: Boolean = true,
    /** 自由に書けるメモ */
    @ColumnInfo(defaultValue = "''") val memo: String = "",
    /** 文字認識で読み取った全文（読み違いの確認用。端末内にだけ保存する） */
    val ocrText: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
