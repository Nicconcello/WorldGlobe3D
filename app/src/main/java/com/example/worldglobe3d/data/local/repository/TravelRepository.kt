package com.example.worldglobe3d.data.local.repository



import com.example.worldglobe3d.data.local.Citta
import com.example.worldglobe3d.data.local.SegnaPaese
import com.example.worldglobe3d.data.local.TravelDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.worldglobe3d.data.local.Paese
import com.example.worldglobe3d.data.local.SegnaCitta
import com.example.worldglobe3d.data.local.ContinenteStatsRaw
import org.json.JSONArray
import org.json.JSONObject

class TravelRepository(private val dao: TravelDao) {

    // Set di codici ISO-3 (es. "ITA", "FRA") per verificare in O(1) quali paesi colorare sul globo
    val codiciPaesiVisitati: Flow<Set<String>> = dao.osservaCodiciPaesiVisitati()
        .map { lista -> lista.toSet() }

    // Lista reattiva delle città visitate (con coordinate lat/lon per i pin 3D)
    val cittaVisitate: Flow<List<Citta>> = dao.osservaCittaVisitate()

    suspend fun cercaCitta(query: String): List<Citta> {
        val testoPulito = query.trim()
        if (testoPulito.length < 2) return emptyList()
        return dao.cercaCitta(testoPulito)
    }

    suspend fun segnaCittaVisitata(citta: Citta, nota: String? = null) {
        dao.aggiungiCittaEAttivaPaese(
            citta = citta,
            dataOdierna = dataOdiernaIso(),
            nota = nota
        )
    }

    suspend fun segnaSoloPaeseVisitato(codicePaese: String, voto: Int? = null) {
        dao.inserisciSegnaPaese(
            SegnaPaese(
                codice = codicePaese,
                data = dataOdiernaIso(),
                voto = voto
            )
        )
    }

    suspend fun rimuoviPaese(codicePaese: String) {
        dao.eliminaPaeseECitta(codicePaese)
    }

    private fun dataOdiernaIso(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return formatter.format(Date())
    }

    suspend fun getDettaglioVisita(citta: Citta): DettaglioVisita {
        return DettaglioVisita(
            citta = citta,
            paese = dao.getPaese(citta.codicePaese),
            segnaCitta = dao.getSegnaCitta(citta.id),
            segnaPaese = dao.getSegnaPaese(citta.codicePaese)
        )
    }

    suspend fun salvaDettagli(cittaId: Int, codicePaese: String, nota: String?, voto: Int?) {
        val notaPulita = nota?.trim()?.takeIf { it.isNotEmpty() }
        dao.aggiornaNotaCitta(cittaId, notaPulita)
        dao.aggiornaVotoCitta(cittaId, voto)
    }

    suspend fun rimuoviCitta(citta: Citta) {
        dao.rimuoviCittaEControllaPaese(citta)
    }

    suspend fun getDettaglioPaese(codicePaese: String): DettaglioPaese {
        return DettaglioPaese(
            codice = codicePaese,
            paese = dao.getPaese(codicePaese),
            segnaPaese = dao.getSegnaPaese(codicePaese),
            cittaVisitate = dao.getCittaVisitateNelPaese(codicePaese)
        )
    }

    suspend fun salvaOAttivaPaese(codicePaese: String, voto: Int?) {
        val esistente = dao.getSegnaPaese(codicePaese)
        if (esistente != null) {
            dao.aggiornaVotoPaese(codicePaese, voto)
        } else {
            segnaSoloPaeseVisitato(codicePaese, voto)
        }
    }

    suspend fun cercaPaesiECitta(query: String): List<RisultatoRicerca> {
        val testoPulito = query.trim()
        if (testoPulito.length < 2) return emptyList()

        val paesi = dao.cercaPaesi(testoPulito).map { RisultatoRicerca.PaeseItem(it) }
        val citta = dao.cercaCitta(testoPulito).map { RisultatoRicerca.CittaItem(it) }
        return paesi + citta
    }

