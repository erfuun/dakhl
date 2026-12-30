package com.hesab.app.quicknote

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.hesab.app.HesabApplication
import com.hesab.app.MainActivity
import com.hesab.app.R
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.model.TransactionType
import com.hesab.app.stt.SpeechToText
import com.hesab.app.stt.Transcript
import com.hesab.app.stt.VoiceNoteListener
import com.hesab.app.stt.VoicePhase
import com.hesab.app.stt.VoiceRecording
import com.hesab.app.stt.joinNote
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.formatAmount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Displays a compact pill below the camera cutout at the top of the screen when a
 * bank transaction arrives while the phone is unlocked. Tapping the pill expands an inline Persian
 * note input right in place without leaving the current app.
 */
object QuickNoteOverlayController {
  private const val AUTO_DISMISS_MS = 20_000L
  private const val SAVED_BANNER_MS = 1_200L

  private val mainHandler = Handler(Looper.getMainLooper())
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  /** One pill on screen. Like all state below, only touched on the main thread. */
  private class Pill(
    val root: View,
    val transaction: TransactionEntity,
  ) {
    var isExpanded = false

    /** Whether the transaction should get a notification if this pill goes away unanswered. */
    var needsFallback = true

    /** The voice note being recorded in this pill. */
    var recording: VoiceRecording? = null

    /** What to do with the note once [recording] has ended without an error. */
    var afterVoice: (() -> Unit)? = null

    fun discardRecording() {
      afterVoice = null
      recording?.cancel()
    }
  }

  private var currentPill: Pill? = null
  private val pendingTransactions = ArrayDeque<TransactionEntity>()
  private var autoDismissRunnable: Runnable? = null

  fun show(context: Context, transaction: TransactionEntity) {
    val appContext = context.applicationContext
    if (!QuickNotePrefs.hasOverlayPermission(appContext)) return

    mainHandler.post {
      currentPill?.let { open ->
        // It may hold a note in progress, so new transactions must wait for it
        if (open.isExpanded) {
          pendingTransactions.addLast(transaction)
          return@post
        }
        removePill(appContext, open)
        if (open.needsFallback) postFallbackNotification(appContext, open.transaction)
      }
      val windowManager = appContext.getSystemService(WindowManager::class.java) ?: return@post
      val density = appContext.resources.displayMetrics.density
      val screenWidth = appContext.resources.displayMetrics.widthPixels

      fun dp(v: Int): Int = (v * density).toInt()

      val fontRegular = ResourcesCompat.getFont(appContext, R.font.estedad_regular) ?: Typeface.DEFAULT
      val fontMedium = ResourcesCompat.getFont(appContext, R.font.estedad_medium) ?: Typeface.DEFAULT
      val fontSemiBold = ResourcesCompat.getFont(appContext, R.font.estedad_semibold) ?: Typeface.DEFAULT_BOLD

      val isExpense = transaction.type == TransactionType.EXPENSE
      val accentColor = if (isExpense) Color.parseColor("#FF453A") else Color.parseColor("#30D158")
      val saveGreen = Color.parseColor("#30D158")
      val pillBgColor = Color.parseColor("#14161A")
      val pillStrokeColor = Color.parseColor("#2B303B")
      val inputBgColor = Color.parseColor("#1F232B")
      val secondaryBtnBg = Color.parseColor("#252A34")
      val textPrimary = Color.WHITE
      val textSecondary = Color.parseColor("#A1A7B3")

      val amountText = formatAmount(transaction.amountRial, CurrencyUnit.TOMAN, includeUnit = true)
      val typeTitle = if (isExpense) "خرید جدید" else "واریز جدید"
      val bankTitle = transaction.bankName?.takeIf { it.isNotBlank() } ?: typeTitle

      val rootWrapper =
        object : FrameLayout(appContext) {
          override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
              currentPill
                ?.takeIf { it.root === this }
                ?.let { dismissAnimated(appContext, it, fallbackToNotification = false) }
              return true
            }
            return super.dispatchKeyEvent(event)
          }
        }.apply {
          layoutDirection = View.LAYOUT_DIRECTION_RTL
          setPadding(dp(12), dp(14), dp(12), dp(16))
          clipToPadding = false
          clipChildren = false
        }
      val pill = Pill(rootWrapper, transaction)

