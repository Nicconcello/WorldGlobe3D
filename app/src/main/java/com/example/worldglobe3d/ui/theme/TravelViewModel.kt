package com.example.worldglobe3d.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.worldglobe3d.data.local.Citta
import com.example.worldglobe3d.data.local.repository.TravelRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TravelViewModel(private val repository: TravelRepository) : ViewModel() {

    val paesiVisitati: StateFlow<Set<String>> = repository.codiciPaesiVisitati
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    val cittaVisitate: StateFlow<List<Citta>> = repository.cittaVisitate
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _queryRicerca = MutableStateFlow("")
    val queryRicerca: StateFlow<String> = _queryRicerca.asStateFlow()

    private val _risultatiRicerca = MutableStateFlow<List<com.example.worldglobe3d.data.local.repository.RisultatoRicerca>>(emptyList())
    val risultatiRicerca: StateFlow<List<com.example.worldglobe3d.data.local.repository.RisultatoRicerca>> = _risultatiRicerca.asStateFlow()

    private var ricercaJob: Job? = null

    fun onQueryChange(nuovaQuery: String) {
        _queryRicerca.value = nuovaQuery
        ricercaJob?.cancel()
        ricercaJob = viewModelScope.launch {
            delay(200)
            _risultatiRicerca.value = repository.cercaPaesiECitta(nuovaQuery)
        }
    }

    fun aggiungiCitta(citta: Citta, nota: String? = null) {
        viewModelScope.launch {
            repository.segnaCittaVisitata(citta, nota)
            _queryRicerca.value = ""
            _risultatiRicerca.value = emptyList()
        }
    }

    fun aggiungiPaeseDaRicerca(codicePaese: String) {
        viewModelScope.launch {
            repository.salvaOAttivaPaese(codicePaese, voto = null)
            _queryRicerca.value = ""
            _risultatiRicerca.value = emptyList()
        }
    }

    fun segnaPaese(codicePaese: String, voto: Int? = null) {
        viewModelScope.launch {
            repository.segnaSoloPaeseVisitato(codicePaese, voto)
        }
    }

    fun rimuoviPaese(codicePaese: String) {
        viewModelScope.launch {
            repository.rimuoviPaese(codicePaese)
        }
    }

    class Factory(private val repository: TravelRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(TravelViewModel::class.java)) {
                return TravelViewModel(repository) as T
            }
            throw IllegalArgumentException("Classe ViewModel sconosciuta")
        }
    }

    private val _dettaglioSelezionato = MutableStateFlow<com.example.worldglobe3d.data.local.repository.DettaglioVisita?>(null)
    val dettaglioSelezionato: StateFlow<com.example.worldglobe3d.data.local.repository.DettaglioVisita?> = _dettaglioSelezionato.asStateFlow()

    fun apriDettaglioCitta(citta: Citta) {
        viewModelScope.launch {
            _dettaglioSelezionato.value = repository.getDettaglioVisita(citta)
        }
    }

    fun chiudiDettaglio() {
        _dettaglioSelezionato.value = null
    }

    fun salvaDettagliVisita(cittaId: Int, codicePaese: String, nota: String?, voto: Int?) {
        viewModelScope.launch {
            repository.salvaDettagli(cittaId, codicePaese, nota, voto)
            _dettaglioSelezionato.value = null
        }
    }

    fun eliminaCittaVisitata(citta: Citta) {
        viewModelScope.launch {
            repository.rimuoviCitta(citta)
            _dettaglioSelezionato.value = null
        }
    }

    private val _paeseSelezionato = MutableStateFlow<com.example.worldglobe3d.data.local.repository.DettaglioPaese?>(null)
    val paeseSelezionato: StateFlow<com.example.worldglobe3d.data.local.repository.DettaglioPaese?> = _paeseSelezionato.asStateFlow()

    fun apriDettaglioPaese(codicePaese: String) {
        viewModelScope.launch {
            _paeseSelezionato.value = repository.getDettaglioPaese(codicePaese)
        }
    }

    fun chiudiDettaglioPaese() {
        _paeseSelezionato.value = null
    }

    fun salvaPaeseSelezionato(codicePaese: String, voto: Int?) {
        viewModelScope.launch {
            repository.salvaOAttivaPaese(codicePaese, voto)
            _paeseSelezionato.value = null
        }
    }

    fun eliminaPaeseSelezionato(codicePaese: String) {
        viewModelScope.launch {
            repository.rimuoviPaese(codicePaese)
            _paeseSelezionato.value = null
        }
    }

    private val _statistiche = MutableStateFlow<com.example.worldglobe3d.data.local.repository.StatisticheViaggio?>(null)
    val statistiche: StateFlow<com.example.worldglobe3d.data.local.repository.StatisticheViaggio?> = _statistiche.asStateFlow()

    fun apriStatistiche() {
        viewModelScope.launch {
            _statistiche.value = repository.getStatisticheViaggio()
        }
    }

    fun chiudiStatistiche() {
        _statistiche.value = null
    }

    private val _messaggioBackup = MutableStateFlow<String?>(null)
    val messaggioBackup: StateFlow<String?> = _messaggioBackup.asStateFlow()

    fun pulisciMessaggioBackup() {
        _messaggioBackup.value = null
    }

    fun preparaExportBackup(onJsonPronto: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val json = repository.esportaBackupJson()
                onJsonPronto(json)
            } catch (e: Exception) {
                _messaggioBackup.value = "Errore esportazione: ${e.message}"
            }
        }
    }

    fun importaBackupDaJson(jsonString: String) {
        viewModelScope.launch {
            try {
                val (numPaesi, numCitta) = repository.importaBackupJson(jsonString)
                _statistiche.value = repository.getStatisticheViaggio()
                _messaggioBackup.value = "Ripristinati $numPaesi paesi e $numCitta città"
            } catch (e: Exception) {
                _messaggioBackup.value = "File di backup non valido"
            }
        }
    }

    private val _mappaCaloreAttiva = MutableStateFlow(false)
    val mappaCaloreAttiva: StateFlow<Boolean> = _mappaCaloreAttiva.asStateFlow()

    val votiPaesi: StateFlow<Map<String, Int?>> = repository.osservaVotiPaesi()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun toggleMappaCalore() {
        _mappaCaloreAttiva.value = !_mappaCaloreAttiva.value
    }
}