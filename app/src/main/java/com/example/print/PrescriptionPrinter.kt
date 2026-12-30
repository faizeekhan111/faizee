package com.example.print

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.ClinicalNotesCodec
import com.example.data.model.MedicineLine
import com.example.data.model.PatientRecord
import com.example.ui.components.ClinicBrandInfo
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PrescriptionPrinter {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842

    @Volatile private var cachedSans: Typeface? = null
    @Volatile private var cachedBody: Typeface? = null
    @Volatile private var cachedUrdu: Typeface? = null

    internal fun sansTypeface(context: Context): Typeface =
        cachedSans ?: (ResourcesCompat.getFont(context.applicationContext, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF)
            .also { cachedSans = it }

    internal fun bodyTypeface(context: Context): Typeface =
        cachedBody ?: (ResourcesCompat.getFont(context.applicationContext, R.font.inter) ?: Typeface.SANS_SERIF)
            .also { cachedBody = it }

    internal fun urduTypeface(context: Context): Typeface =
        cachedUrdu ?: (ResourcesCompat.getFont(context.applicationContext, R.font.noto_nastaliq_urdu) ?: Typeface.SANS_SERIF)
            .also { cachedUrdu = it }

    fun countPages(context: Context, patient: PatientRecord): Int {
        val renderer = ClinicSlipRenderer(context.applicationContext, patient, A4_WIDTH_PT, A4_HEIGHT_PT)
        return renderer.buildPages().size.coerceAtLeast(1)
    }

    fun renderPreviewBitmaps(
        context: Context,
        patient: PatientRecord,
        scale: Float = 1.35f,
    ): List<Bitmap> {
        val appContext = context.applicationContext
        val renderer = ClinicSlipRenderer(appContext, patient, A4_WIDTH_PT, A4_HEIGHT_PT)
        val pages = renderer.buildPages()
        val bmpW = (A4_WIDTH_PT * scale).toInt()
        val bmpH = (A4_HEIGHT_PT * scale).toInt()

        return pages.mapIndexed { idx, pageElements ->
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.scale(scale, scale)
            renderer.drawPage(canvas, pageElements, idx + 1, pages.size)
            canvas.restore()
            bitmap
        }
    }

    fun createPdfFile(context: Context, patient: PatientRecord): File {
        val appContext = context.applicationContext
        val dir = File(appContext.cacheDir, "prescriptions").apply { mkdirs() }
        val safeMrn = patient.mrn.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "slip" }
        val file = File(dir, "ALS_Rx_${safeMrn}.pdf")

        val renderer = ClinicSlipRenderer(appContext, patient, A4_WIDTH_PT, A4_HEIGHT_PT)
        val pages = renderer.buildPages()
        val doc = PdfDocument()
        try {
            pages.forEachIndexed { idx, pageElements ->
                val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, idx + 1).create()
                val page = doc.startPage(pageInfo)
                renderer.drawPage(page.canvas, pageElements, idx + 1, pages.size)
                doc.finishPage(page)
            }
            FileOutputStream(file).use { out ->
                doc.writeTo(out)
            }
        } finally {
            doc.close()
        }
        return file
    }

    suspend fun sharePatientPdfAsync(context: Context, patient: PatientRecord) {
        val appContext = context.applicationContext
        val file = withContext(Dispatchers.IO) {
            createPdfFile(appContext, patient)
        }
        withContext(Dispatchers.Main) {
            launchShareIntent(context, patient, file)
        }
    }

    fun sharePatientPdf(context: Context, patient: PatientRecord) {
        val file = createPdfFile(context, patient)
        launchShareIntent(context, patient, file)
    }

    private fun launchShareIntent(context: Context, patient: PatientRecord, file: File) {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Prescription - ${patient.nameEn} (${patient.mrn})")
            putExtra(
                Intent.EXTRA_TEXT,
                "${ClinicBrandInfo.DOCTOR_NAME_EN} — ${ClinicBrandInfo.CLINIC_FULL_NAME}\nPatient: ${patient.nameEn} (${patient.mrn})",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Patient Prescription PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun printPatientSlip(context: Context, patient: PatientRecord) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "ALS_Rx_${patient.mrn.ifBlank { patient.id }}"
        printManager.print(
            jobName,
            ClinicPrescriptionPrintAdapter(context.applicationContext, patient),
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build(),
        )
    }
}

