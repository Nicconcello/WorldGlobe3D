package com.example.worldglobe3d.data.local



import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TravelDao {

    // --- LETTURE REATTIVE PER IL GLOBO 3D ---

    @Query("SELECT codice FROM segnaPaese")
    fun osservaCodiciPaesiVisitati(): Flow<List<String>>

    @Query("""
        SELECT citta.* FROM citta 
        INNER JOIN segnaCitta ON citta.id = segnaCitta.id
    """)
    fun osservaCittaVisitate(): Flow<List<Citta>>

    // --- RICERCA VELOCE (AUTOCOMPLETAMENTO) ---

    @Query("""
        SELECT citta.* FROM citta 
        INNER JOIN paese ON citta.codicePaese = paese.codice
        WHERE citta.nome LIKE '%' || :query || '%' 
           OR paese.nomeING LIKE '%' || :query || '%'
        ORDER BY citta.numeroAbitanti DESC 
        LIMIT 100
    """)
    suspend fun cercaCitta(query: String): List<Citta>

    // --- SCRITTURE E CONTROLLI ---

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun inserisciSegnaPaese(segnaPaese: SegnaPaese)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun inserisciSegnaCitta(segnaCitta: SegnaCitta)

    @Query("SELECT EXISTS(SELECT 1 FROM segnaPaese WHERE codice = :codicePaese)")
    suspend fun isPaeseVisitato(codicePaese: String): Boolean

    @Query("""
        SELECT COUNT(*) FROM citta 
        INNER JOIN segnaCitta ON citta.id = segnaCitta.id 
        WHERE citta.codicePaese = :codicePaese
    """)
    suspend fun contaCittaVisitateNelPaese(codicePaese: String): Int

    @Query("DELETE FROM segnaPaese WHERE codice = :codicePaese")
    suspend fun rimuoviSegnaPaese(codicePaese: String)

    @Query("""
        DELETE FROM segnaCitta 
        WHERE id IN (SELECT id FROM citta WHERE codicePaese = :codicePaese)
    """)
    suspend fun rimuoviCittaDelPaese(codicePaese: String)

    // --- TRANSAZIONI ATOMICHE ---

    @Transaction
    suspend fun aggiungiCittaEAttivaPaese(citta: Citta, dataOdierna: String, nota: String? = null) {
        inserisciSegnaPaese(SegnaPaese(codice = citta.codicePaese, data = dataOdierna))
        inserisciSegnaCitta(SegnaCitta(id = citta.id, data = dataOdierna, nota = nota))
    }

    @Transaction
    suspend fun eliminaPaeseECitta(codicePaese: String) {
        rimuoviCittaDelPaese(codicePaese)
        rimuoviSegnaPaese(codicePaese)
    }

    @Query("SELECT * FROM paese WHERE codice = :codicePaese")
    suspend fun getPaese(codicePaese: String): Paese?

    @Query("SELECT * FROM segnaCitta WHERE id = :cittaId")
    suspend fun getSegnaCitta(cittaId: Int): SegnaCitta?

    @Query("SELECT * FROM segnaPaese WHERE codice = :codicePaese")
    suspend fun getSegnaPaese(codicePaese: String): SegnaPaese?

    @Query("UPDATE segnaCitta SET nota = :nota WHERE id = :cittaId")
    suspend fun aggiornaNotaCitta(cittaId: Int, nota: String?)

    @Query("UPDATE segnaCitta SET voto = :voto WHERE id = :cittaId")
    suspend fun aggiornaVotoCitta(cittaId: Int, voto: Int?)

    @Query("UPDATE segnaPaese SET voto = :voto WHERE codice = :codicePaese")
    suspend fun aggiornaVotoPaese(codicePaese: String, voto: Int?)

    @Query("DELETE FROM segnaCitta WHERE id = :cittaId")
    suspend fun eliminaSegnaCitta(cittaId: Int)

    @Transaction
    suspend fun rimuoviCittaEControllaPaese(citta: Citta) {
        eliminaSegnaCitta(citta.id)
        if (contaCittaVisitateNelPaese(citta.codicePaese) == 0) {
            eliminaPaeseECitta(citta.codicePaese)
        }
    }

    @Query("""
        SELECT citta.* FROM citta 
        INNER JOIN segnaCitta ON citta.id = segnaCitta.id 
        WHERE citta.codicePaese = :codicePaese 
        ORDER BY citta.nome ASC
    """)
    suspend fun getCittaVisitateNelPaese(codicePaese: String): List<Citta>

    @Query("""
        SELECT * FROM paese 
        WHERE nomeING LIKE '%' || :query || '%' 
           OR codice LIKE :query || '%' 
        ORDER BY nomeING ASC 
        LIMIT 8
    """)
    suspend fun cercaPaesi(query: String): List<Paese>

    @Query("""
        SELECT p.continente AS continente,
               COUNT(p.codice) AS totale,
               COUNT(sp.codice) AS visitati
        FROM paese p
        LEFT JOIN segnaPaese sp ON p.codice = sp.codice
        WHERE p.continente IS NOT NULL AND p.continente != ''
        GROUP BY p.continente
        ORDER BY visitati DESC, p.continente ASC
    """)
    suspend fun getStatistichePerContinente(): List<ContinenteStatsRaw>

    @Query("SELECT AVG(voto) FROM segnaPaese WHERE voto IS NOT NULL")
    suspend fun getMediaVotiPaesi(): Double?

    @Query("SELECT * FROM segnaPaese")
    suspend fun getTuttiSegnaPaese(): List<SegnaPaese>

    @Query("SELECT * FROM segnaCitta")
    suspend fun getTuttiSegnaCitta(): List<SegnaCitta>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun inserisciSegnaPaese(lista: List<SegnaPaese>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun inserisciSegnaCitta(lista: List<SegnaCitta>)

    @Query("SELECT * FROM segnaPaese")
    fun osservaTuttiSegnaPaese(): kotlinx.coroutines.flow.Flow<List<SegnaPaese>>
}

data class ContinenteStatsRaw(
    val continente: String,
    val totale: Int,
    val visitati: Int
)