      val cardBackground =
        GradientDrawable().apply {
          shape = GradientDrawable.RECTANGLE
          cornerRadius = dp(26).toFloat()
          setColor(pillBgColor)
          setStroke(dp(1), pillStrokeColor)
        }

      val card =
        LinearLayout(appContext).apply {
          orientation = LinearLayout.VERTICAL
          background = cardBackground
          elevation = dp(14).toFloat()
          layoutDirection = View.LAYOUT_DIRECTION_RTL
          setPadding(dp(16), dp(12), dp(16), dp(12))
        }

      // ---- 1) Compact Notch Pill Row ----
      val collapsedRow =
        LinearLayout(appContext).apply {
          orientation = LinearLayout.HORIZONTAL
          gravity = Gravity.CENTER_VERTICAL
          layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

      val statusDot =
        View(appContext).apply {
          background =
            GradientDrawable().apply {
              shape = GradientDrawable.OVAL
              setColor(accentColor)
            }
        }
      collapsedRow.addView(
        statusDot,
        LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(10) },
      )

      val titleCol =
        LinearLayout(appContext).apply {
          orientation = LinearLayout.VERTICAL
          layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
      val amountView =
        TextView(appContext).apply {
          text = amountText
          setTextColor(textPrimary)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
          typeface = fontSemiBold
          maxLines = 1
          ellipsize = TextUtils.TruncateAt.END
        }
      val bankSubView =
        TextView(appContext).apply {
          text = if (bankTitle == typeTitle) typeTitle else "$typeTitle • $bankTitle"
          setTextColor(textSecondary)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
          typeface = fontRegular
          maxLines = 1
          ellipsize = TextUtils.TruncateAt.END
        }
      titleCol.addView(amountView)
      titleCol.addView(bankSubView)
      collapsedRow.addView(
        titleCol,
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
          marginEnd = dp(10)
        },
      )

      val voiceAvailable = SpeechToText.hasRecordAudioPermission(appContext)

