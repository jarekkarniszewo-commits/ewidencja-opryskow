package pl.karniszewo.opryski

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SprayDao {
    @Query("SELECT * FROM ewidencja_opryskow ORDER BY dataCzas DESC")
    fun getAll(): Flow<List<SprayRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: SprayRecord)

    @Delete
    suspend fun delete(record: SprayRecord)
}
