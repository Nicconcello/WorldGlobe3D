package com.example.worldglobe3d

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.worldglobe3d.data.local.AppDatabase
import com.example.worldglobe3d.data.local.repository.DettaglioPaese
import com.example.worldglobe3d.data.local.repository.DettaglioVisita
import com.example.worldglobe3d.data.local.repository.TravelRepository
import com.example.worldglobe3d.ui.theme.CountryShape
import com.example.worldglobe3d.ui.theme.TravelViewModel
import com.example.worldglobe3d.ui.theme.WorldGlobe3DTheme
import com.example.worldglobe3d.ui.theme.WorldGlobeCanvas
import com.example.worldglobe3d.ui.theme.loadCountriesFromAssets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.worldglobe3d.data.local.repository.RisultatoRicerca
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.worldglobe3d.data.local.repository.StatisticheViaggio
import java.util.Locale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = AppDatabase.getDatabase(applicationContext)
        val repository = TravelRepository(db.travelDao())
        val factory = TravelViewModel.Factory(repository)

        setContent {
            WorldGlobe3DTheme {
                val viewModel: TravelViewModel = viewModel(factory = factory)
                WorldGlobeScreen(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldGlobeScreen(viewModel: TravelViewModel) {
    val context = LocalContext.current
    val paesiVisitati by viewModel.paesiVisitati.collectAsState()
    val cittaVisitate by viewModel.cittaVisitate.collectAsState()
    LaunchedEffect(paesiVisitati, cittaVisitate) {
        TravelWidgetProvider.aggiornaTuttiIWidget(context)
    }
    val idsCittaVisitate = remember(cittaVisitate) { cittaVisitate.map { it.id }.toSet() }
    val query by viewModel.queryRicerca.collectAsState()
    val risultati by viewModel.risultatiRicerca.collectAsState()
    val dettaglioSelezionato by viewModel.dettaglioSelezionato.collectAsState()
    val paeseSelezionato by viewModel.paeseSelezionato.collectAsState()
    val statistiche by viewModel.statistiche.collectAsState()

    val mappaCaloreAttiva by viewModel.mappaCaloreAttiva.collectAsState()
    val votiPaesi by viewModel.votiPaesi.collectAsState()

    val messaggioBackup by viewModel.messaggioBackup.collectAsState()
    var jsonDaSalvare by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val contenuto = jsonDaSalvare
        if (uri != null && contenuto != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(contenuto.toByteArray(Charsets.UTF_8))
            }
            jsonDaSalvare = null
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val testo = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readText()
            }
            if (testo != null) {
                viewModel.importaBackupDaJson(testo)
            }
        }
    }

    var countries by remember { mutableStateOf(emptyList<CountryShape>()) }
    var targetLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    LaunchedEffect(Unit) {
        countries = withContext(Dispatchers.IO) {
            loadCountriesFromAssets(context)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050B14))
    ) {
        // 1. Globo 3D interattivo con Tap-to-Select sui paesi
        WorldGlobeCanvas(
            countries = countries,
            paesiVisitati = paesiVisitati,
            cittaVisitate = cittaVisitate,
            targetLocation = targetLocation,
            mappaCaloreAttiva = mappaCaloreAttiva,
            votiPaesi = votiPaesi,
            onCountryClick = { iso -> viewModel.apriDettaglioPaese(iso) }
        )

        // 2. Barra superiore: Statistiche + Ricerca Città
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip(
                    label = "Paesi",
                    value = paesiVisitati.size.toString(),
                    onClick = { viewModel.apriStatistiche() }
                )
                StatChip(
                    label = "Città",
                    value = cittaVisitate.size.toString(),
                    onClick = { viewModel.apriStatistiche() }
                )

                StatChip(
                    label = if (mappaCaloreAttiva) "Voti" else "Standard",
                    value = "★",
                    onClick = { viewModel.toggleMappaCalore() }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.onQueryChange(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Cerca una città o un paese") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Pulisci")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF0F172A).copy(alpha = 0.92f),
                    unfocusedContainerColor = Color(0xFF0F172A).copy(alpha = 0.85f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            if (risultati.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .heightIn(max = 260.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                ) {
                    LazyColumn {
                        items(risultati) { item ->
                            when (item) {
                                is RisultatoRicerca.PaeseItem -> {
                                    val paese = item.paese
                                    val giaVisitato = paese.codice in paesiVisitati
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.aggiungiPaeseDaRicerca(paese.codice)
                                                // Calcola il centro approssimativo del paese per ruotare il globo
                                                countries.find { it.iso == paese.codice }
                                                    ?.polygons?.maxByOrNull { it.size }
                                                    ?.let { ring ->
                                                        val avgLon = ring.map { it.first.toDouble() }.average()
                                                        val avgLat = ring.map { it.second.toDouble() }.average()
                                                        targetLocation = Pair(avgLat, avgLon)
                                                    }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(paese.nomeING, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text(
                                                "Paese • ${paese.codice} • ${paese.continente}",
                                                color = Color(0xFF38BDF8),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Text(
                                            text = if (giaVisitato) "Visitato ✓" else "+ Paese",
                                            color = if (giaVisitato) Color(0xFF94A3B8) else Color(0xFF10B981),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                is RisultatoRicerca.CittaItem -> {
                                    val citta = item.citta
                                    val giaVisitata = citta.id in idsCittaVisitate
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (!giaVisitata) {
                                                    viewModel.aggiungiCitta(citta)
                                                } else {
                                                    viewModel.onQueryChange("")
                                                }
                                                targetLocation = Pair(citta.latitudine, citta.longitudine)
                                            }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(citta.nome, color = Color.White, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${citta.codicePaese} • ${citta.numeroAbitanti} ab.",
                                                color = Color(0xFF94A3B8),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Text(
                                            text = if (giaVisitata) "Visitata ✓" else "+ Città",
                                            color = if (giaVisitata) Color(0xFF94A3B8) else Color(0xFF10B981),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Barra inferiore con le città visitate
        if (cittaVisitate.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(cittaVisitate) { citta ->
                    AssistChip(
                        onClick = {
                            targetLocation = Pair(citta.latitudine, citta.longitudine)
                            viewModel.apriDettaglioCitta(citta)
                        },
                        label = { Text("${citta.nome} (${citta.codicePaese})", color = Color.White) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = Color(0xFF1E293B).copy(alpha = 0.9f)
                        )
                    )
                }
            }
        }

        // 4. Scheda Dettaglio Città
        dettaglioSelezionato?.let { dettaglio ->
            ModalBottomSheet(
                onDismissRequest = { viewModel.chiudiDettaglio() },
                containerColor = Color(0xFF0F172A),
                contentColor = Color.White
            ) {
                DettaglioVisitaSheet(
                    dettaglio = dettaglio,
                    onSalva = { nota, voto ->
                        viewModel.salvaDettagliVisita(
                            cittaId = dettaglio.citta.id,
                            codicePaese = dettaglio.citta.codicePaese,
                            nota = nota,
                            voto = voto
                        )
                    },
                    onElimina = {
                        viewModel.eliminaCittaVisitata(dettaglio.citta)
                    }
                )
            }
        }

        // 5. Scheda Dettaglio Paese (tocco diretto sul globo)
        paeseSelezionato?.let { dettaglioPaese ->
            ModalBottomSheet(
                onDismissRequest = { viewModel.chiudiDettaglioPaese() },
                containerColor = Color(0xFF0F172A),
                contentColor = Color.White
            ) {
                DettaglioPaeseSheet(
                    dettaglio = dettaglioPaese,
                    onSalva = { voto ->
                        viewModel.salvaPaeseSelezionato(dettaglioPaese.codice, voto)
                    },
                    onElimina = {
                        viewModel.eliminaPaeseSelezionato(dettaglioPaese.codice)
                    }
                )
            }
        }

        // 6. Scheda Statistiche di Viaggio
        statistiche?.let { stats ->
            ModalBottomSheet(
                onDismissRequest = {
                    viewModel.pulisciMessaggioBackup()
                    viewModel.chiudiStatistiche()
                },
                containerColor = Color(0xFF0F172A),
                contentColor = Color.White
            ) {
                StatisticheSheet(
                    stats = stats,
                    totaleCittaVisitate = cittaVisitate.size,
                    messaggioBackup = messaggioBackup,
                    onEsportaBackup = {
                        viewModel.preparaExportBackup { json ->
                            jsonDaSalvare = json
                            exportLauncher.launch("worldglobe_backup.json")
                        }
                    },
                    onImportaBackup = {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )
            }
        }
    }
}

@Composable
private fun DettaglioPaeseSheet(
    dettaglio: DettaglioPaese,
    onSalva: (voto: Int?) -> Unit,
    onElimina: () -> Unit
) {
    val giaVisitato = dettaglio.segnaPaese != null
    var voto by remember(dettaglio) { mutableStateOf(dettaglio.segnaPaese?.voto) }

    val nomePaese = dettaglio.paese?.nomeING ?: dettaglio.codice
    val continente = dettaglio.paese?.continente ?: ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = nomePaese,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = listOf(dettaglio.codice, continente).filter { it.isNotEmpty() }.joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8)
            )
            Text(
                text = if (giaVisitato) "Visitato (${dettaglio.segnaPaese?.data})" else "Non ancora visitato",
                style = MaterialTheme.typography.bodySmall,
                color = if (giaVisitato) Color(0xFF10B981) else Color(0xFF64748B)
            )
        }

        HorizontalDivider(color = Color(0xFF1E293B))

        // Voto del Paese
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Valutazione del paese",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFCBD5E1)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 1..5) {
                    val selezionata = (voto ?: 0) >= i
                    IconButton(
                        onClick = { voto = if (voto == i) null else i },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Stella $i",
                            tint = if (selezionata) Color(0xFFFBBF24) else Color(0xFF475569),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }

        // Elenco eventuali città visitate in questo paese
        if (dettaglio.cittaVisitate.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Città visitate (${dettaglio.cittaVisitate.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFCBD5E1)
                )
                Text(
                    text = dettaglio.cittaVisitate.joinToString(", ") { it.nome },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF94A3B8)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (giaVisitato) {
                OutlinedButton(
                    onClick = onElimina,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rimuovi")
                }
            }

            Button(
                onClick = { onSalva(voto) },
                modifier = Modifier.weight(1.5f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF10B981),
                    contentColor = Color(0xFF050B14)
                )
            ) {
                Text(
                    text = if (giaVisitato) "Salva voto" else "Segna come visitato",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun DettaglioVisitaSheet(
    dettaglio: DettaglioVisita,
    onSalva: (nota: String, voto: Int?) -> Unit,
    onElimina: () -> Unit
) {
    var nota by remember(dettaglio) { mutableStateOf(dettaglio.segnaCitta?.nota ?: "") }
    var voto by remember(dettaglio) { mutableStateOf(dettaglio.segnaCitta?.voto) }

    val nomePaese = dettaglio.paese?.nomeING ?: dettaglio.citta.codicePaese
    val dataVisita = dettaglio.segnaCitta?.data ?: dettaglio.segnaPaese?.data ?: "-"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = dettaglio.citta.nome,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "$nomePaese (${dettaglio.citta.codicePaese}) • ${dettaglio.citta.numeroAbitanti} ab.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8)
            )
            Text(
                text = "Aggiunta il $dataVisita",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF10B981)
            )
        }

        HorizontalDivider(color = Color(0xFF1E293B))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Voto per ${dettaglio.citta.nome}",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFCBD5E1)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 1..5) {
                    val selezionata = (voto ?: 0) >= i
                    IconButton(
                        onClick = { voto = if (voto == i) null else i },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Stella $i",
                            tint = if (selezionata) Color(0xFFFBBF24) else Color(0xFF475569),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = nota,
            onValueChange = { nota = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Note di viaggio su ${dettaglio.citta.nome}") },
            placeholder = { Text("Ricordi, posti preferiti, ristoranti...") },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF1E293B),
                unfocusedContainerColor = Color(0xFF1E293B),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFF10B981),
                unfocusedBorderColor = Color(0xFF334155)
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onElimina,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Elimina")
            }

            Button(
                onClick = { onSalva(nota, voto) },
                modifier = Modifier.weight(1.5f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF10B981),
                    contentColor = Color(0xFF050B14)
                )
            ) {
                Text("Salva", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1E293B).copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(value, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
            Text(label, color = Color(0xFFCBD5E1), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun StatisticheSheet(
    stats: StatisticheViaggio,
    totaleCittaVisitate: Int,
    messaggioBackup: String?,
    onEsportaBackup: () -> Unit,
    onImportaBackup: () -> Unit
) {
    val percFormattata = String.format(Locale.getDefault(), "%.1f%%", stats.percentualeMondo)
    val mediaFormattata = stats.mediaVoti?.let {
        String.format(Locale.getDefault(), "%.1f ★", it)
    } ?: "-"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Statistiche di Viaggio",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        // Barra progresso mondo esplorato
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Mondo esplorato", color = Color(0xFFCBD5E1))
                Text(
                    "${stats.paesiVisitati} / ${stats.paesiTotali} ($percFormattata)",
                    color = Color(0xFF10B981),
                    fontWeight = FontWeight.Bold
                )
            }
            LinearProgressIndicator(
                progress = { (stats.percentualeMondo / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp),
                color = Color(0xFF10B981),
                trackColor = Color(0xFF1E293B)
            )
        }

        // 3 riquadri riassuntivi
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryBox(title = "Paesi", value = stats.paesiVisitati.toString(), modifier = Modifier.weight(1f))
            SummaryBox(title = "Città", value = totaleCittaVisitate.toString(), modifier = Modifier.weight(1f))
            SummaryBox(title = "Voto medio", value = mediaFormattata, modifier = Modifier.weight(1f))
        }

        HorizontalDivider(color = Color(0xFF1E293B))

        Text(
            text = "Esplorazione per continente",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )

        for (cont in stats.perContinente) {
            val progress = if (cont.totale > 0) cont.visitati.toFloat() / cont.totale else 0f
            val nomeContinente = when (cont.continente) {
                "EU" -> "Europa"
                "AS" -> "Asia"
                "NA" -> "Nord America"
                "SA" -> "Sud America"
                "AF" -> "Africa"
                "OC" -> "Oceania"
                "AN" -> "Antartide"
                else -> cont.continente
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(nomeContinente, color = Color(0xFFE2E8F0))
                    Text(
                        "${cont.visitati} / ${cont.totale}",
                        color = if (cont.visitati > 0) Color(0xFF10B981) else Color(0xFF64748B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = Color(0xFF38BDF8),
                    trackColor = Color(0xFF1E293B)
                )
            }
        }

        HorizontalDivider(color = Color(0xFF1E293B))

        Text(
            text = "Backup dati",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onImportaBackup,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF38BDF8))
            ) {
                Text("Importa JSON")
            }

            Button(
                onClick = onEsportaBackup,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF10B981),
                    contentColor = Color(0xFF050B14)
                )
            ) {
                Text("Esporta JSON", fontWeight = FontWeight.Bold)
            }
        }

        messaggioBackup?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF10B981)
            )
        }
    }
}

@Composable
private fun SummaryBox(title: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1E293B)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(value, color = Color(0xFF10B981), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(title, color = Color(0xFF94A3B8), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, onClick: () -> Unit = {}) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1E293B).copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(value, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
            Text(label, color = Color(0xFFCBD5E1), style = MaterialTheme.typography.bodySmall)
        }
    }
}
