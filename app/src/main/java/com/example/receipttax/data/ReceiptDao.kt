package com.example.receipttax.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceiptDao {
    @Query("SELECT * FROM receipts ORDER BY createdAt, id")
    fun observeAll(): Flow<List<Receipt>>

    @Query("SELECT * FROM receipts WHERE id = :id")
    suspend fun get(id: Long): Receipt?

    @Query("SELECT id FROM receipts WHERE ocrDone = 0 ORDER BY id")
    suspend fun pendingIds(): List<Long>

    /** まだ読み取り前で、一時画像が必要な記録のファイル名 */
    @Query("SELECT imageName FROM receipts WHERE ocrDone = 0 AND imageName IS NOT NULL")
    suspend fun pendingImageNames(): List<String>

    @Insert
    suspend fun insert(receipt: Receipt): Long

    @Update
    suspend fun update(receipt: Receipt)

    @Delete
    suspend fun delete(receipt: Receipt)

    /** 読み取りが済んだ記録に残っている（古い版の）画像の参照を消す */
    @Query("UPDATE receipts SET imageName = NULL WHERE ocrDone = 1")
    suspend fun clearDoneImageNames()

    @Query("DELETE FROM receipts")
    suspend fun deleteAll()
}
