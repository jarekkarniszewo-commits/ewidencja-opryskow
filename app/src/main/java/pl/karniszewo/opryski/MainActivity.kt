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
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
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
        val db = AppDatabase.getDatabase(this)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    OpryskiApp(db)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpryskiApp(db: AppDatabase) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val records by db.sprayDao().getAll().collectAsState(initial = emptyList())
    val fields by db.fieldDao().getAll().collectAsState(initial = emptyList())
    val sorList by db.sorDao().getAll().collectAsState(initial = emptyList())

    var showAddDialog by remember { mutableStateOf(false) }
    var showFieldsDialog by remember { mutableStateOf(false) }
    var isSyncingSor by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ewidencja oprysków") },
                actions = {
                    IconButton(onClick = { showFieldsDialog = true }) {
                        Icon(Icons.Default.Landscape, contentDescription = "Pola")
                    }
                    IconButton(
                        enabled = !isSyncingSor,
                        onClick = {
                            scope.launch {
                                isSyncingSor = true
                                try {
                                    val count = updateSorDatabaseFromGov(db.sorDao())
                                    Toast.makeText(context, "Zaktualizowano ŚOR: $count", Toast.LENGTH_LONG).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Błąd ŚOR: ${e.message}", Toast.LENGTH_LONG).show()
                                } finally {
                                    isSyncingSor = false
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = "Odśwież bazę ŚOR")
                    }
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
                        Icon(Icons.Default.Share, contentDescription = "Eksport Excel")
                    }
                }
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Utworzono przez JAREK Nowicki",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Dodaj oprysk")
            }
        }
    ) { padding ->
        if (records.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Brak wpisów. Kliknij +, aby dodać zabieg.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(records, key = { it.id }) { record ->
                    SprayCard(
                        record = record,
                        onDelete = { scope.launch(Dispatchers.IO) { db.sprayDao().delete(record) } }
                    )
                }
            }
        }

        if (showFieldsDialog) {
            FieldsDialog(
                fields = fields,
                onDismiss = { showFieldsDialog = false },
                onAdd = { field -> scope.launch(Dispatchers.IO) { db.fieldDao().insert(field) } },
                onDelete = { field -> scope.launch(Dispatchers.IO) { db.fieldDao().delete(field) } }
            )
        }

        if (showAddDialog) {
            AddSprayDialog(
                fields = fields,
                sorList = sorList,
                onDismiss = { showAddDialog = false },
                onSave = { newRecord ->
                    scope.launch(Dispatchers.IO) { db.sprayDao().insert(newRecord) }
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
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${record.srodekNazwa} (${record.dzialka})", fontWeight = FontWeight.SemiBold)
                Text(
                    "${record.dataCzas} • ${record.uprawa}" + if (record.kodEppo.isNotBlank()) " (${record.kodEppo})" else "",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Dawka: ${record.dawka}${record.jednostkaDawki} • ${record.powierzchniaHa} ha (razem:${"%.2f".format(zuzycie)})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text("Cel: ${record.przyczyna} \vert{} Zezw.:${record.nrZezwolenia}", style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Usuń")
            }
        }
    }
}

@Composable
fun FieldsDialog(
    fields: List<FieldEntity>,
    onDismiss: () -> Unit,
    onAdd: (FieldEntity) -> Unit,
    onDelete: (FieldEntity) -> Unit
) {
    var nazwa by remember { mutableStateOf("") }
    var nr by remember { mutableStateOf("") }
    var ha by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Moje pola") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nazwa, { nazwa = it }, label = { Text("Nazwa pola *") }, singleLine = true)
                Row(horizontalArrangement
