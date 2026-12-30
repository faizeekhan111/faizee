package com.example.print

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.ClinicalNotesCodec
import com.example.data.model.OperationAccountRecord
import com.example.data.model.OperationAccountSummary
import com.example.data.model.PatientRecord
import com.example.data.model.PatientSourceType
import com.example.data.model.formatPkr
import com.example.ui.components.ClinicBrandInfo
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ClinicBackupPayload(
    val patients: List<PatientRecord>,
    val accounts: List<OperationAccountRecord>,
    val exportedAtMillis: Long,
)

object ClinicBackupExporter {

    private const val BACKUP_FORMAT_VERSION = 1
    private const val PDF_A4_WIDTH_PT = 595
    private const val PDF_A4_HEIGHT_PT = 842
    private const val PAYLOAD_BEGIN_MARKER = "ALS_BACKUP_B64_BEGIN:"
    private const val PAYLOAD_END_MARKER = ":ALS_BACKUP_B64_END"

    fun suggestedFullBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ENGLISH).format(Date())
        return "ALS_Clinic_Backup_$stamp.pdf"
    }

    fun buildFullBackupJson(
        patients: List<PatientRecord>,
        accounts: List<OperationAccountRecord>,
        exportedAtMillis: Long = System.currentTimeMillis(),
    ): String {
        val patientArr = JSONArray()
        patients.forEach { r ->
            patientArr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("mrn", r.mrn)
                    put("nameEn", r.nameEn)
                    put("nameUr", r.nameUr)
                    put("ageYears", r.ageYears)
                    put("gender", r.gender)
                    put("phone", r.phone)
                    put("diagnosisEn", r.diagnosisEn)
                    put("diagnosisUr", r.diagnosisUr)
                    put("prescriptionEn", r.prescriptionEn)
                    put("prescriptionUr", r.prescriptionUr)
                    put("notes", r.notes)
                    put("version", r.version)
                    put("createdAtMillis", r.createdAt?.toDate()?.time ?: exportedAtMillis)
                    put("updatedAtMillis", r.updatedAt?.toDate()?.time ?: exportedAtMillis)
                }
            )
        }

        val accountArr = JSONArray()
        accounts.forEach { r ->
            accountArr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("patientMrn", r.patientMrn)
                    put("patientName", r.patientName)
                    put("procedureName", r.procedureName)
                    put("dateMillis", r.dateMillis)
                    put("totalOperationCharge", r.totalOperationCharge)
                    put("discountAmount", r.discountAmount)
                    put("medicineCost", r.medicineCost)
                    put("anesthesiaFee", r.anesthesiaFee)
                    put("machineMaintenanceReserve", r.machineMaintenanceReserve)
                    put("attendantFee", r.attendantFee)
                    put("assistantFee", r.assistantFee)
                    put("otStaffFee", r.otStaffFee)
                    put("patientSource", r.patientSource.key)
                    put("notes", r.notes)
                }
            )
        }

        return JSONObject().apply {
            put("formatVersion", BACKUP_FORMAT_VERSION)
            put("clinicId", PatientRecord.CLINIC_ID)
            put("exportedAtMillis", exportedAtMillis)
            put("patients", patientArr)
            put("operationAccounts", accountArr)
        }.toString()
    }

    fun parseFullBackupJson(raw: String): ClinicBackupPayload? {
        return try {
            val root = JSONObject(raw)
            val exportedAt = root.optLong("exportedAtMillis", System.currentTimeMillis())

            val patients = mutableListOf<PatientRecord>()
            val patientArr = root.optJSONArray("patients") ?: JSONArray()
            for (i in 0 until patientArr.length()) {
                val obj = patientArr.getJSONObject(i)
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                val createdMs = obj.optLong("createdAtMillis", exportedAt)
                val updatedMs = obj.optLong("updatedAtMillis", createdMs)
                patients += PatientRecord(
                    id = id,
                    clinicId = PatientRecord.CLINIC_ID,
                    mrn = obj.optString("mrn"),
                    nameEn = obj.optString("nameEn"),
                    nameUr = obj.optString("nameUr"),
                    ageYears = obj.optLong("ageYears", 0L),
                    gender = obj.optString("gender", "Male"),
                    phone = obj.optString("phone"),
                    diagnosisEn = obj.optString("diagnosisEn"),
                    diagnosisUr = obj.optString("diagnosisUr"),
                    prescriptionEn = obj.optString("prescriptionEn"),
                    prescriptionUr = obj.optString("prescriptionUr"),
                    notes = obj.optString("notes"),
                    version = obj.optLong("version", 1L),
                    lastEditedByEmail = "",
                    createdAt = Timestamp(Date(createdMs)),
                    updatedAt = Timestamp(Date(updatedMs)),
                )
            }

            val accounts = mutableListOf<OperationAccountRecord>()
            val accountArr = root.optJSONArray("operationAccounts") ?: JSONArray()
            for (i in 0 until accountArr.length()) {
                val obj = accountArr.getJSONObject(i)
                val id = obj.optString("id").trim()
                if (id.isEmpty()) continue
                accounts += OperationAccountRecord(
                    id = id,
                    patientMrn = obj.optString("patientMrn"),
                    patientName = obj.optString("patientName"),
                    procedureName = obj.optString("procedureName"),
                    dateMillis = obj.optLong("dateMillis", exportedAt),
                    totalOperationCharge = obj.optLong("totalOperationCharge", 0L),
                    discountAmount = obj.optLong("discountAmount", 0L),
                    medicineCost = obj.optLong("medicineCost", 0L),
                    anesthesiaFee = obj.optLong("anesthesiaFee", 0L),
                    machineMaintenanceReserve = obj.optLong("machineMaintenanceReserve", 0L),
                    attendantFee = obj.optLong("attendantFee", 0L),
                    assistantFee = obj.optLong("assistantFee", 0L),
                    otStaffFee = obj.optLong("otStaffFee", 0L),
                    patientSource = PatientSourceType.fromKey(obj.optString("patientSource")),
                    notes = obj.optString("notes"),
                )
            }

            if (root.has("patients") || root.has("operationAccounts")) {
                ClinicBackupPayload(
                    patients = patients,
                    accounts = accounts,
                    exportedAtMillis = exportedAt,
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Renders a complete, human-readable A4 PDF backup containing all Patient Records and
     * OT Accounts, and appends a standards-compliant PDF incremental-update object holding the
     * restorable payload so the same PDF can restore data onto any new device.
     */
    fun buildFullBackupPdfBytes(
        context: Context,
        patients: List<PatientRecord>,
        accounts: List<OperationAccountRecord>,
        exportedAtMillis: Long = System.currentTimeMillis(),
    ): ByteArray {
        val doc = PdfDocument()
        val rawPdfBytes = try {
            val renderer = ClinicFullBackupPdfRenderer(
                context = context.applicationContext,
                patients = patients,
                accounts = accounts,
                exportedAtMillis = exportedAtMillis,
                width = PDF_A4_WIDTH_PT,
                height = PDF_A4_HEIGHT_PT,
            )
            val pages = renderer.buildPages()
            pages.forEachIndexed { idx, items ->
                val pageInfo = PdfDocument.PageInfo.Builder(PDF_A4_WIDTH_PT, PDF_A4_HEIGHT_PT, idx + 1).create()
                val page = doc.startPage(pageInfo)
                renderer.drawPage(page.canvas, items, idx + 1, pages.size)
                doc.finishPage(page)
            }
            val baos = ByteArrayOutputStream()
            doc.writeTo(baos)
            baos.toByteArray()
        } finally {
            doc.close()
        }

        val json = buildFullBackupJson(patients, accounts, exportedAtMillis)
        return appendRestorableIncrementalObject(rawPdfBytes, json)
    }

    internal fun renderBackupPreviewBitmaps(
        context: Context,
        patients: List<PatientRecord>,
        accounts: List<OperationAccountRecord>,
        exportedAtMillis: Long = System.currentTimeMillis(),
        scale: Float = 1.0f,
    ): List<android.graphics.Bitmap> {
        val renderer = ClinicFullBackupPdfRenderer(
            context = context.applicationContext,
            patients = patients,
            accounts = accounts,
            exportedAtMillis = exportedAtMillis,
            width = PDF_A4_WIDTH_PT,
            height = PDF_A4_HEIGHT_PT,
        )
        val pages = renderer.buildPages()
        val bmpW = (PDF_A4_WIDTH_PT * scale).toInt()
        val bmpH = (PDF_A4_HEIGHT_PT * scale).toInt()
        return pages.mapIndexed { idx, items ->
            val bitmap = android.graphics.Bitmap.createBitmap(bmpW, bmpH, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale, scale)
            renderer.drawPage(canvas, items, idx + 1, pages.size)
            canvas.restore()
            bitmap
        }
    }

    fun parseFullBackupBytes(bytes: ByteArray): ClinicBackupPayload? {
        if (bytes.isEmpty()) return null
        val text = String(bytes, Charsets.ISO_8859_1)
        val beginIdx = text.lastIndexOf(PAYLOAD_BEGIN_MARKER)
        if (beginIdx >= 0) {
            val start = beginIdx + PAYLOAD_BEGIN_MARKER.length
            val endIdx = text.indexOf(PAYLOAD_END_MARKER, start)
            if (endIdx > start) {
                val b64 = text.substring(start, endIdx).trim()
                val decoded = runCatching {
                    String(Base64.decode(b64, Base64.NO_WRAP), Charsets.UTF_8)
                }.getOrNull()
                if (decoded != null) {
                    parseFullBackupJson(decoded)?.let { return it }
                }
            }
        }
        val utf8 = String(bytes, Charsets.UTF_8).trimStart()
        if (utf8.startsWith("{")) {
            return parseFullBackupJson(utf8)
        }
        return null
    }

    internal fun appendRestorableIncrementalObject(pdfBytes: ByteArray, jsonPayload: String): ByteArray {
        return try {
            val tailWindowStart = (pdfBytes.size - 4096).coerceAtLeast(0)
            val tailText = String(pdfBytes, tailWindowStart, pdfBytes.size - tailWindowStart, Charsets.ISO_8859_1)
            val startXrefMatch = Regex("""startxref\s+(\d+)\s*%%EOF""").find(tailText) ?: return pdfBytes
            val oldStartXref = startXrefMatch.groupValues[1].toIntOrNull() ?: return pdfBytes
            val sizeMatch = Regex("""/Size\s+(\d+)""").findAll(tailText).lastOrNull() ?: return pdfBytes
            val newObjNum = sizeMatch.groupValues[1].toIntOrNull() ?: return pdfBytes
            val rootMatch = Regex("""/Root\s+(\d+\s+\d+\s+R)""").findAll(tailText).lastOrNull() ?: return pdfBytes
            val rootRef = rootMatch.groupValues[1]

            val b64 = Base64.encodeToString(jsonPayload.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val commentBody = "$PAYLOAD_BEGIN_MARKER$b64$PAYLOAD_END_MARKER"

            val out = ByteArrayOutputStream(pdfBytes.size + commentBody.length + 256)
            out.write(pdfBytes)
            if (pdfBytes.lastOrNull() != '\n'.code.toByte()) {
                out.write('\n'.code)
            }

            val objOffset = out.size()
            val objHeader = "$newObjNum 0 obj\n<< /Type /ALSBackup /Length 0 >>\nstream\n\nendstream\n% $commentBody\nendobj\n"
            out.write(objHeader.toByteArray(Charsets.ISO_8859_1))

            val newXrefOffset = out.size()
            val offsetStr = objOffset.toString().padStart(10, '0')
            val xrefBlock = buildString {
                append("xref\n")
                append("$newObjNum 1\n")
                append("$offsetStr 00000 n \n")
                append("trailer\n")
                append("<< /Size ${newObjNum + 1} /Root $rootRef /Prev $oldStartXref >>\n")
                append("startxref\n")
                append("$newXrefOffset\n")
                append("%%EOF\n")
            }
            out.write(xrefBlock.toByteArray(Charsets.ISO_8859_1))
            out.toByteArray()
        } catch (_: Exception) {
            pdfBytes
        }
    }

    suspend fun writeFullBackupToUriAsync(
        context: Context,
        uri: Uri,
        patients: List<PatientRecord>,
        accounts: List<OperationAccountRecord>,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = buildFullBackupPdfBytes(context, patients, accounts)
            val out = context.applicationContext.contentResolver.openOutputStream(uri)
                ?: return@runCatching false
            out.use { stream ->
                stream.write(bytes)
                stream.flush()
            }
            true
        }.getOrDefault(false)
    }

    suspend fun readFullBackupFromUriAsync(
        context: Context,
        uri: Uri,
    ): ClinicBackupPayload? = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.applicationContext.contentResolver.openInputStream(uri)
                ?: return@runCatching null
            val bytes = input.use { it.readBytes() }
            parseFullBackupBytes(bytes)
        }.getOrNull()
    }

    suspend fun exportAccountsCsvAsync(
        context: Context,
        records: List<OperationAccountRecord>,
    ): Boolean {
        val appContext = context.applicationContext
        val file = withContext(Dispatchers.IO) {
            val dir = File(appContext.cacheDir, "backups").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ENGLISH).format(Date())
            val out = File(dir, "ALS_OT_Accounts_$stamp.csv")
            val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ENGLISH)

            val sb = StringBuilder()
            sb.appendLine(
                "Date,MRN,Patient,Procedure,Source,TotalCharge,Discount,Medicine,Anesthesia,Maintenance,Attendant,Assistant,OTStaff,TotalExpenses,NetSurgeonBalance,Notes"
            )
            records.forEach { r ->
                sb.appendLine(
                    listOf(
                        csv(dateFmt.format(Date(r.dateMillis))),
                        csv(r.patientMrn),
                        csv(r.patientName),
                        csv(r.procedureName),
                        csv(r.patientSource.label),
                        r.totalOperationCharge.toString(),
                        r.discountAmount.toString(),
                        r.medicineCost.toString(),
                        r.anesthesiaFee.toString(),
                        r.machineMaintenanceReserve.toString(),
                        r.attendantFee.toString(),
                        r.assistantFee.toString(),
                        r.otStaffFee.toString(),
                        r.totalExpenses.toString(),
                        r.netProfit.toString(),
                        csv(r.notes),
                    ).joinToString(",")
                )
            }
            out.writeText(sb.toString(), Charsets.UTF_8)
            out
        }

        return withContext(Dispatchers.Main) {
            runCatching {
                val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "ALS Clinic OT Accounts Backup")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(share, "Export OT Accounts CSV").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }

    private fun csv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}

