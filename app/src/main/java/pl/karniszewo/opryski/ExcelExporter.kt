package pl.karniszewo.opryski

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream

fun exportToExcelAndShare(context: Context, records: List<SprayRecord>) {
    val workbook = XSSFWorkbook()
    val sheet = workbook.createSheet("Ewidencja opryskow")

    val headers = listOf(
        "Data i godzina", "Działka", "Uprawa", "Kod EPPO",
        "Nazwa ŚOR", "Nr zezwolenia", "Dawka", "Jednostka",
        "Powierzchnia (ha)", "Zużycie razem", "Przyczyna / Agrofag",
        "Faza BBCH", "Uwagi"
    )
    val headerRow = sheet.createRow(0)
    headers.forEachIndexed { index, title ->
        headerRow.createCell(index).setCellValue(title)
    }

    records.forEachIndexed { i, r ->
        val row = sheet.createRow(i + 1)
        row.createCell(0).setCellValue(r.dataCzas)
        row.createCell(1).setCellValue(r.dzialka)
        row.createCell(2).setCellValue(r.uprawa)
        row.createCell(3).setCellValue(r.kodEppo)
        row.createCell(4).setCellValue(r.srodekNazwa)
        row.createCell(5).setCellValue(r.nrZezwolenia)
        row.createCell(6).setCellValue(r.dawka)
        row.createCell(7).setCellValue(r.jednostkaDawki)
        row.createCell(8).setCellValue(r.powierzchniaHa)
        row.createCell(9).setCellValue(r.dawka * r.powierzchniaHa)
        row.createCell(10).setCellValue(r.przyczyna)
        row.createCell(11).setCellValue(r.bbch)
        row.createCell(12).setCellValue(r.uwagi)
    }

    val file = File(context.cacheDir, "ewidencja_opryskow.xlsx")
    FileOutputStream(file).use { out ->
        workbook.write(out)
    }
    workbook.close()

    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )

    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Eksportuj ewidencję (.xlsx)"))
}
