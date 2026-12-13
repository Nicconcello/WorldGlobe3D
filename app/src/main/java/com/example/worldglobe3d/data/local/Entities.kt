package com.example.worldglobe3d.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "paese")
data class Paese(
    @PrimaryKey val codice: String,
    val nomeING: String,
    val continente: String
)

@Entity(
    tableName = "citta",
    foreignKeys = [
        ForeignKey(
            entity = Paese::class,
            parentColumns = ["codice"],
            childColumns = ["codicePaese"]
        )
    ],
    indices = [
        Index(value = ["nome"], name = "idx_cities_name"),
        Index(
            value = ["numeroAbitanti"],
            name = "idx_cities_population",
            orders = [Index.Order.DESC]
        ),
        Index(value = ["codicePaese"], name = "idx_cities_country")
    ]
)
data class Citta(
    @PrimaryKey val id: Int,
    val codicePaese: String,
    val nome: String,
    val latitudine: Double,
    val longitudine: Double,
    val numeroAbitanti: Int
)

@Entity(
    tableName = "segnaPaese",
    foreignKeys = [
        ForeignKey(
            entity = Paese::class,
            parentColumns = ["codice"],
            childColumns = ["codice"]
        )
    ]
)
data class SegnaPaese(
    @PrimaryKey val codice: String,
    val data: String,
    val voto: Int? = null
)

@Entity(
    tableName = "segnaCitta",
    foreignKeys = [
        ForeignKey(
            entity = Citta::class,
            parentColumns = ["id"],
            childColumns = ["id"],
            onDelete = ForeignKey.NO_ACTION
        )
    ]
)
data class SegnaCitta(
    @PrimaryKey val id: Int,
    val data: String,
    val nota: String? = null,
    val voto: Int? = null
)