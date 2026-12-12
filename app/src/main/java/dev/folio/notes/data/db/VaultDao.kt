package dev.folio.notes.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "vault_config")
data class VaultConfigEntity(
    @PrimaryKey val id: Int = 1,
    val version: Int,
    val iterations: Int,
    val salt: ByteArray,
    val wrapped: ByteArray,
    val biometricEnvelope: ByteArray? = null,
    val failures: Int = 0,
    val retryAt: Long = 0,
)

@Entity(tableName = "vault_notes")
data class VaultNoteEntity(
    @PrimaryKey val id: String,
    val incarnation: String,
    val revision: Long,
    val content: ByteArray,
    val organization: ByteArray,
)

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_config WHERE id = 1")
    suspend fun config(): VaultConfigEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM vault_config WHERE id=1)")
    fun observeConfigured(): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM vault_config WHERE id=1 AND biometricEnvelope IS NOT NULL)")
    fun observeBiometric(): Flow<Boolean>

    @Query("SELECT * FROM vault_config WHERE id=1")
    fun observeConfig(): Flow<VaultConfigEntity?>

    @Query("SELECT * FROM vault_notes ORDER BY id LIMIT 1")
    suspend fun firstNote(): VaultNoteEntity?

    @Insert
    suspend fun configure(config: VaultConfigEntity)

    @Update
    suspend fun updateConfig(config: VaultConfigEntity)

    @Query("SELECT * FROM vault_notes ORDER BY id")
    suspend fun notes(): List<VaultNoteEntity>

    @Query("SELECT * FROM vault_notes WHERE id=:id")
    suspend fun note(id: String): VaultNoteEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM vault_notes WHERE id=:id)")
    suspend fun contains(id: String): Boolean

    @Insert
    suspend fun insert(note: VaultNoteEntity)

    @Query("UPDATE vault_notes SET revision=:revision, content=:ciphertext WHERE id=:id AND incarnation=:incarnation AND revision < :revision")
    suspend fun writeContent(id: String, incarnation: String, revision: Long, ciphertext: ByteArray): Int

    @Query("UPDATE vault_notes SET organization=:organization WHERE id=:id AND incarnation=:incarnation")
    suspend fun writeOrganization(id: String, incarnation: String, organization: ByteArray): Int

    @Query("DELETE FROM vault_notes WHERE id=:id")
    suspend fun delete(id: String): Int
}
