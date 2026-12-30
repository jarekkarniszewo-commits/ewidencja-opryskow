Gotowe — poniżej **pełny, uproszczony `MainActivity.kt`**, w którym:

* w górnym pasku masz 3 przyciski: **Pola** (lista rozwijana i dodawanie działek), **Odśwież ŚOR** (pobiera bazę z `dane.gov.pl`), **Eksport `.xlsx`**,
* w formularzu dodawania zabiegu wybierasz **Pole**, **Uprawę** i **Środek ŚOR** z prostych list rozwijanych (z automatycznym wpisaniem powierzchni, kodu EPPO i nr zezwolenia),
* na dole ekranu jest podpis **„Utworzono przez JAREK Nowicki”**.

```kotlin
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
                    "Dawka: ${record.dawka} ${record.jednostkaDawki} • ${record.powierzchniaHa} ha (razem: ${"%.2f".format(zuzycie)})",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text("Cel: ${record.przyczyna} | Zezw.: ${record.nrZezwolenia}", style = MaterialTheme.typography.bodySmall)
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(nr, { nr = it }, label = { Text("Nr działki") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        ha, { ha = it },
                        label = { Text("Ha *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.width(96.dp)
                    )
                }
                Button(onClick = {
                    val area = ha.replace(",", ".").toDoubleOrNull() ?: 0.0
                    if (nazwa.isNotBlank() && area > 0) {
                        onAdd(FieldEntity(nazwa = nazwa.trim(), nrDzialki = nr.trim(), powierzchniaHa = area))
                        nazwa = ""; nr = ""; ha = ""
                    }
                }) { Text("Dodaj pole") }

                HorizontalDivider()
                Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                    fields.forEach { f ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(f.displayLabel(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            IconButton(onClick = { onDelete(f) }) { Icon(Icons.Default.Delete, contentDescription = "Usuń pole") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSprayDialog(
    fields: List<FieldEntity>,
    sorList: List<SorProduct>,
    onDismiss: () -> Unit,
    onSave: (SprayRecord) -> Unit
) {
    val now = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date()) }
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

    var fieldExpanded by remember { mutableStateOf(false) }
    var cropExpanded by remember { mutableStateOf(false) }
    var sorExpanded by remember { mutableStateOf(false) }

    val filteredSor = remember(srodek, sorList) {
        if (srodek.isBlank()) sorList.take(20)
        else sorList.filter { it.nazwa.contains(srodek, ignoreCase = true) }.take(20)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nowy zabieg") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(dataCzas, { dataCzas = it }, label = { Text("Data i godzina") }, singleLine = true)

                ExposedDropdownMenuBox(expanded = fieldExpanded, onExpandedChange = { fieldExpanded = it }) {
                    OutlinedTextField(
                        value = dzialka,
                        onValueChange = { dzialka = it },
                        label = { Text("Pole / Działka *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(fieldExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        singleLine = true
                    )
                    ExposedDropdownMenu(expanded = fieldExpanded, onDismissRequest = { fieldExpanded = false }) {
                        fields.forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.displayLabel()) },
                                onClick = {
                                    dzialka = if (f.nrDzialki.isNotBlank()) "${f.nrDzialki} - ${f.nazwa}" else f.nazwa
                                    powierzchnia = f.powierzchniaHa.toString()
                                    fieldExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = cropExpanded, onExpandedChange = { cropExpanded = it }) {
                    OutlinedTextField(
                        value = uprawa,
                        onValueChange = { uprawa = it },
                        label = { Text("Uprawa (PL) *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(cropExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        singleLine = true
                    )
                    ExposedDropdownMenu(expanded = cropExpanded, onDismissRequest = { cropExpanded = false }) {
                        POLISH_CROPS.forEach { crop ->
                            DropdownMenuItem(
                                text = { Text("${crop.name} (${crop.eppo})") },
                                onClick = {
                                    uprawa = crop.name
                                    kodEppo = crop.eppo
                                    cropExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = sorExpanded, onExpandedChange = { sorExpanded = it }) {
                    OutlinedTextField(
                        value = srodek,
                        onValueChange = { srodek = it; sorExpanded = true },
                        label = { Text("Środek ŚOR (baza MRiRW) *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(sorExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        singleLine = true
                    )
                    ExposedDropdownMenu(expanded = sorExpanded && filteredSor.isNotEmpty(), onDismissRequest = { sorExpanded = false }) {
                        filteredSor.forEach { item ->
                            DropdownMenuItem(
                                text = { Text("${item.nazwa} (${item.nrZezwolenia})") },
                                onClick = {
                                    srodek = item.nazwa
                                    nrZezwolenia = item.nrZezwolenia
                                    sorExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(nrZezwolenia, { nrZezwolenia = it }, label = { Text("Nr zezwolenia *") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        dawka, { dawka = it }, label = { Text("Dawka *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(jednostka, { jednostka = it }, label = { Text("Jedn.") }, singleLine = true, modifier = Modifier.width(90.dp))
                }
                OutlinedTextField(
                    powierzchnia, { powierzchnia = it }, label = { Text("Powierzchnia (ha) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true
                )
                OutlinedTextField(przyczyna, { przyczyna = it }, label = { Text("Przyczyna / Agrofag *") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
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
                            przyczyna = przyczyna.trim()
                        )
                    )
                }
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } }
    )
}

```
