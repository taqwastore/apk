package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Local SQLite encrypted vault storing AES-256-GCM encrypted backup snapshots for instant
 * offline disaster recovery even if records are accidentally deleted.
 */
@Entity(tableName = "encrypted_vault_snapshots")
data class LocalBackupVaultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val checksum: String,
    val source: String,
    val customerCount: Int,
    val transactionCount: Int,
    val encryptedPayload: String,
    val createdAtMillis: Long
)

@Dao
interface LocalBackupVaultDao {
    @Query("SELECT * FROM encrypted_vault_snapshots WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT 15")
    fun observeSnapshots(userId: String): Flow<List<LocalBackupVaultEntity>>

    @Query("SELECT * FROM encrypted_vault_snapshots WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT 1")
    suspend fun getLatestSnapshot(userId: String): LocalBackupVaultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: LocalBackupVaultEntity): Long

    @Query("DELETE FROM encrypted_vault_snapshots WHERE userId = :userId AND id NOT IN (SELECT id FROM encrypted_vault_snapshots WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT 15)")
    suspend fun pruneOldSnapshots(userId: String)
}

@Database(
    entities = [LocalBackupVaultEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LocalVaultDatabase : RoomDatabase() {
    abstract fun backupVaultDao(): LocalBackupVaultDao

    companion object {
        @Volatile
        private var INSTANCE: LocalVaultDatabase? = null

        fun getInstance(context: Context): LocalVaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalVaultDatabase::class.java,
                    "taqwa_encrypted_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