      val collapsedMicBtn =
        TextView(appContext).apply {
          text = "🎤"
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
          gravity = Gravity.CENTER
          background =
            GradientDrawable().apply {
              shape = GradientDrawable.OVAL
              setColor(Color.parseColor("#2A303D"))
            }
          setPadding(dp(7), dp(5), dp(7), dp(5))
          visibility = if (voiceAvailable) View.VISIBLE else View.GONE
        }
      collapsedRow.addView(
        collapsedMicBtn,
        LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(6) },
      )

      val noteChip =
        TextView(appContext).apply {
          text = "یادداشت +"
          setTextColor(Color.parseColor("#0A0D10"))
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
          typeface = fontSemiBold
          background =
            GradientDrawable().apply {
              shape = GradientDrawable.RECTANGLE
              cornerRadius = dp(16).toFloat()
              setColor(saveGreen)
            }
          setPadding(dp(11), dp(5), dp(11), dp(5))
        }
      collapsedRow.addView(
        noteChip,
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
          )
          .apply { marginEnd = dp(6) },
      )

      val closeBtn =
        TextView(appContext).apply {
          text = "✕"
          setTextColor(textSecondary)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
          typeface = fontMedium
          gravity = Gravity.CENTER
          setPadding(dp(8), dp(4), dp(8), dp(4))
        }
      collapsedRow.addView(closeBtn)

      card.addView(
        collapsedRow,
        LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.MATCH_PARENT,
          LinearLayout.LayoutParams.WRAP_CONTENT,
        ),
      )

      // ---- 2) Expanded Note Composer (initially GONE) ----
      val expandedContainer =
        LinearLayout(appContext).apply {
          orientation = LinearLayout.VERTICAL
          visibility = View.GONE
          layoutDirection = View.LAYOUT_DIRECTION_RTL
          setPadding(0, dp(10), 0, dp(2))
        }

      val inputRow =
        LinearLayout(appContext).apply {
          orientation = LinearLayout.HORIZONTAL
          gravity = Gravity.CENTER_VERTICAL
          layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

      val noteInput =
        EditText(appContext).apply {
          hint = "بابت چی بود؟ (مثلاً قهوه، تاکسی، خرید خونه...)"
          setHintTextColor(Color.parseColor("#7D8594"))
          setTextColor(textPrimary)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
          typeface = fontRegular
          inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
          imeOptions = EditorInfo.IME_ACTION_DONE
          maxLines = 3
          minLines = 1
          gravity = Gravity.START or Gravity.CENTER_VERTICAL
          textDirection = View.TEXT_DIRECTION_RTL
          background =
            GradientDrawable().apply {
              shape = GradientDrawable.RECTANGLE
              cornerRadius = dp(14).toFloat()
              setColor(inputBgColor)
              setStroke(dp(1), Color.parseColor("#343A46"))
            }
          setPadding(dp(14), dp(11), dp(14), dp(11))
        }
      inputRow.addView(
        noteInput,
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
      )

      val expandedMicBg =
        GradientDrawable().apply {
          shape = GradientDrawable.RECTANGLE
          cornerRadius = dp(14).toFloat()
          setColor(Color.parseColor("#2A303D"))
        }
      val expandedMicBtn =
        TextView(appContext).apply {
          text = "🎤"
          setTextColor(textPrimary)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
          gravity = Gravity.CENTER
          background = expandedMicBg
          visibility = if (voiceAvailable) View.VISIBLE else View.GONE
        }
      inputRow.addView(
        expandedMicBtn,
        LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(8) },
      )
      expandedContainer.addView(
        inputRow,
        LinearLayout.LayoutParams(
          LinearLayout.LayoutParams.MATCH_PARENT,
          LinearLayout.LayoutParams.WRAP_CONTENT,
        ),
      )

      val voiceStatusView =
        TextView(appContext).apply {
          text = ""
          setTextColor(Color.parseColor("#64D2FF"))
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
          typeface = fontMedium
          visibility = View.GONE
          setPadding(dp(4), dp(6), dp(4), 0)
        }
      expandedContainer.addView(voiceStatusView)

      val actionsRow =
        LinearLayout(appContext).apply {
          orientation = LinearLayout.HORIZONTAL
          gravity = Gravity.CENTER_VERTICAL
          layoutDirection = View.LAYOUT_DIRECTION_RTL
          setPadding(0, dp(10), 0, 0)
        }

      val saveBtn =
        TextView(appContext).apply {
          text = "ذخیره یادداشت"
          setTextColor(Color.parseColor("#0A0D10"))
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
          typeface = fontSemiBold
          gravity = Gravity.CENTER
          background =
            GradientDrawable().apply {
              shape = GradientDrawable.RECTANGLE
              cornerRadius = dp(14).toFloat()
              setColor(saveGreen)
            }
          setPadding(dp(16), dp(9), dp(16), dp(9))
        }

      val openFullBtn =
        TextView(appContext).apply {
          text = "ویرایش کامل"
          setTextColor(textPrimary)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
          typeface = fontMedium
          gravity = Gravity.CENTER
          background =
            GradientDrawable().apply {
              shape = GradientDrawable.RECTANGLE
              cornerRadius = dp(14).toFloat()
              setColor(secondaryBtnBg)
            }
          setPadding(dp(14), dp(9), dp(14), dp(9))
        }

      actionsRow.addView(
        saveBtn,
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
          marginEnd = dp(8)
        },
      )
      if (transaction.id > 0L) {
        actionsRow.addView(
          openFullBtn,
          LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
      }

      expandedContainer.addView(actionsRow)
      card.addView(expandedContainer)

      // ---- 3) Saved Feedback Row (initially GONE) ----
      val savedFeedbackView =
        TextView(appContext).apply {
          text = "یادداشت ذخیره شد ✓"
          setTextColor(saveGreen)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
          typeface = fontSemiBold
          gravity = Gravity.CENTER
          visibility = View.GONE
          setPadding(dp(16), dp(4), dp(16), dp(4))
        }
      card.addView(savedFeedbackView)

      rootWrapper.addView(
        card,
        FrameLayout.LayoutParams(
          FrameLayout.LayoutParams.MATCH_PARENT,
          FrameLayout.LayoutParams.WRAP_CONTENT,
          Gravity.TOP or Gravity.CENTER_HORIZONTAL,
        ),
      )

      val collapsedWidth = (screenWidth * 0.90f).toInt().coerceAtMost(dp(400))
      val expandedWidth = (screenWidth * 0.95f).toInt().coerceAtMost(dp(440))
      val topSafeOffset = computeTopSafeInsetPx(appContext, windowManager, dp(36)) + dp(4)

      val layoutParams =
        WindowManager.LayoutParams(
            collapsedWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
              WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
              WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
          )
          .apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = topSafeOffset
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
              layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
          }

      var noteBeforeVoice = ""

      fun showVoicePhase(phase: VoicePhase?) {
        when (phase) {
          null -> {
            expandedMicBtn.text = "🎤"
            expandedMicBg.setColor(Color.parseColor("#2A303D"))
            voiceStatusView.visibility = View.GONE
          }
          VoicePhase.PREPARING -> {
            expandedMicBtn.text = "■"
            expandedMicBg.setColor(Color.parseColor("#FF9F0A"))
            voiceStatusView.setTextColor(Color.parseColor("#FFD60A"))
            voiceStatusView.text = "در حال آماده‌سازی مدل صوتی آفلاین..."
            voiceStatusView.visibility = View.VISIBLE
          }
          VoicePhase.LISTENING -> {
            expandedMicBtn.text = "■"
            expandedMicBg.setColor(Color.parseColor("#FF453A"))
            voiceStatusView.setTextColor(Color.parseColor("#FF6961"))
            voiceStatusView.text = "در حال گوش دادن... صحبت کنید و برای توقف ■ را بزنید"
            voiceStatusView.visibility = View.VISIBLE
          }
          VoicePhase.FINISHING -> {
            expandedMicBtn.text = "…"
            expandedMicBg.setColor(Color.parseColor("#0A84FF"))
            voiceStatusView.setTextColor(Color.parseColor("#64D2FF"))
            voiceStatusView.text = "در حال نهایی‌سازی متن..."
            voiceStatusView.visibility = View.VISIBLE
          }
        }
      }

      fun showNote(text: CharSequence) {
        noteInput.setText(text)
        noteInput.setSelection(text.length)
      }

      var isSaving = false

      /** Runs [onSaved] once the note is stored. If that fails, the text stays in the pill. */
      fun saveNote(text: String, onSaved: () -> Unit) {
        val app = appContext as? HesabApplication ?: return
        if (isSaving) return
        isSaving = true
        noteInput.isEnabled = false
        saveBtn.isEnabled = false
        openFullBtn.isEnabled = false
        ioScope.launch {
          val saved =
            runCatching { app.repository.updateTransactionNote(transaction.id, text) }
              .getOrDefault(false)
          if (saved) QuickNoteNotifier.cancelTransactionNotification(appContext, transaction.id)
          mainHandler.post {
            isSaving = false
            if (currentPill !== pill) return@post
            if (saved) {
              onSaved()
            } else {
              noteInput.isEnabled = true
              saveBtn.isEnabled = true
              openFullBtn.isEnabled = true
              noteInput.error = "یادداشت ذخیره نشد؛ شاید تراکنش حذف شده باشد"
            }
          }
        }
      }

      fun hideKeyboard() {
        val imm = appContext.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(noteInput.windowToken, 0)
      }

      fun saveNoteAndClose() {
        pill.recording?.let {
          pill.afterVoice = { saveNoteAndClose() }
          it.finish()
          return
        }
        val text = noteInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
          noteInput.error = "یادداشت خالی است"
          return
        }
        saveNote(text) {
          hideKeyboard()
          collapsedRow.visibility = View.GONE
          expandedContainer.visibility = View.GONE
          savedFeedbackView.visibility = View.VISIBLE
          layoutParams.flags =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
              WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
              WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
          layoutParams.width = WindowManager.LayoutParams.WRAP_CONTENT
          runCatching { windowManager.updateViewLayout(rootWrapper, layoutParams) }

          mainHandler.postDelayed(
            { dismissAnimated(appContext, pill, fallbackToNotification = false) },
            SAVED_BANNER_MS,
          )
        }
      }

      /** Stores the note first, because the editor loads the transaction from the database. */
      fun openFullEditor() {
        pill.recording?.let {
          pill.afterVoice = { openFullEditor() }
          it.finish()
          return
        }
        fun open() {
          hideKeyboard()
          val openIntent =
            Intent(appContext, MainActivity::class.java).apply {
              flags =
                Intent.FLAG_ACTIVITY_NEW_TASK or
                  Intent.FLAG_ACTIVITY_SINGLE_TOP or
                  Intent.FLAG_ACTIVITY_CLEAR_TOP
              putExtra(QuickNoteNotifier.EXTRA_OPEN_TRANSACTION_ID, transaction.id)
            }
          appContext.startActivity(openIntent)
          removePill(appContext, pill)
          showNextPending(appContext)
        }
        val text = noteInput.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) open() else saveNote(text) { open() }
      }

      fun expandForInput(showKeyboard: Boolean = true) {
        if (pill.isExpanded) return
        pill.isExpanded = true
        cancelAutoDismiss()

        collapsedMicBtn.visibility = View.GONE
        noteChip.visibility = View.GONE
        expandedContainer.visibility = View.VISIBLE
        cardBackground.cornerRadius = dp(22).toFloat()

        layoutParams.flags =
          WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        layoutParams.softInputMode =
          if (showKeyboard) WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
          else WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        layoutParams.width = expandedWidth
        runCatching { windowManager.updateViewLayout(rootWrapper, layoutParams) }

        expandedContainer.alpha = 0f
        ObjectAnimator.ofFloat(expandedContainer, View.ALPHA, 0f, 1f).apply {
          duration = 180L
          start()
        }

        if (showKeyboard) {
          noteInput.requestFocus()
          mainHandler.postDelayed(
            {
              val imm = appContext.getSystemService(InputMethodManager::class.java)
              imm?.showSoftInput(noteInput, 0)
            },
            150L,
          )
        }
      }

      fun toggleVoiceRecording() {
        pill.recording?.let {
          it.finish()
          return
        }
        val imm = appContext.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(noteInput.windowToken, 0)
        noteBeforeVoice = noteInput.text?.toString().orEmpty()
        // Dictated text is shown in the field while it changes, so it can't be edited until it is final.
        noteInput.isEnabled = false

        pill.recording =
          SpeechToText.start(
            appContext,
            object : VoiceNoteListener {
              override fun onPhaseChanged(phase: VoicePhase) = showVoicePhase(phase)

              override fun onTranscript(transcript: Transcript) {
                val text = SpannableStringBuilder(joinNote(noteBeforeVoice, transcript.text))
                if (transcript.unsettledLength > 0) {
                  text.setSpan(
                    ForegroundColorSpan(Color.argb(135, 255, 255, 255)),
                    (text.length - transcript.unsettledLength).coerceAtLeast(0),
                    text.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                  )
                }
                showNote(text)
              }

              override fun onEnded(text: String, error: String?) {
                val next = pill.afterVoice.takeIf { error == null }
                pill.recording = null
                pill.afterVoice = null
                noteInput.isEnabled = true
                showNote(joinNote(noteBeforeVoice, text))
                showVoicePhase(null)
                if (error != null) {
                  voiceStatusView.setTextColor(Color.parseColor("#FF6961"))
                  voiceStatusView.text = error
                  voiceStatusView.visibility = View.VISIBLE
                }
                next?.invoke()
              }
            },
            outsideApp = true,
          )
      }

      collapsedRow.setOnClickListener { expandForInput(showKeyboard = true) }
      noteChip.setOnClickListener { expandForInput(showKeyboard = true) }
      collapsedMicBtn.setOnClickListener {
        expandForInput(showKeyboard = false)
        toggleVoiceRecording()
      }
      expandedMicBtn.setOnClickListener { toggleVoiceRecording() }
      closeBtn.setOnClickListener {
        pill.discardRecording()
        hideKeyboard()
        dismissAnimated(appContext, pill, fallbackToNotification = false)
      }
      saveBtn.setOnClickListener { saveNoteAndClose() }
      noteInput.setOnEditorActionListener { _, actionId, _ ->
        if (actionId == EditorInfo.IME_ACTION_DONE) {
          saveNoteAndClose()
          true
        } else {
          false
        }
      }
      openFullBtn.setOnClickListener { openFullEditor() }

      runCatching {
          windowManager.addView(rootWrapper, layoutParams)
          currentPill = pill

          val startOffset = -dp(14).toFloat()
          card.translationY = startOffset
          card.scaleX = 0.92f
          card.scaleY = 0.92f
          card.alpha = 0f
          card.animate()
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(240L)
            .setInterpolator(DecelerateInterpolator(2.2f))
            .start()

          val dismissTask = Runnable {
            if (!pill.isExpanded) {
              dismissAnimated(appContext, pill, fallbackToNotification = true)
            }
          }
          autoDismissRunnable = dismissTask
          mainHandler.postDelayed(dismissTask, AUTO_DISMISS_MS)
        }
        .onFailure {
          postFallbackNotification(appContext, transaction)
          showNextPending(appContext)
        }
    }
  }

  /** Fades out [pill]. Does nothing if another pill has already taken its place. */
  private fun dismissAnimated(context: Context, pill: Pill, fallbackToNotification: Boolean) {
    if (currentPill !== pill) return
    cancelAutoDismiss()
    pill.needsFallback = fallbackToNotification
    pill.root
      .animate()
      .alpha(0f)
      .translationY(-24f)
      .setDuration(180L)
      .setInterpolator(AccelerateInterpolator())
      .setListener(
        object : AnimatorListenerAdapter() {
          override fun onAnimationEnd(animation: Animator) {
            // If show() replaced this pill mid-animation, it also handled the fallback.
            if (currentPill !== pill) return
            removePill(context, pill)
            if (pill.needsFallback) postFallbackNotification(context, pill.transaction)
            showNextPending(context)
          }
        }
      )
      .start()
  }

  private fun removePill(context: Context, pill: Pill) {
    if (currentPill !== pill) return
    pill.discardRecording()
    cancelAutoDismiss()
    currentPill = null
    val windowManager = context.applicationContext.getSystemService(WindowManager::class.java)
    runCatching { windowManager?.removeViewImmediate(pill.root) }
  }

  /** Shows the next queued transaction, or notifies about it if a pill can't be shown anymore. */
  private fun showNextPending(context: Context) {
    while (true) {
      val next = pendingTransactions.removeFirstOrNull() ?: return
      if (QuickNoteDispatcher.canShowOverlay(context)) {
        show(context, next)
        return
      }
      postFallbackNotification(context, next)
    }
  }

  private fun postFallbackNotification(context: Context, transaction: TransactionEntity) {
    if (QuickNotePrefs.isNotificationEnabled(context)) {
      QuickNoteNotifier.showTransactionNotification(context, transaction)
    }
  }

  private fun cancelAutoDismiss() {
    autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
    autoDismissRunnable = null
  }

  private fun computeTopSafeInsetPx(
    context: Context,
    windowManager: WindowManager,
    fallbackPx: Int,
  ): Int {
    val metricsTop =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            val insets =
              windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
              )
            insets.top
          }
          .getOrDefault(0)
      } else {
        0
      }
    val statusBarResId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
    val statusBarPx =
      if (statusBarResId > 0) context.resources.getDimensionPixelSize(statusBarResId) else 0
    return maxOf(metricsTop, statusBarPx, fallbackPx)
  }
}
