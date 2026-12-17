package ar.edu.dai.robotmonitor.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "robots")
data class RobotEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long
)

// Permite distinguir una flota vacía confirmada de una base sin consultas exitosas.
@Entity(tableName = "fleet_sync")
data class FleetSyncEntity(@PrimaryKey val id: Int = 1, val lastSuccessAt: Long)

// El LEFT JOIN devuelve una fila con robot null si la última flota válida es vacía.
data class FleetRow(@Embedded val robot: RobotEntity?, val lastSuccessAt: Long)

@Dao
interface RobotDao {
    @Query("SELECT robots.*, fleet_sync.lastSuccessAt FROM fleet_sync LEFT JOIN robots ON 1 = 1 WHERE fleet_sync.id = 1 ORDER BY robots.id")
    fun observarFlota(): Flow<List<FleetRow>>

    @Query("SELECT * FROM robots WHERE id = :id LIMIT 1")
    suspend fun buscarRobot(id: String): RobotEntity?

    @Query("DELETE FROM robots")
    suspend fun eliminarTodos()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarTodos(robots: List<RobotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarSincronizacion(sync: FleetSyncEntity)
}

@Database(entities = [RobotEntity::class, FleetSyncEntity::class], version = 2, exportSchema = false)
abstract class RobotDatabase : RoomDatabase() {
    abstract fun robotDao(): RobotDao

    companion object {
        @Volatile private var instance: RobotDatabase? = null
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS fleet_sync (id INTEGER NOT NULL PRIMARY KEY, lastSuccessAt INTEGER NOT NULL)")
                // Si una instalación anterior tenía robots, conservarlos sin inventar una fecha.
                db.execSQL("INSERT INTO fleet_sync (id, lastSuccessAt) SELECT 1, 0 WHERE EXISTS (SELECT 1 FROM robots)")
            }
        }
        fun get(context: Context): RobotDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                RobotDatabase::class.java, "robots.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
