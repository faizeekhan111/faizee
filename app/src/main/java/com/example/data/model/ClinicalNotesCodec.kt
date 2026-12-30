package com.example.data.model

data class MedicineLine(
    val medicine: String,
    val instructionUr: String,
)

data class ParsedClinicalNotes(
    val clinicalFeatures: String,
    val adviceReferrals: String,
    val includeAdvice: Boolean = true,
)

object ClinicalNotesCodec {
    private const val HEADER_CLINICAL = "Clinical Features:"
    private const val HEADER_ADVICE = "Advice/Referrals:"
    private const val ADVICE_DISABLED_MARKER = "NONE"

    const val POST_OP_APPENDECTOMY_ADVICE_UR =
        "اپینڈکس کے آپریشن کے بعد گھر پر احتیاطی تدابیر\n" +
            "1. روزانہ زخم کو پائیوڈین (Pyodine) سے آہستہ صاف کریں اور خشک پٹی رکھیں۔\n" +
            "2. پہلے چند دن آرام کریں، پھر آہستہ آہستہ چہل قدمی شروع کریں۔\n" +
            "3. 4-6 ہفتے تک بھاری وزن اٹھانے اور سخت مشقت سے پرہیز کریں۔\n" +
            "4. گھر کا سادہ اور تازہ کھانا (دال، سبزی، پھل، دہی) کھائیں۔\n" +
            "5. قبض سے بچیں، مناسب پانی پئیں اور فائبر والی غذا لیں۔\n" +
            "6. ڈاکٹر کی تجویز کردہ ادویات باقاعدگی سے استعمال کریں۔\n" +
            "7. نہاتے وقت زخم کو رگڑنے سے گریز کریں اور صاف و خشک رکھیں۔\n" +
            "8. کھانستے یا چھینکتے وقت زخم کو ہاتھ یا تکیے سے ہلکا سہارا دیں۔\n" +
            "9. بخار، زخم سے پیپ/سرخی یا شدید درد ہو تو فوراً ہسپتال رابطہ کریں۔\n" +
            "10. ٹانکے کھلوانے کے لیے آپریشن کے 10 دن بعد ہسپتال تشریف لائیں۔"

    const val DEFAULT_ADVICE_REFERRALS_UR = POST_OP_APPENDECTOMY_ADVICE_UR

    fun adviceOrDefault(adviceReferrals: String): String =
        adviceReferrals.trim().ifBlank { DEFAULT_ADVICE_REFERRALS_UR }

    fun effectiveAdvice(parsed: ParsedClinicalNotes): String =
        if (!parsed.includeAdvice) "" else adviceOrDefault(parsed.adviceReferrals)

    const val GENERAL_SURGERY_ADVICE_UR =
        "آپریشن کے بعد گھر پر احتیاطی تدابیر\n" +
            "1. زخم کو روزانہ صاف اور خشک رکھیں، گیلی یا گندی پٹی تبدیل کریں۔\n" +
            "2. 4 ہفتے تک بھاری وزن اٹھانے سے پرہیز کریں۔\n" +
            "3. تجویز کردہ ادویات وقت پر لیں اور قبض سے بچیں۔\n" +
            "4. بخار، زخم سے پیپ یا بڑھتے درد کی صورت میں فوراً کلینک رابطہ کریں۔\n" +
            "5. مقررہ تاریخ پر فالو اپ چیک اپ کے لیے تشریف لائیں۔"

    val QUICK_URDU_DOSAGES = listOf(
        "ایک گولی روزانہ صبح 7 دن",
        "ایک روزانہ صبح خالی پیٹ 10 دن",
        "صبح دوپہر شام 3 دن",
        "ایک روزانہ 5 دن (ٹیکے ختم ہونے کے بعد شروع کریں)",
        "صبح و شام کھانے کے بعد 5 دن",
        "درد کی صورت میں ایک گولی",
    )

    fun encode(
        clinicalFeatures: String,
        adviceReferrals: String,
        includeAdvice: Boolean = true,
    ): String {
        val cf = clinicalFeatures.trim()
        val advSection = if (!includeAdvice) {
            ADVICE_DISABLED_MARKER
        } else {
            adviceReferrals.trim()
        }
        if (cf.isEmpty() && advSection.isEmpty()) return ""
        if (cf.isNotEmpty() && advSection.isEmpty()) return "$HEADER_CLINICAL\n$cf"
        if (cf.isEmpty() && advSection.isNotEmpty()) return "$HEADER_ADVICE\n$advSection"
        return "$HEADER_CLINICAL\n$cf\n\n$HEADER_ADVICE\n$advSection"
    }

    fun decode(rawNotes: String): ParsedClinicalNotes {
        val trimmed = rawNotes.trim()
        if (trimmed.isEmpty()) return ParsedClinicalNotes("", "", includeAdvice = true)

        val cfIdx = trimmed.indexOf(HEADER_CLINICAL, ignoreCase = true)
        val advIdx = trimmed.indexOf(HEADER_ADVICE, ignoreCase = true)

        fun parseAdvice(rawAdv: String): Pair<String, Boolean> {
            val cleaned = rawAdv.trim()
            return if (cleaned.equals(ADVICE_DISABLED_MARKER, ignoreCase = true)) {
                "" to false
            } else {
                cleaned to true
            }
        }

        return when {
            cfIdx >= 0 && advIdx > cfIdx -> {
                val cf = trimmed.substring(cfIdx + HEADER_CLINICAL.length, advIdx).trim()
                val (adv, enabled) = parseAdvice(trimmed.substring(advIdx + HEADER_ADVICE.length))
                ParsedClinicalNotes(cf, adv, enabled)
            }
            advIdx >= 0 && cfIdx > advIdx -> {
                val (adv, enabled) = parseAdvice(trimmed.substring(advIdx + HEADER_ADVICE.length, cfIdx))
                val cf = trimmed.substring(cfIdx + HEADER_CLINICAL.length).trim()
                ParsedClinicalNotes(cf, adv, enabled)
            }
            cfIdx >= 0 -> {
                val cf = trimmed.substring(cfIdx + HEADER_CLINICAL.length).trim()
                ParsedClinicalNotes(cf, "", includeAdvice = true)
            }
            advIdx >= 0 -> {
                val (adv, enabled) = parseAdvice(trimmed.substring(advIdx + HEADER_ADVICE.length))
                ParsedClinicalNotes("", adv, enabled)
            }
            else -> ParsedClinicalNotes(trimmed, "", includeAdvice = true)
        }
    }

    fun pairMedicines(prescriptionEn: String, prescriptionUr: String): List<MedicineLine> {
        val enLines = prescriptionEn
            .lines()
            .map { it.trim().removePrefix("•").trim() }
            .filter { it.isNotEmpty() }
        val urLines = prescriptionUr
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val maxLen = maxOf(enLines.size, urLines.size)
        if (maxLen == 0) return emptyList()

        return (0 until maxLen).map { i ->
            MedicineLine(
                medicine = enLines.getOrElse(i) { "" },
                instructionUr = urLines.getOrElse(i) { "" },
            )
        }
    }

    fun containsArabicOrUrdu(text: String): Boolean {
        return text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }
    }
}
