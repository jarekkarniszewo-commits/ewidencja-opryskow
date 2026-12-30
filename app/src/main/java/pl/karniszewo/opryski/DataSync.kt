package pl.karniszewo.opryski

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class CropOption(val name: String, val eppo: String)

val POLISH_CROPS = listOf(
    CropOption("Pszenica ozima", "TRZAW"),
    CropOption("Pszenica jara", "TRZAS"),
    CropOption("Rzepak ozimy", "BRSNW"),
    CropOption("Rzepak jary", "BRSNS"),
    CropOption("Jęczmień ozimy", "HORVW"),
    CropOption("Jęczmień jary", "HORVS"),
    CropOption("Żyto ozime", "SECCE"),
    CropOption("Pszenżyto ozime", "TTLSO"),
    CropOption("Owies", "AVESS"),
    CropOption("Kukurydza na ziarno", "ZEAMX"),
    CropOption("Kukurydza na kiszonkę", "ZEAMX"),
    CropOption("Burak cukrowy", "BEAVA"),
    CropOption("Ziemniak", "SOLTU"),
    CropOption("Groch siewny", "PIBSA"),
    CropOption("Łubin wąskolistny", "LUPAN"),
    CropOption("Łubin żółty", "LUPLU"),
    CropOption("Bobik", "VICFM"),
    CropOption("Soja", "GLXMA"),
    CropOption("Lucerna", "MEDSA"),
    CropOption("Trwałe użytki zielone (TUZ)", "GRASS")
)

/**
 * Pobiera aktualną listę ŚOR (nazwa + nr zezwolenia) z API dane.gov.pl (zbiór MRiRW).
 * Zwraca liczbę zaimportowanych rekordów.
 */
suspend fun updateSorDatabaseFromGov(sorDao: SorDao): Int = withContext(Dispatchers.IO) {
    val searchUrl = URL("https://api.dane.gov.pl/1.4/resources?q=rejestr+srodkow+ochrony+roslin+csv&per_page=10")
    val conn = (searchUrl.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10000
        readTimeout = 15000
        setRequestProperty("Accept", "application/json")
    }

    val response = conn.inputStream.bufferedReader().use { it.readText() }
    val dataArr = JSONObject(response).getJSONArray("data")

    var csvUrl: String? = null
    for (i in 0 until dataArr.length()) {
        val attrs = dataArr.getJSONObject(i).getJSONObject("attributes")
        val format = attrs.optString("format", "").lowercase()
        val fileUrl = attrs.optString("download_url", "")
        if (format.contains("csv") && fileUrl.startsWith("http")) {
            csvUrl = fileUrl
            break
        }
    }

    if (csvUrl == null) {
        throw IllegalStateException("Nie znaleziono pliku CSV z rejestrem ŚOR w dane.gov.pl")
    }

    val csvConn = (URL(csvUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10000
        readTimeout = 25000
    }

    val parsed = mutableMapOf<String, SorProduct>()
    BufferedReader(InputStreamReader(csvConn.inputStream, Charsets.UTF_8)).use { reader ->
        val header = reader.readLine()?.replace("\uFEFF", "") ?: return@use
        val sep = if (header.count { it == ';' } >= header.count { it == ',' }) ';' else ','
        val cols = header.split(sep).map { it.trim().lowercase() }

        val nameIdx = cols.indexOfFirst { it.contains("nazwa") }.takeIf { it >= 0 } ?: 0
        val permitIdx = cols.indexOfFirst { it.contains("zezwolen") || it.contains("numer") }.takeIf { it >= 0 } ?: 1

        reader.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split(sep)
            if (parts.size > maxOf(nameIdx, permitIdx)) {
                val nazwa = parts[nameIdx].trim().trim('"')
                val nr = parts[permitIdx].trim().trim('"')
                if (nazwa.isNotBlank() && nr.isNotBlank()) {
                    parsed[nr] = SorProduct(nrZezwolenia = nr, nazwa = nazwa)
                }
            }
        }
    }

    if (parsed.isNotEmpty()) {
        sorDao.clear()
        sorDao.insertAll(parsed.values.toList())
    }
    parsed.size
}
