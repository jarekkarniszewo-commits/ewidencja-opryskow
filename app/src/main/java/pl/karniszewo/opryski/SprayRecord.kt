package pl.karniszewo.opryski

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ewidencja_opryskow")
data class SprayRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dataCzas: String,
    val dzialka: String,
    val uprawa: String,
    val kodEppo: String = "",
    val srodekNazwa: String,
    val nrZezwolenia: String,
    val dawka: Double,
    val jednostkaDawki: String,
    val powierzchniaHa: Double,
    val przyczyna: String,
    val bbch: String = "",
    val uwagi: String = ""
)
