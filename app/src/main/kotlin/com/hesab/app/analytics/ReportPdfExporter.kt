package com.hesab.app.analytics

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.hesab.app.R
import com.hesab.app.data.model.TransactionType
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.formatAmount
import com.hesab.app.util.toPersianDigits
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ReportPdfExporter {
  private const val PAGE_WIDTH = 595
  private const val PAGE_HEIGHT = 842
  private const val MARGIN = 36f
  private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2f
  private const val FOOTER_Y = PAGE_HEIGHT - 24f

  suspend fun exportReport(
    context: Context,
    analytics: MonthlyAnalytics,
    currencyUnit: CurrencyUnit,
  ): File =
    withContext(Dispatchers.IO) {
      val regular =
        ResourcesCompat.getFont(context, R.font.estedad_regular) ?: Typeface.DEFAULT
      val semiBold =
        ResourcesCompat.getFont(context, R.font.estedad_semibold) ?: Typeface.DEFAULT_BOLD
      val bold =
        ResourcesCompat.getFont(context, R.font.estedad_bold) ?: Typeface.DEFAULT_BOLD

      val document = PdfDocument()
      val pages = mutableListOf<PdfDocument.Page>()
      var pageNumber = 0
      lateinit var currentPage: PdfDocument.Page
      lateinit var canvas: Canvas
      var y = MARGIN

      val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFFFF") }
      val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8F9FB") }
      val cardStrokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.parseColor("#E5E7EB")
          style = Paint.Style.STROKE
          strokeWidth = 0.8f
        }
      val dividerPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.parseColor("#E5E7EB")
          strokeWidth = 0.7f
        }
      val headerBgPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }

      fun textPaint(
        size: Float,
        typeface: Typeface,
        colorHex: String,
        align: Paint.Align = Paint.Align.RIGHT,
      ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          textSize = size
          this.typeface = typeface
          color = Color.parseColor(colorHex)
          textAlign = align
        }

      val titleWhite = textPaint(18f, bold, "#FFFFFF")
      val subtitleWhite = textPaint(10f, regular, "#CBD5E1")
      val sectionTitle = textPaint(12f, bold, "#0F172A")
      val labelGray = textPaint(9f, regular, "#64748B")
      val bodyDark = textPaint(10f, regular, "#1E293B")
      val bodyBold = textPaint(10f, semiBold, "#0F172A")
      val greenBold = textPaint(12f, bold, "#16A34A")
      val redBold = textPaint(12f, bold, "#DC2626")
      val blueBold = textPaint(12f, bold, "#0284C7")
      val footerPaint = textPaint(8.5f, regular, "#94A3B8", Paint.Align.CENTER)

      fun startNewPage() {
        if (pageNumber > 0) {
          document.finishPage(currentPage)
        }
        pageNumber++
        val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        currentPage = document.startPage(info)
        pages += currentPage
        canvas = currentPage.canvas
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint)
        y = MARGIN
      }

      fun ensureSpace(neededHeight: Float) {
        if (y + neededHeight > FOOTER_Y - 20f) {
          drawFooter(canvas, pageNumber, footerPaint)
          startNewPage()
        }
      }

      startNewPage()

      // 1. Header Banner
      val headerRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 74f)
      canvas.drawRoundRect(headerRect, 12f, 12f, headerBgPaint)
      val periodKindTitle =
        if (analytics.periodType == ReportPeriodType.WEEKLY) "گزارش مالی هفتگی دخل"
        else "گزارش مالی ماهانه دخل"
      canvas.drawText(periodKindTitle, PAGE_WIDTH - MARGIN - 16f, y + 28f, titleWhite)
      canvas.drawText("دوره: ${analytics.periodLabel}", PAGE_WIDTH - MARGIN - 16f, y + 48f, subtitleWhite)
      val generatedDate = JalaliCalendar.today().formatFull()
      val leftSubtitle = textPaint(9f, regular, "#94A3B8", Paint.Align.LEFT)
      canvas.drawText("تاریخ گزارش: $generatedDate", MARGIN + 16f, y + 48f, leftSubtitle)
      if (analytics.periodType == ReportPeriodType.MONTHLY && analytics.monthStartDay > 1) {
        canvas.drawText(
          "شروع دوره ماهانه: روز ${toPersianDigits(analytics.monthStartDay.toString())}",
          MARGIN + 16f,
          y + 62f,
          leftSubtitle,
        )
      }
      y += 90f

      // 2. KPI Summary Cards (3 columns: Balance, Expense, Income from left to right; RTL visual order)
      val cardGap = 10f
      val cardWidth = (CONTENT_WIDTH - cardGap * 2f) / 3f
      val kpiHeight = 62f

      val kpis =
        listOf(
          Triple(
            "کل درآمد",
            formatAmount(analytics.incomeRial, currencyUnit, includeUnit = true),
            greenBold,
          ),
          Triple(
            "کل هزینه",
            formatAmount(analytics.expenseRial, currencyUnit, includeUnit = true),
            redBold,
          ),
          Triple(
            "تراز دوره",
            formatAmount(
              analytics.balanceRial,
              currencyUnit,
              includeUnit = true,
              showSign = analytics.balanceRial > 0L,
            ),
            if (analytics.balanceRial >= 0L) blueBold else redBold,
          ),
        )
      kpis.forEachIndexed { idx, (label, value, valuePaint) ->
        // Draw right-to-left: idx 0 on right, idx 2 on left
        val right = PAGE_WIDTH - MARGIN - idx * (cardWidth + cardGap)
        val left = right - cardWidth
        val rect = RectF(left, y, right, y + kpiHeight)
        canvas.drawRoundRect(rect, 10f, 10f, cardFillPaint)
        canvas.drawRoundRect(rect, 10f, 10f, cardStrokePaint)
        canvas.drawText(label, right - 12f, y + 22f, labelGray)
        canvas.drawText(value, right - 12f, y + 46f, valuePaint)
      }
      y += kpiHeight + 10f

      // Secondary metrics strip
      val stripRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 34f)
      canvas.drawRoundRect(stripRect, 8f, 8f, cardFillPaint)
      canvas.drawRoundRect(stripRect, 8f, 8f, cardStrokePaint)
      val savingsText =
        analytics.savingsRatePercent?.let {
          if (it >= 0) "نرخ پس‌انداز: ${toPersianDigits(it.toString())}٪"
          else "کسری: ${toPersianDigits(abs(it).toString())}٪"
        } ?: "نرخ پس‌انداز: —"
      val avgText =
        "میانگین هزینه روزانه: ${formatAmount(analytics.dailyAverageExpenseRial, currencyUnit, includeUnit = true)}"
      val countText =
        "تراکنش‌های محاسبه‌شده: ${toPersianDigits((analytics.expenseCount + analytics.incomeCount).toString())} مورد"
      canvas.drawText("$savingsText   |   $avgText   |   $countText", PAGE_WIDTH - MARGIN - 12f, y + 21f, bodyDark)
      y += 48f

      // 3. Category Breakdown Section
      if (analytics.expenseBreakdown.isNotEmpty()) {
        val visibleBreakdown = analytics.expenseBreakdown.take(10)
        ensureSpace(40f + visibleBreakdown.size * 26f)
        canvas.drawText("سهم دسته‌بندی‌های هزینه", PAGE_WIDTH - MARGIN, y + 12f, sectionTitle)
        y += 22f

        val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
        val barFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val leftAmountPaint = textPaint(9.5f, semiBold, "#334155", Paint.Align.LEFT)

        for (entry in visibleBreakdown) {
          val pct = (entry.share * 100f).roundToInt()
          canvas.drawText(entry.category.name, PAGE_WIDTH - MARGIN, y + 10f, bodyBold)
          canvas.drawText(
            "${formatAmount(entry.totalRial, currencyUnit, includeUnit = true)} (${toPersianDigits(pct.toString())}٪)",
            MARGIN,
            y + 10f,
            leftAmountPaint,
          )
          val trackTop = y + 15f
          val trackRect = RectF(MARGIN, trackTop, PAGE_WIDTH - MARGIN, trackTop + 5f)
          canvas.drawRoundRect(trackRect, 2.5f, 2.5f, barTrackPaint)
          val fillWidth = (CONTENT_WIDTH * entry.share.coerceIn(0.02f, 1f))
          barFillPaint.color = entry.category.colorHex.toInt()
          val fillRect = RectF(PAGE_WIDTH - MARGIN - fillWidth, trackTop, PAGE_WIDTH - MARGIN, trackTop + 5f)
          canvas.drawRoundRect(fillRect, 2.5f, 2.5f, barFillPaint)
          y += 26f
        }
        y += 10f
      }

      // 4. Daily Expense Bar Chart (properly RTL-aligned: first day on right, last day on left)
      if (analytics.expenseRial > 0L && analytics.dailyExpenses.isNotEmpty()) {
        ensureSpace(165f)
        canvas.drawText("نمودار هزینه روزانه", PAGE_WIDTH - MARGIN, y + 12f, sectionTitle)
        y += 20f

        val chartRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 122f)
        canvas.drawRoundRect(chartRect, 10f, 10f, cardFillPaint)
        canvas.drawRoundRect(chartRect, 10f, 10f, cardStrokePaint)

        val plotLeft = MARGIN + 14f
        val plotRight = PAGE_WIDTH - MARGIN - 14f
        val plotTop = y + 18f
        val plotBottom = y + 96f
        val plotWidth = plotRight - plotLeft
        val plotHeight = plotBottom - plotTop

        val peak = analytics.dailyExpenses.maxByOrNull { it.amountRial }
        val maxVal = (peak?.amountRial ?: 1L).coerceAtLeast(1L)

        // Average dashed line
        if (analytics.dailyAverageExpenseRial > 0L) {
          val avgRatio =
            (analytics.dailyAverageExpenseRial.toDouble() / maxVal.toDouble()).toFloat().coerceIn(0f, 1f)
          val avgY = plotBottom - plotHeight * avgRatio
          val dashPaint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
              color = Color.parseColor("#94A3B8")
              strokeWidth = 0.8f
              pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
            }
          canvas.drawLine(plotLeft, avgY, plotRight, avgY, dashPaint)
        }

        val count = analytics.dailyExpenses.size
        val slotWidth = plotWidth / count.toFloat()
        val barWidth = (slotWidth * 0.56f).coerceIn(4f, 18f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val tinyCenter = textPaint(7.5f, regular, "#64748B", Paint.Align.CENTER)

        analytics.dailyExpenses.forEachIndexed { idx, point ->
          // RTL: index 0 on the right, last index on the left
          val slotRight = plotRight - idx * slotWidth
          val barLeft = slotRight - (slotWidth + barWidth) / 2f
          val ratio = (point.amountRial.toDouble() / maxVal.toDouble()).toFloat().coerceIn(0f, 1f)
          val barH = if (point.amountRial > 0L) (plotHeight * ratio).coerceAtLeast(3f) else 1.5f
          val isPeak = peak != null && point.epochDay == peak.epochDay && point.amountRial > 0L
          barPaint.color =
            when {
              isPeak -> Color.parseColor("#DC2626")
              point.amountRial > 0L -> Color.parseColor("#0284C7")
              else -> Color.parseColor("#CBD5E1")
            }
          canvas.drawRoundRect(
            RectF(barLeft, plotBottom - barH, barLeft + barWidth, plotBottom),
            barWidth / 2f,
            barWidth / 2f,
            barPaint,
          )
          if (analytics.periodType == ReportPeriodType.WEEKLY || idx == 0 || idx == count / 2 || idx == count - 1) {
            val lbl =
              if (analytics.periodType == ReportPeriodType.WEEKLY) point.label
              else toPersianDigits(point.dayOfMonth.toString())
            canvas.drawText(lbl, slotRight - slotWidth / 2f, plotBottom + 14f, tinyCenter)
          }
        }
        val ceilingPaint = textPaint(8f, regular, "#64748B", Paint.Align.LEFT)
        canvas.drawText(
          "سقف: ${formatAmount(maxVal, currencyUnit, includeUnit = true)}",
          plotLeft,
          y + 13f,
          ceilingPaint,
        )
        y += 136f
      }

      // 5. Insights
      if (analytics.insights.isNotEmpty()) {
        ensureSpace(32f + analytics.insights.size * 18f)
        canvas.drawText("نکات کلیدی", PAGE_WIDTH - MARGIN, y + 12f, sectionTitle)
        y += 22f
        for (insight in analytics.insights) {
          canvas.drawText("• $insight", PAGE_WIDTH - MARGIN, y + 10f, bodyDark)
          y += 17f
        }
        y += 8f
      }

      // 6. Transactions Table (paginated)
      if (analytics.periodTransactions.isNotEmpty()) {
        ensureSpace(64f)
        canvas.drawText(
          "فهرست تراکنش‌های دوره (${toPersianDigits(analytics.periodTransactions.size.toString())} مورد)",
          PAGE_WIDTH - MARGIN,
          y + 12f,
          sectionTitle,
        )
        y += 22f

        val colDateX = PAGE_WIDTH - MARGIN - 6f
        val colCatX = PAGE_WIDTH - MARGIN - 96f
        val colNoteX = PAGE_WIDTH - MARGIN - 205f
        val colAmountX = MARGIN + 6f
        val leftAmountHeader = textPaint(9f, bold, "#475569", Paint.Align.LEFT)
        val rightHeader = textPaint(9f, bold, "#475569", Paint.Align.RIGHT)

        fun drawTableHeader() {
          val hRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f)
          canvas.drawRoundRect(hRect, 5f, 5f, cardFillPaint)
          canvas.drawText("تاریخ", colDateX, y + 14f, rightHeader)
          canvas.drawText("دسته‌بندی", colCatX, y + 14f, rightHeader)
          canvas.drawText("توضیحات", colNoteX, y + 14f, rightHeader)
          canvas.drawText("مبلغ", colAmountX, y + 14f, leftAmountHeader)
          y += 26f
        }

        drawTableHeader()
        val rowAmountIncome = textPaint(9.5f, semiBold, "#16A34A", Paint.Align.LEFT)
        val rowAmountExpense = textPaint(9.5f, semiBold, "#1E293B", Paint.Align.LEFT)
        val rowAmountExcluded = textPaint(9.5f, regular, "#94A3B8", Paint.Align.LEFT)

        for (item in analytics.periodTransactions) {
          if (y + 22f > FOOTER_Y - 18f) {
            drawFooter(canvas, pageNumber, footerPaint)
            startNewPage()
            drawTableHeader()
          }
          val jalaliDate =
            JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(item.transaction.epochDay))
              .formatShort()
          val excluded = item.isExcludedFromTotals
          val isIncome = item.transaction.type == TransactionType.INCOME
          val signed = if (isIncome) item.transaction.amountRial else -item.transaction.amountRial
          val amountStr = formatAmount(signed, currencyUnit, includeUnit = true, showSign = true)

          val rawNote =
            buildString {
              val b = item.transaction.bankName?.takeIf { it.isNotBlank() }
              val n = item.transaction.note.trim()
              if (excluded) append("[خارج از جمع] ")
              when {
                b != null && n.isNotEmpty() && n.startsWith(b) -> append(n)
                b != null && n.isNotEmpty() -> append("$b • $n")
                b != null -> append(b)
                n.isNotEmpty() -> append(n)
                else -> append("—")
              }
            }
              .let { if (it.length > 36) it.take(35) + "…" else it }

          val catName =
            if (item.category.name.length > 16) item.category.name.take(15) + "…"
            else item.category.name

          canvas.drawText(jalaliDate, colDateX, y + 13f, bodyDark)
          canvas.drawText(catName, colCatX, y + 13f, bodyBold)
          canvas.drawText(rawNote, colNoteX, y + 13f, labelGray)
          canvas.drawText(
            amountStr,
            colAmountX,
            y + 13f,
            when {
              excluded -> rowAmountExcluded
              isIncome -> rowAmountIncome
              else -> rowAmountExpense
            },
          )
          canvas.drawLine(MARGIN, y + 19f, PAGE_WIDTH - MARGIN, y + 19f, dividerPaint)
          y += 22f
        }
      }

      drawFooter(canvas, pageNumber, footerPaint)
      document.finishPage(currentPage)

      val dir = File(context.cacheDir, "reports").apply { mkdirs() }
      val file = File(dir, "dakhl-report-${System.currentTimeMillis()}.pdf")
      FileOutputStream(file).use { out -> document.writeTo(out) }
      document.close()
      file
    }

  private fun drawFooter(canvas: Canvas, pageNumber: Int, paint: Paint) {
    canvas.drawText(
      "ساخته‌شده با دخل  •  صفحه ${toPersianDigits(pageNumber.toString())}",
      PAGE_WIDTH / 2f,
      FOOTER_Y,
      paint,
    )
  }

  fun sharePdf(context: Context, file: File) {
    val uri =
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "گزارش مالی دخل")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری گزارش PDF"))
  }
}
