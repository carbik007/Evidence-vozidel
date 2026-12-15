package cz.fleetcore.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import cz.fleetcore.app.data.FleetEventEntity
import cz.fleetcore.app.data.ServiceRecordEntity
import cz.fleetcore.app.data.VehicleEntity
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object ExportManager {
    private val dateFormat = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

    fun exportPdf(
        context: Context,
        output: Uri,
        vehicle: VehicleEntity,
        services: List<ServiceRecordEntity>,
        events: List<FleetEventEntity>
    ) {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 34f
        val contentWidth = pageWidth - margin * 2
        val green = Color.rgb(8, 117, 54)
        val dark = Color.rgb(36, 42, 38)
        val gray = Color.rgb(105, 112, 107)
        val light = Color.rgb(239, 244, 240)
        val lineColor = Color.rgb(205, 214, 207)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 20f; typeface = Typeface.DEFAULT_BOLD
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 9.5f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark; textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gray; textSize = 8.7f; typeface = Typeface.DEFAULT_BOLD
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark; textSize = 9.4f
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gray; textSize = 8.2f
        }
        val tableHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD
        }
        val tablePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark; textSize = 8.2f
        }
        val fillPaint = Paint().apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 0.8f; color = lineColor
        }

        var pageNumber = 0
        lateinit var page: PdfDocument.Page
        lateinit var canvas: android.graphics.Canvas
        var y = 0f

        fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
            if (text.isBlank()) return emptyList()
            val words = text.replace("\n", " \n ").split(" ")
            val lines = mutableListOf<String>()
            var current = ""
            for (word in words) {
                if (word == "\n") {
                    if (current.isNotBlank()) lines += current
                    current = ""
                    continue
                }
                val candidate = if (current.isBlank()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) current = candidate
                else {
                    if (current.isNotBlank()) lines += current
                    current = word
                }
            }
            if (current.isNotBlank()) lines += current
            return lines
        }

        fun drawFooter() {
            val fy = pageHeight - 20f
            canvas.drawLine(margin, fy - 10f, pageWidth - margin, fy - 10f, strokePaint)
            canvas.drawText("FleetCore • Technický protokol vozidla", margin, fy, smallPaint)
            val pn = "Strana $pageNumber"
            canvas.drawText(pn, pageWidth - margin - smallPaint.measureText(pn), fy, smallPaint)
        }

        fun drawHeader() {
            fillPaint.color = green
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 82f, fillPaint)
            val icon = runCatching { BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher) }.getOrNull()
            if (icon != null) {
                canvas.drawBitmap(icon, null, RectF(margin, 15f, margin + 52f, 67f), null)
            }
            val tx = margin + 64f
            canvas.drawText("FleetCore", tx, 35f, titlePaint)
            canvas.drawText("TECHNICKÝ PROTOKOL VOZIDLA", tx, 54f, subtitlePaint)
            val generated = "Vygenerováno: ${dateTimeFormat.format(Date())}"
            canvas.drawText(generated, pageWidth - margin - subtitlePaint.measureText(generated), 66f, subtitlePaint)
            y = 104f
        }

        fun newPage() {
            if (pageNumber > 0) {
                drawFooter()
                document.finishPage(page)
            }
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            drawHeader()
        }

        fun ensure(height: Float) {
            if (y + height > pageHeight - 45f) newPage()
        }

        fun section(title: String) {
            ensure(31f)
            fillPaint.color = light
            canvas.drawRoundRect(RectF(margin, y, pageWidth - margin, y + 24f), 5f, 5f, fillPaint)
            canvas.drawText(title.uppercase(Locale.getDefault()), margin + 10f, y + 16f, sectionPaint)
            y += 32f
        }

        fun infoRow(label: String, value: String) {
            if (value.isBlank()) return
            val labelW = 128f
            val lines = wrap(value, valuePaint, contentWidth - labelW - 12f)
            val h = max(24f, 11f + lines.size * 12f)
            ensure(h)
            canvas.drawRect(RectF(margin, y, pageWidth - margin, y + h), strokePaint)
            fillPaint.color = Color.rgb(248, 250, 248)
            canvas.drawRect(RectF(margin, y, margin + labelW, y + h), fillPaint)
            canvas.drawLine(margin + labelW, y, margin + labelW, y + h, strokePaint)
            canvas.drawText(label, margin + 7f, y + 15f, labelPaint)
            var ty = y + 15f
            lines.forEach { line ->
                canvas.drawText(line, margin + labelW + 7f, ty, valuePaint)
                ty += 12f
            }
            y += h
        }

        fun tableHeader(cols: List<Pair<String, Float>>) {
            ensure(25f)
            fillPaint.color = green
            canvas.drawRect(RectF(margin, y, pageWidth - margin, y + 22f), fillPaint)
            var x = margin
            cols.forEach { (name, w) ->
                canvas.drawText(name, x + 5f, y + 14.5f, tableHeadPaint)
                x += w
            }
            y += 22f
        }

        fun tableRow(values: List<String>, widths: List<Float>) {
            val wrapped = values.mapIndexed { i, v -> wrap(v, tablePaint, widths[i] - 10f) }
            val lines = wrapped.maxOfOrNull { max(1, it.size) } ?: 1
            val h = max(23f, 8f + lines * 11f)
            ensure(h)
            var x = margin
            values.indices.forEach { i ->
                val w = widths[i]
                canvas.drawRect(RectF(x, y, x + w, y + h), strokePaint)
                var ty = y + 14f
                wrapped[i].ifEmpty { listOf("") }.forEach { line ->
                    canvas.drawText(line, x + 5f, ty, tablePaint)
                    ty += 11f
                }
                x += w
            }
            y += h
        }

        newPage()

        section("Identifikace vozidla")
        vehicle.photoUri?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(raw))?.use { input ->
                    val bitmap = BitmapFactory.decodeStream(input) ?: return@use
                    val maxW = contentWidth
                    val maxH = 155f
                    val scale = minOf(maxW / bitmap.width, maxH / bitmap.height)
                    val w = bitmap.width * scale
                    val h = bitmap.height * scale
                    ensure(h + 10f)
                    val left = margin + (contentWidth - w) / 2f
                    canvas.drawBitmap(bitmap, null, RectF(left, y, left + w, y + h), null)
                    y += h + 10f
                }
            }
        }
        infoRow("SPZ", vehicle.plate)
        infoRow("Typ", vehicle.type)
        infoRow("Značka / model", vehicle.makeModel)
        infoRow("VIN", vehicle.vin)
        infoRow("Rok výroby", vehicle.year?.toString().orEmpty())
        infoRow("Aktuální stav", vehicle.currentKm?.let { "$it km" }.orEmpty())
        infoRow("Poznámka", vehicle.description)

        section("Technické údaje")
        infoRow("Výrobce", vehicle.manufacturer)
        infoRow("Model", vehicle.model)
        infoRow("Typ vozidla", vehicle.vehicleType)
        infoRow("Karoserie", vehicle.bodyClass)
        infoRow("Palivo", vehicle.fuelType)
        infoRow("Objem motoru", vehicle.displacementL.takeIf { it.isNotBlank() }?.let { "$it l" }.orEmpty())
        infoRow("Válce", vehicle.cylinders)
        infoRow("Výkon", vehicle.enginePowerKw.takeIf { it.isNotBlank() }?.let { "$it kW" }.orEmpty())
        infoRow("Převodovka", vehicle.transmission)
        infoRow("Pohon", vehicle.driveType)
        infoRow("Země výroby", vehicle.plantCountry)
        infoRow("Huštění pneumatik", vehicle.tirePressureNote)

        section("Pojištění")
        infoRow("Pojišťovna", vehicle.insuranceCompany)
        vehicle.insuranceValidToMillis?.let { infoRow("Platnost do", dateFormat.format(Date(it))) }

        section("Termínované události")
        if (events.isEmpty()) {
            infoRow("Stav", "Žádné zaznamenané termíny")
        } else {
            val widths = listOf(155f, 82f, 85f, contentWidth - 322f)
            tableHeader(listOf("Událost" to widths[0], "Datum" to widths[1], "Nájezd" to widths[2], "Poznámka" to widths[3]))
            events.sortedBy { it.dueDateMillis }.forEach { e ->
                tableRow(
                    listOf(
                        e.title,
                        dateFormat.format(Date(e.dueDateMillis)),
                        e.dueKm?.let { "$it km" }.orEmpty(),
                        buildString {
                            if (e.note.isNotBlank()) append(e.note)
                            if (e.reminderDays.isNotBlank()) {
                                if (isNotBlank()) append(" • ")
                                append("upozornění ${e.reminderDays} dní")
                            }
                        }
                    ), widths
                )
            }
        }
        y += 8f

        section("Servisní historie")
        if (services.isEmpty()) {
            infoRow("Stav", "Žádné servisní záznamy")
        } else {
            val widths = listOf(145f, 76f, 68f, 70f, contentWidth - 359f)
            tableHeader(listOf("Servisní úkon" to widths[0], "Datum" to widths[1], "Km" to widths[2], "Cena" to widths[3], "Poznámka" to widths[4]))
            services.sortedByDescending { it.dateMillis }.forEach { s ->
                val note = buildString {
                    if (s.note.isNotBlank()) append(s.note)
                    s.nextDueDateMillis?.let {
                        if (isNotBlank()) append(" • ")
                        append("další ${dateFormat.format(Date(it))}")
                    }
                    s.nextDueKm?.let {
                        if (isNotBlank()) append(" • ")
                        append("další při $it km")
                    }
                }
                tableRow(
                    listOf(
                        s.title,
                        dateFormat.format(Date(s.dateMillis)),
                        s.km?.toString().orEmpty(),
                        s.price?.let { String.format(Locale.getDefault(), "%.2f", it) }.orEmpty(),
                        note
                    ), widths
                )
            }
        }

        drawFooter()
        document.finishPage(page)
        context.contentResolver.openOutputStream(output)?.use { document.writeTo(it) }
        document.close()
    }

    fun exportXls(
        context: Context,
        output: Uri,
        vehicle: VehicleEntity,
        services: List<ServiceRecordEntity>,
        events: List<FleetEventEntity>
    ) {
        fun xml(value: Any?): String = value?.toString().orEmpty()
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;")
        fun cell(value: Any?) = "<Cell><Data ss:Type=\"String\">${xml(value)}</Data></Cell>"
        fun row(vararg values: Any?) = "<Row>${values.joinToString("") { cell(it) }}</Row>"

        val content = buildString {
            append("<?xml version=\"1.0\"?>")
            append("<?mso-application progid=\"Excel.Sheet\"?>")
            append("<Workbook xmlns=\"urn:schemas-microsoft-com:office:spreadsheet\" xmlns:ss=\"urn:schemas-microsoft-com:office:spreadsheet\">")
            append("<Worksheet ss:Name=\"Vozidlo\"><Table>")
            append(row("Pole", "Hodnota"))
            listOf(
                "SPZ" to vehicle.plate, "Typ" to vehicle.type, "Značka / model" to vehicle.makeModel,
                "VIN" to vehicle.vin, "Rok" to vehicle.year, "Aktuální km" to vehicle.currentKm,
                "Poznámka" to vehicle.description, "Výrobce" to vehicle.manufacturer, "Model" to vehicle.model,
                "Typ vozidla" to vehicle.vehicleType, "Karoserie" to vehicle.bodyClass, "Palivo" to vehicle.fuelType,
                "Objem [l]" to vehicle.displacementL, "Válce" to vehicle.cylinders, "Výkon [kW]" to vehicle.enginePowerKw,
                "Převodovka" to vehicle.transmission, "Pohon" to vehicle.driveType, "Země výroby" to vehicle.plantCountry,
                "Pojišťovna" to vehicle.insuranceCompany,
                "Huštění pneumatik" to vehicle.tirePressureNote,
                "Pojištění do" to vehicle.insuranceValidToMillis?.let { dateFormat.format(Date(it)) }
            ).forEach { append(row(it.first, it.second)) }
            append("</Table></Worksheet>")

            append("<Worksheet ss:Name=\"Terminy\"><Table>")
            append(row("Název", "Datum", "Upozornění [dny]", "Nájezd [km]", "Poznámka"))
            events.sortedBy { it.dueDateMillis }.forEach { e ->
                append(row(e.title, dateFormat.format(Date(e.dueDateMillis)), e.reminderDays, e.dueKm, e.note))
            }
            append("</Table></Worksheet>")

            append("<Worksheet ss:Name=\"Servis\"><Table>")
            append(row("Úkon", "Datum", "Km", "Cena", "Poznámka", "Další datum", "Další km"))
            services.sortedByDescending { it.dateMillis }.forEach { s ->
                append(row(s.title, dateFormat.format(Date(s.dateMillis)), s.km, s.price, s.note,
                    s.nextDueDateMillis?.let { dateFormat.format(Date(it)) }, s.nextDueKm))
            }
            append("</Table></Worksheet></Workbook>")
        }

        context.contentResolver.openOutputStream(output)?.use { stream ->
            OutputStreamWriter(stream, Charsets.UTF_8).use { it.write(content) }
        }
    }
}