private sealed interface BackupBlock {
    val height: Float

    data class CoverSummaryBlock(override val height: Float) : BackupBlock
    data class SectionBanner(val title: String, override val height: Float) : BackupBlock
    data class EmptyNotice(val message: String, override val height: Float) : BackupBlock
    data class PatientBackupBlock(
        val index: Int,
        val record: PatientRecord,
        override val height: Float,
    ) : BackupBlock
    data class AccountBackupBlock(
        val index: Int,
        val record: OperationAccountRecord,
        override val height: Float,
    ) : BackupBlock
}

private class ClinicFullBackupPdfRenderer(
    context: Context,
    private val patients: List<PatientRecord>,
    private val accounts: List<OperationAccountRecord>,
    private val exportedAtMillis: Long,
    private val width: Int,
    private val height: Int,
) {
    private val margin = 34f
    private val contentWidth = (width - margin * 2).toInt().coerceAtLeast(160)
    private val headerHeight = 96f
    private val footerTop = height - 48f
    private val maxContentY = footerTop - 12f

    private val navy = Color.parseColor("#1D4ED8")
    private val skyFill = Color.parseColor("#EFF6FF")
    private val borderBlue = Color.parseColor("#BFDBFE")
    private val amberRule = Color.parseColor("#B45309")
    private val darkInk = Color.parseColor("#0F172A")
    private val slateInk = Color.parseColor("#334155")
    private val profitGreen = Color.parseColor("#047857")

    private val sansTypeface = PrescriptionPrinter.sansTypeface(context)
    private val bodyTypeface = PrescriptionPrinter.bodyTypeface(context)
    private val urduTypeface = PrescriptionPrinter.urduTypeface(context)

    private val headerTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navy
        textSize = 14f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
    }
    private val headerSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 9.5f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
    }
    private val headerMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateInk
        textSize = 8.5f
        typeface = bodyTypeface
    }
    private val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navy
        textSize = 11.5f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
    }
    private val cardTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 10.5f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
    }
    private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 9.0f
        typeface = bodyTypeface
    }
    private val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateInk
        textSize = 8.4f
        typeface = bodyTypeface
    }
    private val urduPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 10.5f
        typeface = urduTypeface
    }
    private val profitPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = profitGreen
        textSize = 9.2f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
    }

    private val dateFmt = SimpleDateFormat("dd-MMM-yyyy HH:mm", Locale.ENGLISH)
    private val shortDateFmt = SimpleDateFormat("dd-MMM-yyyy", Locale.ENGLISH)
    private val summary = OperationAccountSummary.fromRecords(accounts)

    fun buildPages(): List<List<BackupBlock>> {
        val stream = mutableListOf<BackupBlock>()
        stream += BackupBlock.CoverSummaryBlock(78f)

        stream += BackupBlock.SectionBanner(
            title = "SECTION 1 — PATIENT RECORDS (${patients.size})",
            height = 28f,
        )
        if (patients.isEmpty()) {
            stream += BackupBlock.EmptyNotice("No patient records stored at the time of backup.", 26f)
        } else {
            patients.forEachIndexed { idx, p ->
                stream += BackupBlock.PatientBackupBlock(
                    index = idx + 1,
                    record = p,
                    height = measurePatientCardHeight(p),
                )
            }
        }

        stream += BackupBlock.SectionBanner(
            title = "SECTION 2 — OT OPERATION ACCOUNTS (${accounts.size})",
            height = 28f,
        )
        if (accounts.isEmpty()) {
            stream += BackupBlock.EmptyNotice("No OT operation account entries stored at the time of backup.", 26f)
        } else {
            accounts.forEachIndexed { idx, acc ->
                stream += BackupBlock.AccountBackupBlock(
                    index = idx + 1,
                    record = acc,
                    height = measureAccountCardHeight(acc),
                )
            }
        }

        val pages = mutableListOf<MutableList<BackupBlock>>()
        var currentPage = mutableListOf<BackupBlock>()
        var y = headerHeight

        for (block in stream) {
            if (currentPage.isNotEmpty() && y + block.height > maxContentY) {
                pages += currentPage
                currentPage = mutableListOf()
                y = headerHeight
            }
            currentPage += block
            y += block.height
        }
        if (currentPage.isNotEmpty() || pages.isEmpty()) {
            pages += currentPage
        }
        return pages
    }

    fun drawPage(canvas: Canvas, blocks: List<BackupBlock>, pageNum: Int, totalPages: Int) {
        drawHeader(canvas)
        var y = headerHeight
        for (block in blocks) {
            when (block) {
                is BackupBlock.CoverSummaryBlock -> {
                    drawSummaryCard(canvas, y, block.height)
                    y += block.height
                }
                is BackupBlock.SectionBanner -> {
                    drawSectionBanner(canvas, block.title, y)
                    y += block.height
                }
                is BackupBlock.EmptyNotice -> {
                    canvas.drawText(block.message, margin, y + 14f, mutedPaint)
                    y += block.height
                }
                is BackupBlock.PatientBackupBlock -> {
                    drawPatientCard(canvas, block.index, block.record, y, block.height)
                    y += block.height
                }
                is BackupBlock.AccountBackupBlock -> {
                    drawAccountCard(canvas, block.index, block.record, y, block.height)
                    y += block.height
                }
            }
        }
        drawFooter(canvas, pageNum, totalPages)
    }

    private fun drawHeader(canvas: Canvas) {
        canvas.drawText(
            "${ClinicBrandInfo.CLINIC_ACRONYM} — ${ClinicBrandInfo.CLINIC_FULL_NAME}",
            margin,
            26f,
            headerTitlePaint,
        )
        canvas.drawText(
            "${ClinicBrandInfo.DOCTOR_NAME_EN}  •  ${ClinicBrandInfo.QUALIFICATIONS}  •  ${ClinicBrandInfo.ACADEMIC_ROLE}",
            margin,
            42f,
            headerSubPaint,
        )
        canvas.drawText(
            "${ClinicBrandInfo.HOSPITAL_AFFILIATION}   |   Backup Created: ${dateFmt.format(Date(exportedAtMillis))}",
            margin,
            56f,
            headerMetaPaint,
        )
        canvas.drawText(
            "Phone: ${ClinicBrandInfo.PHONE_PRIMARY}   •   WhatsApp: ${ClinicBrandInfo.WHATSAPP_NUMBER}",
            margin,
            70f,
            headerMetaPaint,
        )
        canvas.drawLine(
            margin,
            82f,
            width - margin,
            82f,
            Paint().apply {
                color = amberRule
                strokeWidth = 2.2f
            },
        )
    }

    private fun drawSummaryCard(canvas: Canvas, top: Float, height: Float) {
        val bottom = top + height - 8f
        canvas.drawRoundRect(
            margin,
            top,
            width - margin,
            bottom,
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = skyFill },
        )
        canvas.drawRoundRect(
            margin,
            top,
            width - margin,
            bottom,
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderBlue
                style = Paint.Style.STROKE
                strokeWidth = 1f
            },
        )

        canvas.drawText("COMPLETE CLINIC BACKUP REPORT", margin + 12f, top + 18f, sectionPaint)
        canvas.drawText(
            "Patients: ${patients.size}   •   OT Surgeries: ${summary.caseCount}   •   Gross: ${formatPkr(summary.grossCharges)}   •   Discounts: ${formatPkr(summary.totalDiscounts)}",
            margin + 12f,
            top + 36f,
            bodyPaint,
        )
        canvas.drawText(
            "Total OT Expenses: ${formatPkr(summary.totalExpenses)}   •   Net Surgeon Balance: ${formatPkr(summary.netSurgeonBalance)}",
            margin + 12f,
            top + 52f,
            profitPaint,
        )
    }

    private fun drawSectionBanner(canvas: Canvas, title: String, top: Float) {
        canvas.drawRect(
            margin,
            top + 2f,
            width - margin,
            top + 22f,
            Paint().apply { color = borderBlue },
        )
        canvas.drawText(title, margin + 8f, top + 16f, sectionPaint)
    }

    private fun patientDisplayLines(p: PatientRecord): List<Pair<String, Boolean>> {
        val lines = mutableListOf<Pair<String, Boolean>>()
        val created = p.updatedAt?.toDate() ?: p.createdAt?.toDate()
        val dateText = if (created != null) shortDateFmt.format(created) else "—"
        lines += ("#${p.mrn.ifBlank { "—" }}   •   ${p.nameEn} (${p.ageYears} yrs, ${p.gender})   •   $dateText" to false)
        if (p.nameUr.isNotBlank()) lines += ("نام: ${p.nameUr}" to true)
        if (p.phone.isNotBlank()) lines += ("Contact / Address: ${p.phone}" to false)
        if (p.diagnosisEn.isNotBlank()) lines += ("Diagnosis: ${p.diagnosisEn}" to false)
        if (p.diagnosisUr.isNotBlank()) lines += (p.diagnosisUr to true)

        val parsed = ClinicalNotesCodec.decode(p.notes)
        if (parsed.clinicalFeatures.isNotBlank()) {
            lines += ("Clinical Features: ${parsed.clinicalFeatures}" to ClinicalNotesCodec.containsArabicOrUrdu(parsed.clinicalFeatures))
        }
        val meds = ClinicalNotesCodec.pairMedicines(p.prescriptionEn, p.prescriptionUr)
        meds.forEach { m ->
            val enPart = if (m.medicine.isNotBlank()) "• ${m.medicine}" else ""
            if (enPart.isNotBlank()) lines += (enPart to false)
            if (m.instructionUr.isNotBlank()) lines += (m.instructionUr to true)
        }
        val advice = ClinicalNotesCodec.effectiveAdvice(parsed)
        if (advice.isNotBlank()) {
            lines += ("Advice: ${advice.replace("\n", " | ")}" to ClinicalNotesCodec.containsArabicOrUrdu(advice))
        }
        return lines
    }

    private fun measurePatientCardHeight(p: PatientRecord): Float {
        val innerW = (contentWidth - 20).coerceAtLeast(100)
        var h = 14f
        patientDisplayLines(p).forEachIndexed { idx, (text, isRtl) ->
            val paint = when {
                idx == 0 -> cardTitlePaint
                isRtl -> urduPaint
                else -> bodyPaint
            }
            h += measureStaticHeight(text, paint, innerW) + 2f
        }
        return (h + 10f).coerceAtMost(maxContentY - headerHeight - 4f)
    }

    private fun drawPatientCard(canvas: Canvas, index: Int, p: PatientRecord, top: Float, totalH: Float) {
        val bottom = top + totalH - 6f
        canvas.drawRoundRect(
            margin,
            top,
            width - margin,
            bottom,
            6f,
            6f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
            },
        )
        canvas.drawRoundRect(
            margin,
            top,
            width - margin,
            bottom,
            6f,
            6f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderBlue
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            },
        )

        val innerW = (contentWidth - 20).coerceAtLeast(100)
        var y = top + 7f
        patientDisplayLines(p).forEachIndexed { idx, (rawText, isRtl) ->
            val text = if (idx == 0) "$index. $rawText" else rawText
            val paint = when {
                idx == 0 -> cardTitlePaint
                isRtl -> urduPaint
                else -> bodyPaint
            }
            val align = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            val drawn = drawStaticText(canvas, text, paint, margin + 10f, y, innerW, align, isRtl)
            y += drawn + 2f
        }
    }

    private fun accountDisplayLines(r: OperationAccountRecord): List<Triple<String, TextPaint, Boolean>> {
        val lines = mutableListOf<Triple<String, TextPaint, Boolean>>()
        val dStr = shortDateFmt.format(Date(r.dateMillis))
        lines += Triple(
            "${r.patientName} (${r.patientMrn})  •  ${r.procedureName}  •  $dStr",
            cardTitlePaint,
            false,
        )
        lines += Triple(
            "Source: ${r.patientSource.label}   |   Charge: ${formatPkr(r.totalOperationCharge)}   |   Discount: ${formatPkr(r.discountAmount)}   |   Collectible: ${formatPkr(r.netBillable)}",
            bodyPaint,
            false,
        )
        lines += Triple(
            "Med: ${formatPkr(r.medicineCost)} • Anes: ${formatPkr(r.anesthesiaFee)} • Maint: ${formatPkr(r.machineMaintenanceReserve)} • Attendant: ${formatPkr(r.attendantFee)} • Asst: ${formatPkr(r.assistantFee)} • OT Staff: ${formatPkr(r.otStaffFee)}",
            mutedPaint,
            false,
        )
        lines += Triple(
            "Total Expenses: ${formatPkr(r.totalExpenses)}   |   Net Surgeon Balance: ${formatPkr(r.netProfit)}",
            profitPaint,
            false,
        )
        if (r.notes.isNotBlank()) {
            lines += Triple("Notes: ${r.notes}", mutedPaint, ClinicalNotesCodec.containsArabicOrUrdu(r.notes))
        }
        return lines
    }

    private fun measureAccountCardHeight(r: OperationAccountRecord): Float {
        val innerW = (contentWidth - 20).coerceAtLeast(100)
        var h = 14f
        accountDisplayLines(r).forEach { (text, paint, _) ->
            h += measureStaticHeight(text, paint, innerW) + 2f
        }
        return (h + 10f).coerceAtMost(maxContentY - headerHeight - 4f)
    }

    private fun drawAccountCard(canvas: Canvas, index: Int, r: OperationAccountRecord, top: Float, totalH: Float) {
        val bottom = top + totalH - 6f
        canvas.drawRoundRect(
            margin,
            top,
            width - margin,
            bottom,
            6f,
            6f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE },
        )
        canvas.drawRoundRect(
            margin,
            top,
            width - margin,
            bottom,
            6f,
            6f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderBlue
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            },
        )

        val innerW = (contentWidth - 20).coerceAtLeast(100)
        var y = top + 7f
        accountDisplayLines(r).forEachIndexed { idx, (rawText, paint, isRtl) ->
            val text = if (idx == 0) "$index. $rawText" else rawText
            val align = if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            val drawn = drawStaticText(canvas, text, paint, margin + 10f, y, innerW, align, isRtl)
            y += drawn + 2f
        }
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, totalPages: Int) {
        canvas.drawLine(margin, footerTop, width - margin, footerTop, Paint().apply { color = borderBlue })
        canvas.drawText(
            "${ClinicBrandInfo.DOCTOR_NAME_EN} (${ClinicBrandInfo.QUALIFICATIONS}) — Full Clinic Backup PDF",
            margin,
            footerTop + 16f,
            mutedPaint,
        )
        canvas.drawText(
            "Page $pageNum of $totalPages",
            width - margin,
            footerTop + 16f,
            TextPaint(mutedPaint).apply {
                color = navy
                typeface = Typeface.create(sansTypeface, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            },
        )
    }

    private fun measureStaticHeight(text: String, paint: TextPaint, maxWidth: Int): Float {
        if (text.isBlank()) return 0f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(40))
            .setIncludePad(false)
            .setLineSpacing(1.0f, 1.05f)
            .build()
        return layout.height.toFloat()
    }

    private fun drawStaticText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        left: Float,
        top: Float,
        maxWidth: Int,
        alignment: Layout.Alignment,
        isRtl: Boolean,
    ): Float {
        if (text.isBlank()) return 0f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(40))
            .setAlignment(alignment)
            .setIncludePad(false)
            .setLineSpacing(1.0f, 1.05f)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .build()
        canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }
}
