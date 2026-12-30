package pl.karniszewo.opryski

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sor_baza")
data class SorProduct(
    @PrimaryKey val nrZezwolenia: String,
    val nazwa: String
)
