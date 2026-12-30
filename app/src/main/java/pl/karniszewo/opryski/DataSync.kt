```kotlin
package pl.karniszewo.opryski

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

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

private fun openHttp(urlString: String, accept: String, timeoutMs: Int): HttpURLConnection {
    val normalized = if (urlString.startsWith("http://dane.gov.pl") || urlString.startsWith("http://api.dane.gov.pl")) {
        urlString.replaceFirst("http://", "https://")
    } else {
        urlString
    }
    return (URL(normalized).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        instanceFollowRedirects = true
        connectTimeout = timeoutMs
        readTimeout = timeoutMs
        setRequestProperty("Accept", accept)
        setRequestProperty("User-Agent", "EwidencjaOpryskow/1.0 (Android)")
    }
}

private fun splitCsvLine(line: String, sep: Char): List<String> {
    val result = mutableListOf<String>()
    val sb = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            c == '"' -> {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    sb.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            }
            c == sep && !inQuotes -> {
                result.add(sb.toString().trim())
                sb.clear()
            }
            else -> sb.append(c)
        }
        i++
    }
    result.add(sb.toString().trim())
    return result
}

private fun parseSorCsvBytes(bytes: ByteArray): Map<String, SorProduct> {
    val replacementChar = Char(0xFFFD)
    val utf8Text = String(bytes, Charsets.UTF_8)
    val text = if (utf8Text.count { it == replacementChar } > 5) {
        String(bytes, Charset.forName("Windows-1250"))
    } else {
        utf8Text
    }

    val parsed = mutableMapOf<String, SorProduct>()
    BufferedReader(text.reader()).use { reader ->
        val header = reader.readLine()?.replace("\uFEFF", "") ?: return parsed
        val sep = if (header.count { it == ';' } >= header.count { it == ',' }) ';' else ','
        val cols = splitCsvLine(header, sep).map { it.lowercase() }

        val nameIdx = cols.indexOfFirst { it.contains("nazwa") }.takeIf { it >= 0 } ?: 0
        val permitIdx = cols.indexOfFirst {
            it.contains("zezwolen") || it.contains("numer") || it.contains("nr")
        }.takeIf { it >= 0 } ?: 1

        reader.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = splitCsvLine(line, sep)
            if (parts.size > maxOf(nameIdx, permitIdx)) {
                val nazwa = parts[nameIdx].trim()
                val nr = parts[permitIdx].trim()
                if (nazwa.isNotBlank() && nr.isNotBlank()) {
                    parsed[nr] = SorProduct(nrZezwolenia = nr, nazwa = nazwa)
                }
            }
        }
    }
    return parsed
}

/**
 * Pobiera aktualną listę ŚOR (nazwa + nr zezwolenia) z API dane.gov.pl (zbiór MRiRW).
 * Zwraca liczbę zaimportowanych rekordów.
 */
suspend fun updateSorDatabaseFromGov(sorDao: SorDao): Int = withContext(Dispatchers.IO) {
    val searchUrl = "https://api.dane.gov.pl/1.4/resources?q=rejestr+srodkow+ochrony+roslin+csv&per_page=10"
    val response = openHttp(searchUrl, "application/json", 15_000).useConnText()
    val dataArr = JSONObject(response).optJSONArray("data")
        ?: throw IllegalStateException("Brak pola data w odpowiedzi dane.gov.pl")

    val candidateUrls = mutableListOf<String>()
    for (i in 0 until dataArr.length()) {
        val attrs = dataArr.getJSONObject(i).optJSONObject("attributes") ?: continue
        val format = attrs.optString("format", "").lowercase()
        val fileUrl = attrs.optString("download_url", "")
        if (format.contains("csv") && fileUrl.startsWith("http")) {
            candidateUrls.add(fileUrl)
        }
    }

    if (candidateUrls.isEmpty()) {
        throw IllegalStateException("Nie znaleziono pliku CSV z rejestrem ŚOR w dane.gov.pl")
    }

    var parsed: Map<String, SorProduct> = emptyMap()
    var lastError: Throwable? = null

    for (csvUrl in candidateUrls) {
        try {
            val bytes = openHttp(csvUrl, "text/csv,*/*", 25_000).useConnBytes()
            val candidateParsed = parseSorCsvBytes(bytes)
            if (candidateParsed.isNotEmpty()) {
                parsed = candidateParsed
                break
            }
        } catch (e: Throwable) {
            lastError = e
        }
    }

    if (parsed.isEmpty()) {
        throw IllegalStateException(
            "Nie udało się pobrać/sparsować CSV ŚOR: ${lastError?.javaClass?.simpleName}: ${lastError?.message ?: "brak danych"}"
        )
    }

    sorDao.clear()
    sorDao.insertAll(parsed.values.toList())
    parsed.size
}

private fun HttpURLConnection.useConnText(): String =
    inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }

private fun HttpURLConnection.useConnBytes(): ByteArray =
    inputStream.use { it.readBytes() }

```
