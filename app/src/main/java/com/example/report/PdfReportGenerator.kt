package com.example.report

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.example.core.calendar.JalaliCalendar
import com.example.data.local.DoseRecordEntity
import com.example.data.local.DoseStatus
import com.example.data.local.FrequencyType
import com.example.data.local.MedicineEntity
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

object PdfReportGenerator {

    data class MedicationReportContent(
        val title: String,
        val patientLine: String,
        val rangeLine: String,
        val summaryLine: String,
        val disclaimerLine: String,
        val medsSectionTitle: String,
        val medicineLines: List<Pair<String, String?>>,
        val logSectionTitle: String,
        val doseLines: List<String>,
        val totalDoses: Int,
        val takenDoses: Int,
        val adherencePercent: Int,
    )

    fun buildReportContent(
        profileName: String,
        startDate: LocalDate,
        endDate: LocalDate,
        medicines: List<MedicineEntity>,
        doses: List<DoseRecordEntity>,
        calendarType: String,
        isPersian: Boolean,
        is24h: Boolean,
    ): MedicationReportContent {
        val rangeLabel = if (isPersian) {
            "${JalaliCalendar.formatShortDate(startDate, calendarType, true)} تا ${JalaliCalendar.formatShortDate(endDate, calendarType, true)}"
        } else {
            "${JalaliCalendar.formatShortDate(startDate, calendarType, false)} to ${JalaliCalendar.formatShortDate(endDate, calendarType, false)}"
        }

        val total = doses.size
        val taken = doses.count { it.status == DoseStatus.TAKEN.key }
        val missed = doses.count { it.status == DoseStatus.MISSED.key }
        val skipped = doses.count { it.status == DoseStatus.SKIPPED.key }
        val adherence = if (total > 0) (taken * 100) / total else 0

        val title = if (isPersian) "گزارش مصرف و پایبندی دارویی — MediTime" else "MediTime - Medication Adherence & Schedule Report"
        val patientLine = if (isPersian) "بیمار / پروفایل: $profileName" else "Patient / Profile: $profileName"
        val rangeLine = if (isPersian) "بازه زمانی: $rangeLabel" else "Date Range: $rangeLabel"
        val summaryLine = if (isPersian) {
            "خلاصه: ${JalaliCalendar.formatInt(total, true)} نوبت | ${JalaliCalendar.formatInt(taken, true)} مصرف‌شده | ${JalaliCalendar.formatInt(missed, true)} فراموش‌شده | ${JalaliCalendar.formatInt(skipped, true)} ردشده | پایبندی ثبت‌شده: ${JalaliCalendar.formatInt(adherence, true)}٪"
        } else {
            "Summary: $total scheduled | $taken taken | $missed missed | $skipped skipped | Recorded adherence: $adherence%"
        }
        val disclaimerLine = if (isPersian) {
            "توضیح: این گزارش صرفاً خلاصه ثبت‌های کاربر است و جایگزین ارزیابی پزشک یا داروساز نیست."
        } else {
            "Note: Summary of user-logged records only; not a clinical or medical assessment."
        }
        val medsTitle = if (isPersian) {
            "داروهای ثبت‌شده (${JalaliCalendar.formatInt(medicines.size, true)})"
        } else {
            "Registered Medications (${medicines.size})"
        }
        val medLines = medicines.map { med ->
            val statusStr = if (isPersian) {
                if (med.isActive) "فعال" else "متوقف"
            } else {
                if (med.isActive) "Active" else "Paused"
            }
            val freq = FrequencyType.fromKey(med.frequencyType)
            val freqLabel = if (isPersian) freq.labelFa else freq.labelEn
            val strengthPart = med.strength?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            val amtStr = JalaliCalendar.toLocalizedDigits(med.dosageAmount.toString().removeSuffix(".0"), isPersian)
            val main = "• ${med.name}$strengthPart | $amtStr ${med.dosageUnit} | $freqLabel [$statusStr]"
            val instr = med.instructions?.takeIf { it.isNotBlank() }?.let {
                val instrPrefix = if (isPersian) "دستور مصرف" else "Instructions"
                "  $instrPrefix: $it"
            }
            main to instr
        }
        val logTitle = if (isPersian) {
            "سابقه ثبت مصرف دوزها (${JalaliCalendar.formatInt(doses.size, true)} مورد)"
        } else {
            "Dose Intake Log (${doses.size} records)"
        }
        val doseLines = doses
            .sortedWith(compareByDescending<DoseRecordEntity> { it.scheduledDateEpochDay }.thenBy { it.scheduledTime })
            .map { dose ->
                val dateStr = JalaliCalendar.formatShortDate(LocalDate.ofEpochDay(dose.scheduledDateEpochDay), calendarType, isPersian)
                val schedStr = JalaliCalendar.formatTime(dose.scheduledTime, is24h, isPersian)
                val amtStr = JalaliCalendar.toLocalizedDigits(dose.dosageAmount.toString().removeSuffix(".0"), isPersian)
                val statusLabel = localizedStatusLabel(dose.status, isPersian)
                val takenStr = dose.takenAtMillis?.let {
                    val t = JalaliCalendar.formatEpochMillisTime(it, is24h, isPersian)
                    if (isPersian) "ثبت مصرف: $t" else "Taken at $t"
                } ?: "-"
                "$dateStr $schedStr | ${dose.medicineName} ($amtStr ${dose.dosageUnit}) | $statusLabel | $takenStr"
            }

        return MedicationReportContent(
            title = title,
            patientLine = patientLine,
            rangeLine = rangeLine,
            summaryLine = summaryLine,
            disclaimerLine = disclaimerLine,
            medsSectionTitle = medsTitle,
            medicineLines = medLines,
            logSectionTitle = logTitle,
            doseLines = doseLines,
            totalDoses = total,
            takenDoses = taken,
            adherencePercent = adherence,
        )
    }