    suspend fun getStatisticheViaggio(): StatisticheViaggio {
        val perContinente = dao.getStatistichePerContinente()
        val totalePaesi = perContinente.sumOf { it.totale }
        val visitatiPaesi = perContinente.sumOf { it.visitati }
        val percentuale = if (totalePaesi > 0) (visitatiPaesi.toFloat() / totalePaesi) * 100f else 0f

        return StatisticheViaggio(
            paesiVisitati = visitatiPaesi,
            paesiTotali = totalePaesi,
            percentualeMondo = percentuale,
            mediaVoti = dao.getMediaVotiPaesi(),
            perContinente = perContinente
        )
    }

    suspend fun esportaBackupJson(): String {
        val paesi = dao.getTuttiSegnaPaese()
        val citta = dao.getTuttiSegnaCitta()

        val root = JSONObject()
        root.put("version", 1)

        val paesiArray = JSONArray()
        for (p in paesi) {
            val obj = JSONObject()
            obj.put("codice", p.codice)
            obj.put("data", p.data)
            if (p.voto != null) obj.put("voto", p.voto)
            paesiArray.put(obj)
        }
        root.put("paesi", paesiArray)

        val cittaArray = JSONArray()
        for (c in citta) {
            val obj = JSONObject()
            obj.put("id", c.id)
            obj.put("data", c.data)
            if (c.nota != null) obj.put("nota", c.nota)
            if (c.voto != null) obj.put("voto", c.voto)
            cittaArray.put(obj)
        }
        root.put("citta", cittaArray)

        return root.toString(2)
    }

    suspend fun importaBackupJson(jsonString: String): Pair<Int, Int> {
        val root = JSONObject(jsonString)

        val paesiList = mutableListOf<SegnaPaese>()
        val paesiArray = root.optJSONArray("paesi") ?: JSONArray()
        for (i in 0 until paesiArray.length()) {
            val obj = paesiArray.getJSONObject(i)
            paesiList.add(
                SegnaPaese(
                    codice = obj.getString("codice"),
                    data = obj.getString("data"),
                    voto = if (obj.has("voto") && !obj.isNull("voto")) obj.getInt("voto") else null
                )
            )
        }

        val cittaList = mutableListOf<SegnaCitta>()
        val cittaArray = root.optJSONArray("citta") ?: JSONArray()
        for (i in 0 until cittaArray.length()) {
            val obj = cittaArray.getJSONObject(i)
            cittaList.add(
                SegnaCitta(
                    id = obj.getInt("id"),
                    data = obj.getString("data"),
                    nota = if (obj.has("nota") && !obj.isNull("nota")) obj.getString("nota") else null,
                    voto = if (obj.has("voto") && !obj.isNull("voto")) obj.getInt("voto") else null
                )
            )
        }

        if (paesiList.isNotEmpty()) dao.inserisciSegnaPaese(paesiList)
        if (cittaList.isNotEmpty()) dao.inserisciSegnaCitta(cittaList)

        return Pair(paesiList.size, cittaList.size)
    }

    fun osservaVotiPaesi(): Flow<Map<String, Int?>> {
        return dao.osservaTuttiSegnaPaese().map { lista ->
            lista.associate { it.codice to it.voto }
        }
    }
}

// Aggiungi questa data class in fondo al file (fuori dalla classe TravelRepository)
data class DettaglioVisita(
    val citta: Citta,
    val paese: Paese?,
    val segnaCitta: SegnaCitta?,
    val segnaPaese: SegnaPaese?
)

data class DettaglioPaese(
    val codice: String,
    val paese: Paese?,
    val segnaPaese: SegnaPaese?,
    val cittaVisitate: List<Citta>
)

sealed interface RisultatoRicerca {
    data class PaeseItem(val paese: Paese) : RisultatoRicerca
    data class CittaItem(val citta: Citta) : RisultatoRicerca
}

data class StatisticheViaggio(
    val paesiVisitati: Int,
    val paesiTotali: Int,
    val percentualeMondo: Float,
    val mediaVoti: Double?,
    val perContinente: List<ContinenteStatsRaw>
)