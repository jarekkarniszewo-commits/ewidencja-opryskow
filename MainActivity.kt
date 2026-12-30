package pl.karniszewo.opryski

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = AppDatabase.getDatabase(this).sprayDao()

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    OpryskiApp(dao)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpryskiApp(dao: SprayDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val records by dao.getAll().collectAsState(initial = emptyList())
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ewidencja oprysków") },
                actions = {
                    IconButton(onClick = {
                        if (records.isEmpty()) {
                            Toast.makeText(context, "Brak wpisów do eksportu", Toast.LENGTH_SHORT).show()
                        } else {
                            scope.launch(Dispatchers.IO) {
                                try {
                                    exportToExcelAndShare(context, records)
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, "Błąd eksportu: ${e.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Eksportuj do Excel (.xlsx)")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Dodaj oprysk")
            }
        }
    ) { padding ->
        if (records.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Brak wpisów. Kliknij +, aby dodać zabieg.")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(records, key = { it.id }) { record ->
                    SprayCard(
                        record = record,
                        onDelete = {
                            scope.launch(Dispatchers.IO) { dao.delete(record) }
                        }
                    )
                }
            }
        }

        if (showAddDialog) {
            AddSprayDialog(
                onDismiss = { showAddDialog = false },
                onSave = { newRecord ->
                    scope.launch(Dispatchers.IO) {
                        dao.insert(newRecord)
                    }
                    showAddDialog = false
                }
            )
        }
    }
}

@Composable
fun SprayCard(record: SprayRecord, onDelete: () -> Unit) {
    val zuzycie = record.dawka * record.powierzchniaHa
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${record.srodekNazwa} (${record.dzialka})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${record.dataCzas} • ${record.uprawa}" +
                        if (record.kodEppo.isNotBlank()) " (${record.kodEppo})" else "",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Dawka: ${record.dawka} ${record.jednostkaDawki} • ${record.powierzchniaHa} ha (razem: ${"%.2f".format(zuzycie)})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Cel: ${record.przyczyna} | Zezw.: ${record.nrZezwolenia}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (record.bbch.isNotBlank() || record.uwagi.isNotBlank()) {
                    Text(
                        text = listOfNotNull(
                            record.bbch.takeIf { it.isNotBlank() }?.let { "BBCH: $it" },
                            record.uwagi.takeIf { it.isNotBlank() }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Usuń")
            }
        }
    }
}

@Composable
fun AddSprayDialog(
    onDismiss: () -> Unit,
    onSave: (SprayRecord) -> Unit
) {
    val now = remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
    }
    var dataCzas by remember { mutableStateOf(now) }
    var dzialka by remember { mutableStateOf("") }
    var uprawa by remember { mutableStateOf("") }
    var kodEppo by remember { mutableStateOf("") }
    var srodek by remember { mutableStateOf("") }
    var nrZezwolenia by remember { mutableStateOf("") }
    var dawka by remember { mutableStateOf("") }
    var jednostka by remember { mutableStateOf("l/ha") }
    var powierzchnia by remember { mutableStateOf("") }
    var przyczyna by remember { mutableStateOf("") }
    var bbch by remember { mutableStateOf("") }
    var uwagi by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nowy zabieg") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(dataCzas, { dataCzas = it }, label = { Text("Data i godzina") }, singleLine = true)
                OutlinedTextField(dzialka, { dzialka = it }, label = { Text("Działka / Pole *") }, singleLine = true)
                OutlinedTextField(uprawa, { uprawa = it }, label = { Text("Uprawa *") }, singleLine = true)
                OutlinedTextField(kodEppo, { kodEppo = it }, label = { Text("Kod EPPO (opcj.)") }, singleLine = true)
                OutlinedTextField(srodek, { srodek = it }, label = { Text("Nazwa ŚOR *") }, singleLine = true)
                OutlinedTextField(nrZezwolenia, { nrZezwolenia = it }, label = { Text("Nr zezwolenia *") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        dawka, { dawka = it },
                        label = { Text("Dawka *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        jednostka, { jednostka = it },
                        label = { Text("Jedn.") },
                        singleLine = true,
                        modifier = Modifier.width(96.dp)
                    )
                }
                OutlinedTextField(
                    powierzchnia, { powierzchnia = it },
                    label = { Text("Powierzchnia (ha) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(przyczyna, { przyczyna = it }, label = { Text("Przyczyna / Agrofag *") }, singleLine = true)
                OutlinedTextField(bbch, { bbch = it }, label = { Text("Faza BBCH (opcj.)") }, singleLine = true)
                OutlinedTextField(uwagi, { uwagi = it }, label = { Text("Uwagi (opcj.)") })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val d = dawka.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val p = powierzchnia.replace(",", ".").toDoubleOrNull() ?: 0.0
                    if (dzialka.isNotBlank() && uprawa.isNotBlank() && srodek.isNotBlank() && d > 0 && p > 0) {
                        onSave(
                            SprayRecord(
                                dataCzas = dataCzas.trim(),
                                dzialka = dzialka.trim(),
                                uprawa = uprawa.trim(),
                                kodEppo = kodEppo.trim(),
                                srodekNazwa = srodek.trim(),
                                nrZezwolenia = nrZezwolenia.trim(),
                                dawka = d,
                                jednostkaDawki = jednostka.trim().ifBlank { "l/ha" },
                                powierzchniaHa = p,
                                przyczyna = przyczyna.trim(),
                                bbch = bbch.trim(),
                                uwagi = uwagi.trim()
                            )
                        )
                    }
                }
            ) {
                Text("Zapisz")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}