private class ClinicPrescriptionPrintAdapter(
    private val context: Context,
    private val patient: PatientRecord,
) : PrintDocumentAdapter() {

    private var pdfDocument: PrintedPdfDocument? = null
    private var renderer: ClinicSlipRenderer? = null
    private var plannedPages: List<List<SlipElement>> = emptyList()

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        val doc = PrintedPdfDocument(context, newAttributes)
        pdfDocument = doc
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val pageWidth = ((newAttributes.mediaSize?.widthMils ?: 8268) * 72f / 1000f).toInt().coerceAtLeast(400)
        val pageHeight = ((newAttributes.mediaSize?.heightMils ?: 11693) * 72f / 1000f).toInt().coerceAtLeast(560)
        val r = ClinicSlipRenderer(context, patient, pageWidth, pageHeight)
        renderer = r
        plannedPages = r.buildPages()

        val info = PrintDocumentInfo.Builder("als_prescription_${patient.mrn}.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(plannedPages.size)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val doc = pdfDocument ?: return
        val r = renderer ?: ClinicSlipRenderer(context, patient, 595, 842)
        val totalPages = plannedPages.size

        for (index in plannedPages.indices) {
            if (!isPageInRange(index, pages)) continue
            if (cancellationSignal?.isCanceled == true) {
                doc.close()
                pdfDocument = null
                callback.onWriteCancelled()
                return
            }
            val page = doc.startPage(index)
            r.drawPage(page.canvas, plannedPages[index], index + 1, totalPages)
            doc.finishPage(page)
        }

        try {
            FileOutputStream(destination.fileDescriptor).use { out ->
                doc.writeTo(out)
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        } finally {
            doc.close()
            pdfDocument = null
        }
    }

    override fun onFinish() {
        pdfDocument?.close()
        pdfDocument = null
    }

    private fun isPageInRange(pageIndex: Int, ranges: Array<out PageRange>): Boolean {
        return ranges.any { range -> pageIndex >= range.start && pageIndex <= range.end }
    }
}

private sealed interface SlipElement {
    val height: Float

    data class PatientInfoBlock(override val height: Float) : SlipElement
    data class SectionHeading(val title: String, override val height: Float) : SlipElement
    data class BodyParagraph(val text: String, val isRtl: Boolean, override val height: Float) : SlipElement
    data class RxSymbolHeader(override val height: Float) : SlipElement
    data class MedicineRow(val line: MedicineLine, override val height: Float) : SlipElement
    data class SpacerBlock(override val height: Float) : SlipElement
}

private class ClinicSlipRenderer(
    private val context: Context,
    private val patient: PatientRecord,
    private val width: Int,
    private val height: Int,
) {
    private val margin = 38f
    private val contentWidth = (width - margin * 2).toInt().coerceAtLeast(160)
    private val footerTop = height - 86f
    private val maxContentY = footerTop - 14f

    private val navy = Color.parseColor("#1D4ED8")         // Classic Medical Royal Blue
    private val silver = Color.parseColor("#DBEAFE")       // Crisp Sky Mist
    private val accentCoral = Color.parseColor("#B45309")  // Amber Gold rule
    private val darkInk = Color.parseColor("#0F172A")      // High-contrast Deep Slate Ink
    private val slateInk = Color.parseColor("#334155")     // Crisp Secondary Ink
    private val laserRed = Color.parseColor("#DC2626")

    private val sansTypeface = PrescriptionPrinter.sansTypeface(context)
    private val bodyTypeface = PrescriptionPrinter.bodyTypeface(context)
    private val urduTypeface = PrescriptionPrinter.urduTypeface(context)

    private val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateInk
        textSize = 9.5f
        typeface = Typeface.create(bodyTypeface, Typeface.ITALIC)
        textAlign = Paint.Align.CENTER
    }
    private val urduDoctorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 18.5f
        typeface = Typeface.create(urduTypeface, Typeface.BOLD)
    }
    private val urduRolePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navy
        textSize = 13f
        typeface = urduTypeface
    }
    private val qualCenterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navy
        textSize = 11f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val hospitalCenterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateInk
        textSize = 9.2f
        typeface = Typeface.create(sansTypeface, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    private val contactCenterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 9.0f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val urduSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = slateInk
        textSize = 10.5f
        typeface = urduTypeface
    }
    private val patientTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 13.5f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
    }
    private val sectionHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 10.5f
        typeface = Typeface.create(sansTypeface, Typeface.BOLD)
    }
    private val bodyTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 10.5f
        typeface = bodyTypeface
    }
    private val urduBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = darkInk
        textSize = 12f
        typeface = urduTypeface
    }
    private val rxSymbolPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = navy
        textSize = 20f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }

    private val parsedNotes = ClinicalNotesCodec.decode(patient.notes)
    private val medicines = ClinicalNotesCodec.pairMedicines(patient.prescriptionEn, patient.prescriptionUr)
    private val headerHeight: Float = measureTopHeaderHeight()

    private fun measureTopHeaderHeight(): Float {
        var cy = 26f // Date line sits at baseline 20f
        cy += measureCompactUrduHeight("سرجن ${ClinicBrandInfo.DOCTOR_NAME_UR}", urduDoctorPaint, contentWidth) + 2f
        cy += measureCompactUrduHeight("اسسٹنٹ پروفیسر سرجری", urduRolePaint, contentWidth) + 4f
        cy += 14f // Qualifications line (MBBS, FCPS, FMAS, CHPE)
        cy += 13f // Hospital affiliation line
        cy += measureCompactUrduHeight("جنرل لیپروسکوپک اینڈ لیزر سرجن", urduSubPaint, contentWidth) + 1f
        cy += measureCompactUrduHeight("کلینک ${ClinicBrandInfo.ADDRESS_UR}", urduSubPaint, contentWidth) + 3f
        cy += 14f // Phone & WhatsApp line
        return cy + 16f // Padding + amber rule + gap before patient block
    }

    fun buildPages(): List<List<SlipElement>> {
        val stream = mutableListOf<SlipElement>()

        // Patient Identity Block (placed at top of Page 1)
        stream += SlipElement.PatientInfoBlock(measurePatientInfoHeight())

        // Clinical Features
        if (parsedNotes.clinicalFeatures.isNotBlank()) {
            stream += SlipElement.SectionHeading("Clinical Features", 18f)
            parsedNotes.clinicalFeatures.lines().filter { it.isNotBlank() }.forEach { line ->
                val isRtl = ClinicalNotesCodec.containsArabicOrUrdu(line)
                val paint = if (isRtl) urduBodyPaint else bodyTextPaint
                val h = measureTextHeight(line, paint, contentWidth)
                stream += SlipElement.BodyParagraph(line, isRtl, h + 3f)
            }
            stream += SlipElement.SpacerBlock(10f)
        }

        // Rx Medicines (Left: Medicine Name, Right: Urdu Dosage Instruction)
        if (medicines.isNotEmpty()) {
            stream += SlipElement.RxSymbolHeader(26f)
            val colWidth = (contentWidth * 0.47f).toInt()
            medicines.forEach { line ->
                val leftH = if (line.medicine.isNotBlank()) {
                    measureTextHeight("• ${line.medicine}", bodyTextPaint, colWidth)
                } else 0f
                val rightH = if (line.instructionUr.isNotBlank()) {
                    measureTextHeight(line.instructionUr, urduBodyPaint, colWidth)
                } else 0f
                val rowH = maxOf(leftH, rightH, 20f) + 10f
                stream += SlipElement.MedicineRow(line, rowH)
            }
            stream += SlipElement.SpacerBlock(10f)
        }

        // Advice / Referrals (included by default, omitted when doctor opts out for this patient)
        val effectiveAdvice = ClinicalNotesCodec.effectiveAdvice(parsedNotes)
        if (effectiveAdvice.isNotBlank()) {
            stream += SlipElement.SectionHeading("Advice/Referrals", 20f)
            effectiveAdvice.lines().filter { it.isNotBlank() }.forEach { line ->
                val isRtl = ClinicalNotesCodec.containsArabicOrUrdu(line)
                val paint = if (isRtl) urduBodyPaint else bodyTextPaint
                val h = measureTextHeight(line, paint, contentWidth)
                stream += SlipElement.BodyParagraph(line, isRtl, h + 4f)
            }
        }

        val pages = mutableListOf<MutableList<SlipElement>>()
        var currentPage = mutableListOf<SlipElement>()
        var y = headerHeight

        for (element in stream) {
            if (currentPage.isNotEmpty() && y + element.height > maxContentY) {
                pages += currentPage
                currentPage = mutableListOf()
                y = headerHeight
                if (element is SlipElement.SpacerBlock) continue
            }
            currentPage += element
            y += element.height
        }
        if (currentPage.isNotEmpty() || pages.isEmpty()) {
            pages += currentPage
        }
        return pages
    }

    fun drawPage(canvas: Canvas, elements: List<SlipElement>, pageNumber: Int, totalPages: Int) {
        drawTopHeader(canvas)

        var y = headerHeight
        val colWidth = (contentWidth * 0.47f).toInt()
        val rightColX = width - margin - colWidth

        for (element in elements) {
            when (element) {
                is SlipElement.PatientInfoBlock -> {
                    y += drawPatientInfoBlock(canvas, y)
                }
                is SlipElement.SectionHeading -> {
                    canvas.drawText(element.title, margin, y + 12f, sectionHeaderPaint)
                    y += element.height
                }
                is SlipElement.BodyParagraph -> {
                    val paint = if (element.isRtl) urduBodyPaint else bodyTextPaint
                    val alignment = if (element.isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                    drawAlignedText(canvas, element.text, paint, margin, y, contentWidth, alignment, element.isRtl)
                    y += element.height
                }
                is SlipElement.RxSymbolHeader -> {
                    canvas.drawText("℞", margin, y + 18f, rxSymbolPaint)
                    y += element.height
                }
                is SlipElement.MedicineRow -> {
                    if (element.line.medicine.isNotBlank()) {
                        drawAlignedText(
                            canvas = canvas,
                            text = "• ${element.line.medicine}",
                            paint = bodyTextPaint,
                            left = margin + 10f,
                            top = y + 2f,
                            maxWidth = colWidth,
                            alignment = Layout.Alignment.ALIGN_NORMAL,
                            isRtl = false,
                        )
                    }
                    if (element.line.instructionUr.isNotBlank()) {
                        drawAlignedText(
                            canvas = canvas,
                            text = element.line.instructionUr,
                            paint = urduBodyPaint,
                            left = rightColX,
                            top = y,
                            maxWidth = colWidth,
                            alignment = Layout.Alignment.ALIGN_OPPOSITE,
                            isRtl = true,
                        )
                    }
                    y += element.height
                }
                is SlipElement.SpacerBlock -> {
                    y += element.height
                }
            }
        }

        drawBottomFooter(canvas, pageNumber, totalPages)
    }

    private fun drawTopHeader(canvas: Canvas) {
        // Subtle ALS navy & silver corner accent matching the clinic letterhead
        val cornerSilver = Path().apply {
            moveTo(0f, 0f)
            lineTo(width * 0.16f, 0f)
            quadTo(width * 0.05f, height * 0.045f, 0f, height * 0.10f)
            close()
        }
        val cornerNavy = Path().apply {
            moveTo(0f, 0f)
            lineTo(width * 0.135f, 0f)
            quadTo(width * 0.04f, height * 0.038f, 0f, height * 0.085f)
            close()
        }
        canvas.drawPath(cornerSilver, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = silver })
        canvas.drawPath(cornerNavy, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navy })

        val dateStr = SimpleDateFormat("dd-MMM-yyyy", Locale.ENGLISH)
            .format(patient.updatedAt?.toDate() ?: patient.createdAt?.toDate() ?: Date())
        canvas.drawText("Date: $dateStr", width / 2f, 20f, datePaint)

        var cy = 26f
        cy += drawCompactUrduText(
            canvas = canvas,
            text = "سرجن ${ClinicBrandInfo.DOCTOR_NAME_UR}",
            paint = urduDoctorPaint,
            left = margin,
            top = cy,
            maxWidth = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER,
        ) + 2f
        cy += drawCompactUrduText(
            canvas = canvas,
            text = "اسسٹنٹ پروفیسر سرجری",
            paint = urduRolePaint,
            left = margin,
            top = cy,
            maxWidth = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER,
        ) + 4f

        // Doctor Qualifications (always rendered clearly in bold Royal Blue with zero overlap)
        canvas.drawText(
            ClinicBrandInfo.QUALIFICATIONS,
            width / 2f,
            cy + 10f,
            qualCenterPaint,
        )
        cy += 14f
        canvas.drawText(
            ClinicBrandInfo.HOSPITAL_AFFILIATION,
            width / 2f,
            cy + 9f,
            hospitalCenterPaint,
        )
        cy += 13f

        cy += drawCompactUrduText(
            canvas = canvas,
            text = "جنرل لیپروسکوپک اینڈ لیزر سرجن",
            paint = urduSubPaint,
            left = margin,
            top = cy,
            maxWidth = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER,
        ) + 1f
        cy += drawCompactUrduText(
            canvas = canvas,
            text = "کلینک ${ClinicBrandInfo.ADDRESS_UR}",
            paint = urduSubPaint,
            left = margin,
            top = cy,
            maxWidth = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER,
        ) + 3f
        canvas.drawText(
            "Phone: ${ClinicBrandInfo.PHONE_PRIMARY}   •   WhatsApp: ${ClinicBrandInfo.WHATSAPP_NUMBER}",
            width / 2f,
            cy + 10f,
            contactCenterPaint,
        )

        // Bold surgical amber rule placed cleanly below all header text
        val rulePaint = Paint().apply {
            color = accentCoral
            strokeWidth = 2.6f
        }
        canvas.drawLine(margin, headerHeight - 8f, width - margin, headerHeight - 8f, rulePaint)
    }

    private fun measurePatientInfoHeight(): Float {
        var h = 22f // nameEn
        if (patient.nameUr.isNotBlank()) {
            h += measureTextHeight(patient.nameUr, urduBodyPaint, (contentWidth * 0.45f).toInt())
        }
        h += 15f // Age + MRN
        h += 15f // Gender
        if (patient.phone.isNotBlank()) h += 15f
        val diagText = "Diagnosis: ${patient.diagnosisEn.ifBlank { "—" }}"
        h += measureTextHeight(diagText, bodyTextPaint, contentWidth) + 4f
        if (patient.diagnosisUr.isNotBlank()) {
            h += measureTextHeight(patient.diagnosisUr, urduBodyPaint, contentWidth) + 4f
        }
        return h + 16f
    }

    private fun drawPatientInfoBlock(canvas: Canvas, topY: Float): Float {
        var y = topY + 2f
        canvas.drawText(patient.nameEn, margin, y + 14f, patientTitlePaint)
        if (patient.nameUr.isNotBlank()) {
            val urW = (contentWidth * 0.45f).toInt()
            drawAlignedText(
                canvas = canvas,
                text = patient.nameUr,
                paint = urduBodyPaint,
                left = width - margin - urW,
                top = y - 2f,
                maxWidth = urW,
                alignment = Layout.Alignment.ALIGN_OPPOSITE,
                isRtl = true,
            )
        }
        y += 22f

        val infoPaint = TextPaint(bodyTextPaint).apply { textSize = 10f }
        canvas.drawText("Age: ${patient.ageYears}   •   MRN: ${patient.mrn}", margin, y + 10f, infoPaint)
        y += 15f
        canvas.drawText("Gender: ${patient.gender}", margin, y + 10f, infoPaint)
        y += 15f
        if (patient.phone.isNotBlank()) {
            canvas.drawText("Contact / Address: ${patient.phone}", margin, y + 10f, infoPaint)
            y += 15f
        }

        val diagText = "Diagnosis: ${patient.diagnosisEn.ifBlank { "—" }}"
        y += drawAlignedText(canvas, diagText, infoPaint, margin, y + 2f, contentWidth, Layout.Alignment.ALIGN_NORMAL, false) + 4f
        if (patient.diagnosisUr.isNotBlank()) {
            y += drawAlignedText(canvas, patient.diagnosisUr, urduBodyPaint, margin, y, contentWidth, Layout.Alignment.ALIGN_OPPOSITE, true) + 4f
        }

        y += 6f
        canvas.drawLine(
            margin,
            y,
            width - margin,
            y,
            Paint().apply {
                color = accentCoral
                strokeWidth = 2.4f
            },
        )
        return (y - topY) + 10f
    }

    private fun drawBottomFooter(canvas: Canvas, pageNumber: Int, totalPages: Int) {
        canvas.drawLine(
            margin,
            footerTop,
            width - margin,
            footerTop,
            Paint().apply {
                color = silver
                strokeWidth = 1f
            },
        )

        // Left side: Urdu Role + Doctor Name & Qualifications (non-overlapping)
        val footerRolePaint = TextPaint(urduSubPaint).apply { color = darkInk }
        val roleHeight = drawCompactUrduText(
            canvas = canvas,
            text = "اسسٹنٹ پروفیسر سرجری",
            paint = footerRolePaint,
            left = margin,
            top = footerTop + 6f,
            maxWidth = (contentWidth * 0.58f).toInt(),
            alignment = Layout.Alignment.ALIGN_NORMAL,
        )
        val qualBaselineY = maxOf(footerTop + roleHeight + 20f, footerTop + 44f)
        canvas.drawText(
            "${ClinicBrandInfo.DOCTOR_NAME_EN}  •  ${ClinicBrandInfo.QUALIFICATIONS}",
            margin,
            qualBaselineY,
            TextPaint(bodyTextPaint).apply {
                textSize = 9.0f
                typeface = Typeface.create(sansTypeface, Typeface.BOLD)
                color = navy
            },
        )
        canvas.drawText(
            ClinicBrandInfo.ACADEMIC_ROLE,
            margin,
            qualBaselineY + 12f,
            TextPaint(bodyTextPaint).apply {
                textSize = 8.0f
                color = slateInk
            },
        )

        // Right side: Clinic name + Page X of Y (Rx footer badge removed)
        val rightClinicPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = slateInk
            textSize = 8.5f
            typeface = bodyTypeface
            textAlign = Paint.Align.RIGHT
        }
        val rightPagePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navy
            textSize = 8.8f
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(ClinicBrandInfo.CLINIC_FULL_NAME, width - margin, qualBaselineY, rightClinicPaint)
        canvas.drawText(
            "Page $pageNumber of $totalPages",
            width - margin,
            qualBaselineY + 12f,
            rightPagePaint,
        )
    }

    private fun measureCompactUrduHeight(text: String, paint: TextPaint, maxWidth: Int): Float {
        if (text.isBlank()) return 0f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(40))
            .setIncludePad(false)
            .setLineSpacing(0f, 0.90f)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .build()
        return layout.height.toFloat()
    }

    private fun drawCompactUrduText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        left: Float,
        top: Float,
        maxWidth: Int,
        alignment: Layout.Alignment,
    ): Float {
        if (text.isBlank()) return 0f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(40))
            .setAlignment(alignment)
            .setIncludePad(false)
            .setLineSpacing(0f, 0.90f)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .build()
        canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    private fun measureTextHeight(text: String, paint: TextPaint, maxWidth: Int): Float {
        if (text.isBlank()) return 0f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(40))
            .setLineSpacing(1.5f, 1.12f)
            .build()
        return layout.height.toFloat()
    }

    private fun drawAlignedText(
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
        val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(40))
            .setAlignment(alignment)
            .setLineSpacing(1.5f, 1.12f)
            .setTextDirection(
                if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
            )
        val layout = builder.build()
        canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }
}
