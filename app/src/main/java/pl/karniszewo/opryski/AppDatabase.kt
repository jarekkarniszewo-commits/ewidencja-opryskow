package pl.karniszewo.opryski

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface FieldDao {
    @Query("SELECT * FROM pola ORDER BY nazwa ASC")
    fun getAll(): Flow<List<FieldEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(field: FieldEntity)

    @Delete
    suspend fun delete(field: FieldEntity)
}

@Dao
interface SorDao {
    @Query("SELECT * FROM sor_baza ORDER BY nazwa ASC")
    fun getAll(): Flow<List<SorProduct>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SorProduct>)

    @Query("DELETE FROM sor_baza")
    suspend fun clear()
}

@Database(
    entities = [SprayRecord::class, FieldEntity::class, SorProduct::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sprayDao(): SprayDao
    abstract fun fieldDao(): FieldDao
    abstract fun sorDao(): SorDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ewidencja_opryskow.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