    fun generateMedicationReportPdf(
        context: Context,
        profileName: String,
        startDate: LocalDate,
        endDate: LocalDate,
        medicines: List<MedicineEntity>,
        doses: List<DoseRecordEntity>,
        calendarType: String,
        isPersian: Boolean,
        is24h: Boolean,
    ): File {
        val report = buildReportContent(
            profileName = profileName,
            startDate = startDate,
            endDate = endDate,
            medicines = medicines,
            doses = doses,
            calendarType = calendarType,
            isPersian = isPersian,
            is24h = is24h,
        )
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val contentWidth = (pageWidth - 2 * margin).toInt()
        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 126, 99)
            textSize = 18f
            isFakeBoldText = true
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 36, 33)
            textSize = 13f
            isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(45, 58, 54)
            textSize = 10.5f
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(95, 110, 105)
            textSize = 9.5f
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(211, 223, 217)
            strokeWidth = 1f
        }

        var y = 42f

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 48f) {
                document.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = document.startPage(pageInfo)
                canvas = page.canvas
                y = 42f
            }
        }

        fun drawWrappedText(text: String, paint: TextPaint, extraGap: Float = 5f) {
            val alignment = if (isPersian) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            val dir = if (isPersian) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(alignment)
                .setTextDirection(dir)
                .setLineSpacing(2f, 1.05f)
                .build()

            val h = layout.height.toFloat()
            ensureSpace(h + extraGap)
            canvas.save()
            canvas.translate(margin, y)
            layout.draw(canvas)
            canvas.restore()
            y += h + extraGap
        }

        drawWrappedText(report.title, titlePaint, 8f)
        drawWrappedText(report.patientLine, bodyPaint, 4f)
        drawWrappedText(report.rangeLine, bodyPaint, 6f)
        drawWrappedText(report.summaryLine, headingPaint, 4f)
        drawWrappedText(report.disclaimerLine, mutedPaint, 8f)

        ensureSpace(14f)
        canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
        y += 14f

        drawWrappedText(report.medsSectionTitle, headingPaint, 6f)
        report.medicineLines.forEach { (main, instr) ->
            drawWrappedText(main, bodyPaint, 3f)
            if (instr != null) {
                drawWrappedText(instr, mutedPaint, 4f)
            }
        }

        y += 6f
        ensureSpace(24f)
        canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
        y += 14f

        drawWrappedText(report.logSectionTitle, headingPaint, 6f)
        report.doseLines.forEach { line ->
            drawWrappedText(line, bodyPaint, 3f)
        }

        document.finishPage(page)

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "MediTime_Report_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { out ->
            document.writeTo(out)
        }
        document.close()
        return file
    }

    private fun localizedStatusLabel(statusKey: String, isPersian: Boolean): String {
        return when (DoseStatus.fromKey(statusKey)) {
            DoseStatus.TAKEN -> if (isPersian) "مصرف شده" else "Taken"
            DoseStatus.DUE_NOW -> if (isPersian) "زمان مصرف" else "Due now"
            DoseStatus.SNOOZED -> if (isPersian) "به تعویق افتاده" else "Snoozed"
            DoseStatus.MISSED -> if (isPersian) "فراموش شده" else "Missed"
            DoseStatus.SKIPPED -> if (isPersian) "رد شده" else "Skipped"
            DoseStatus.UPCOMING -> if (isPersian) "در پیش رو" else "Upcoming"
        }
    }
}
