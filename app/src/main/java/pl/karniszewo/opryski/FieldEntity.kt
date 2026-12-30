package pl.karniszewo.opryski

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pola")
data class FieldEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nazwa: String,
    val nrDzialki: String = "",
    val powierzchniaHa: Double
) {
    fun displayLabel(): String =
        if (nrDzialki.isNotBlank()) "$nrDzialki - $nazwa ($powierzchniaHa ha)"
        else "$nazwa ($powierzchniaHa ha)"
}
