<div align="center">

# WorldGlobe3D

**Esplora il mondo, traccia i tuoi viaggi e visualizza i tuoi progressi su un globo 3D interattivo e direttamente sulla schermata Home.**

![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Database](https://img.shields.io/badge/Database-Room_SQLite-4285F4?style=for-the-badge&logo=sqlite&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-F59E0B?style=for-the-badge)

</div>

---

## Panoramica

**WorldGlobe3D** è un'applicazione Android nativa progettata per gli appassionati di viaggi che desiderano tenere traccia dei paesi e delle città visitate in modo visivo e intuitivo. L'app combina una rappresentazione tridimensionale del globo terrestre con un diario di viaggio completo, statistiche dettagliate per continente e un widget personalizzato per la schermata Home che renderizza dinamicamente la mappa dei paesi esplorati.

---

## Funzionalità Principali

### Globo 3D Interattivo
* Visualizzazione tridimensionale della Terra con rotazione fluida ed evidenziazione cromatica in tempo reale dei paesi visitati.
* Sincronizzazione immediata con il database locale tramite flussi reattivi (`Kotlin Flow`).

### Diario di Viaggio (Paesi e Città)
* **Ricerca Intelligente:** motore di autocompletamento istantaneo su paesi e città, con risultati ordinati per popolazione per trovare subito le destinazioni principali.
* **Schede Dettagliate:** possibilità di salvare la data della visita, assegnare un voto (valutazione personale) e aggiungere note o ricordi per ogni singola città o nazione.
* **Coerenza Automatica dei Dati:** l'aggiunta di una città attiva automaticamente il relativo paese come "visitato"; allo stesso modo, la rimozione dell'ultima città visitata di una nazione aggiorna lo stato del paese tramite transazioni atomiche.

### Statistiche e Analisi Globale
* Suddivisione dettagliata dei progressi per singolo continente (*Europa, Asia, Africa, Nord America, Sud America, Oceania*).
* Calcolo automatico del numero totale di paesi visitati, città esplorate, media delle valutazioni assegnate e percentuale di completamento del mondo.

### Home Screen Widget (`TravelWidgetProvider`)
* **Rendering Grafico Custom:** generazione dinamica di una bitmap ad alta definizione su `Canvas` con effetto atmosfera radiale, ombreggiatura 3D della sfera oceanica e reticolo di meridiani e paralleli.
* **Mappatura Geografica Reale:** lettura dei poligoni geografici da `assets/countries.json` (identificati tramite codice **ISO 3166-1 alpha-3**) e colorazione dinamica dei paesi visitati.
* **Aggiornamento Automatico:** il widget si ridisegna istantaneamente ogni volta che viene aggiunto o rimosso un viaggio all'interno dell'app e funge da scorciatoia rapida per aprire `MainActivity`.

---

## Anteprima

| Globo 3D Interattivo | Ricerca & Diario Città | Statistiche Continenti | Home Screen Widget |
| :---: | :---: | :---: | :---: |
| ![Globo](screenshots/home.png) | ![Ricerca](screenshots/search.png) | ![Stats](screenshots/stats.png) | ![Widget](screenshots/widget.png) |

> *Nota: inserisci gli screenshot della tua app nella cartella `screenshots/` per visualizzare le anteprime in questa tabella.*

---

## Architettura e Tecnologie

Il progetto segue i principi dell'architettura Android moderna, separando la persistenza dei dati dalla logica di presentazione e dal rendering grafico:

* **Linguaggio:** Kotlin 100%
* **Database Locale (Room):**
  * `Paese` & `Citta`: tabelle anagrafiche pre-popolate con codici ISO alpha-3, continenti e dati demografici.
  * `SegnaPaese` & `SegnaCitta`: tabelle relazionali per memorizzare visite, date, voti e note dell'utente.
  * `TravelDao`: query SQL ottimizzate con `JOIN`, aggregazioni (`COUNT`, `AVG`), `Flow` reattivi e operazioni `@Transaction` per garantire l'integrità referenziale.
* **Programmazione Asincrona:** `Kotlin Coroutines` (`Dispatchers.IO`) per eseguire query al database, parsing JSON e generazione delle bitmap del widget senza mai bloccare il thread principale (UI).
* **Motore Grafico del Widget:**
  * **Proiezione Ortografica 3D:** conversione delle coordinate geografiche $(\text{latitudine}, \text{longitudine})$ in coordinate cartesiane $(x, y, z)$ su una sfera inclinata di $22^\circ$ e centrata su Europa/Africa.
  * **Gestione dell'Orizzonte:** proiezione matematica sul bordo della sfera dei vertici che superano l'emisfero visibile ($z < 0$), evitando artefatti visivi o linee di taglio per nazioni molto estese (come la Russia).
  * **Caching in Memoria:** i poligoni estratti da `countries.json` vengono mantenuti in una cache thread-safe (`@Volatile`) per azzerare i tempi di I/O nei successivi aggiornamenti del widget.

---

## Struttura del Progetto

```text
WorldGlobe3D/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── assets/
│   │   │   │   └── countries.json              # Coordinate poligonali e codici ISO alpha-3
│   │   │   ├── java/com/example/worldglobe3d/
│   │   │   │   ├── data/
│   │   │   │   │   └── local/
│   │   │   │   │       ├── AppDatabase.kt      # Istanza Singleton del database Room
│   │   │   │   │       ├── TravelDao.kt        # Query, Flow e transazioni atomiche
│   │   │   │   │       └── Entities.kt         # Entità Paese, Citta, SegnaPaese, SegnaCitta
│   │   │   │   ├── MainActivity.kt             # Schermata principale e gestione globo 3D
│   │   │   │   └── TravelWidgetProvider.kt     # AppWidgetProvider e motore grafico Canvas
│   │   │   ├── res/
│   │   │   │   ├── layout/
│   │   │   │   │   └── widget_travel_stats.xml # Layout grafico del widget Home
│   │   │   │   └── xml/
│   │   │   │       └── travel_widget_info.xml  # Metadati e dimensioni del widget
│   │   │   └── AndroidManifest.xml
│   └── build.gradle.kts
├── screenshots/                                # Immagini illustrative per il README
├── .gitignore
├── LICENSE
└── README.md
