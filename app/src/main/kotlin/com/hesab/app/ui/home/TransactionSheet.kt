package com.hesab.app.ui.home

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.stt.SpeechToText
import com.hesab.app.stt.Transcript
import com.hesab.app.stt.VoiceNoteListener
import com.hesab.app.stt.VoicePhase
import com.hesab.app.stt.VoiceRecording
import com.hesab.app.stt.joinNote
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.components.AppleSectionHeader
import com.hesab.app.ui.components.AppleSegmentedControl
import com.hesab.app.ui.components.categoryIconFor
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.JalaliCalendar
import com.hesab.app.util.formatAmount
import com.hesab.app.util.formatTime
import com.hesab.app.util.normalizeDigits
import com.hesab.app.util.parseUserAmountToRial
import com.hesab.app.util.rialToUnitAmount
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal const val TEXT_AUTOSAVE_DEBOUNCE_MS = 350L
private const val SAVED_BADGE_DURATION_MS = 1_800L

internal data class TransactionDraft(
  val amountRial: Long?,
  val type: TransactionType,
  val categoryId: Long,
  val note: String,
  val epochDay: Long,
  val createdAtMillis: Long,
  val bankName: String?,
  val excludeOverride: Boolean?,
) {
  val isValid: Boolean
    get() = amountRial != null && categoryId > 0L
}

internal fun resolveExcludeOverride(
  includeInTotals: Boolean,
  category: CategoryEntity?,
): Boolean? {
  val defaultExcluded = category?.excludeFromTotals ?: false
  return if (!includeInTotals == defaultExcluded) null else !includeInTotals
}

/** Takes over a note saved outside the sheet, but keeps text that was typed and not saved yet. */
internal fun mergeOutsideNote(outside: String, typed: String, lastSaved: String): String =
  if (typed.isBlank() || typed.trim() == lastSaved) outside else "$outside ${typed.trim()}"

internal fun autoSaveDelayMillis(
  previous: TransactionDraft,
  current: TransactionDraft,
): Long? {
  if (previous == current) return null
  if (!current.isValid) return null
  val nonTextChanged =
    previous.type != current.type ||
      previous.categoryId != current.categoryId ||
      previous.epochDay != current.epochDay ||
      previous.createdAtMillis != current.createdAtMillis ||
      previous.excludeOverride != current.excludeOverride
  return if (nonTextChanged) 0L else TEXT_AUTOSAVE_DEBOUNCE_MS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionSheet(
  initial: TransactionWithCategory?,
  categories: List<CategoryEntity>,
  currencyUnit: CurrencyUnit,
  onDismiss: () -> Unit,
  onSave: (Long, String, TransactionType, Long, String, Long, Long, String?, String?, Boolean?) -> Boolean,
  onDelete: (TransactionEntity) -> Unit,
  outsideNotes: Flow<String> = emptyFlow(),
) {
  val isEditing = initial != null
  val context = LocalContext.current
  val colors = AppleTheme.colors
  var recording by remember { mutableStateOf<VoiceRecording?>(null) }
  var voicePhase by remember { mutableStateOf<VoicePhase?>(null) }
  var voiceError by remember { mutableStateOf<String?>(null) }
  // Kept apart from the note until the recording ends, so unfinished text is never saved.
  var dictated by remember { mutableStateOf(Transcript()) }
  var closeAfterVoice by remember { mutableStateOf(false) }

  var type by remember { mutableStateOf(initial?.transaction?.type ?: TransactionType.EXPENSE) }
  var amountText by remember {
    mutableStateOf(
      initial?.transaction?.amountRial?.let { rialToUnitAmount(it, currencyUnit).toString() } ?: ""
    )
  }
  var note by remember { mutableStateOf(initial?.transaction?.note ?: "") }
  var bankName by remember { mutableStateOf(initial?.transaction?.bankName ?: "") }
  var epochDay by remember {
    mutableLongStateOf(initial?.transaction?.epochDay ?: LocalDate.now().toEpochDay())
  }
  var createdAtMillis by remember {
    mutableLongStateOf(initial?.transaction?.createdAtMillis ?: System.currentTimeMillis())
  }
  val smsHash = initial?.transaction?.smsHash
  var selectedCategoryId by remember { mutableLongStateOf(initial?.category?.id ?: 0L) }
  var includeInTotals by remember { mutableStateOf(!(initial?.isExcludedFromTotals ?: false)) }
  var userTouchedIncludeToggle by remember { mutableStateOf(initial?.transaction?.excludeFromTotals != null) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var showInvalidAmountDialog by remember { mutableStateOf(false) }
  var showSavedBadge by remember { mutableStateOf(false) }
  var savedTick by remember { mutableIntStateOf(0) }

  val filteredCategories = remember(categories, type) { categories.filter { it.type == type } }

  LaunchedEffect(filteredCategories) {
    if (filteredCategories.none { it.id == selectedCategoryId }) {
      val first = filteredCategories.firstOrNull()
      selectedCategoryId = first?.id ?: 0L
      if (!userTouchedIncludeToggle && first != null) {
        includeInTotals = !first.excludeFromTotals
      }
    }
  }

  val previewRial = parseUserAmountToRial(amountText, currencyUnit)
  val selectedCategory = categories.firstOrNull { it.id == selectedCategoryId }
  val currentDraft =
    TransactionDraft(
      amountRial = previewRial,
      type = type,
      categoryId = selectedCategoryId,
      note = note.trim(),
      epochDay = epochDay,
      createdAtMillis = createdAtMillis,
      bankName = bankName.trim().takeIf { it.isNotEmpty() },
      excludeOverride = resolveExcludeOverride(includeInTotals, selectedCategory),
    )

  var lastSavedDraft by remember { mutableStateOf(currentDraft) }

  // Without this, the next autosave would overwrite a note saved from a notification meanwhile
  LaunchedEffect(Unit) {
    outsideNotes.collect { note = mergeOutsideNote(it, note, lastSavedDraft.note) }
  }

  fun persistCurrentDraft(): Boolean {
    return onSave(
      initial?.transaction?.id ?: 0L,
      amountText,
      type,
      selectedCategoryId,
      note,
      epochDay,
      createdAtMillis,
      bankName.trim().takeIf { it.isNotEmpty() },
      smsHash,
      currentDraft.excludeOverride,
    )
  }

  LaunchedEffect(isEditing, currentDraft) {
    if (!isEditing) return@LaunchedEffect
    val delayMs = autoSaveDelayMillis(lastSavedDraft, currentDraft) ?: return@LaunchedEffect
    if (delayMs > 0L) delay(delayMs)
    if (persistCurrentDraft()) {
      lastSavedDraft = currentDraft
      savedTick += 1
      showSavedBadge = true
    }
  }

  LaunchedEffect(savedTick) {
    if (savedTick > 0) {
      delay(SAVED_BADGE_DURATION_MS)
      showSavedBadge = false
    }
  }

  val hasInvalidPendingEdit by
    rememberUpdatedState(isEditing && currentDraft != lastSavedDraft && !currentDraft.isValid)

  fun startOrStopVoice() {
    recording?.let {
      it.finish()
      return
    }
    voiceError = null
    recording =
      SpeechToText.start(
        context,
        object : VoiceNoteListener {
          override fun onPhaseChanged(phase: VoicePhase) {
            voicePhase = phase
          }

          override fun onTranscript(transcript: Transcript) {
            dictated = transcript
          }

          override fun onEnded(text: String, error: String?) {
            recording = null
            voicePhase = null
            dictated = Transcript()
            note = joinNote(note, text)
            voiceError = error
          }
        },
      )
  }

  val recordAudioLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        startOrStopVoice()
      } else {
        voiceError = "برای ضبط یادداشت صوتی، دسترسی میکروفون لازم است."
      }
    }

  DisposableEffect(Unit) {
    onDispose { recording?.cancel() }
  }

  fun saveAndClose() {
    recording?.let {
      closeAfterVoice = true
      it.finish()
      return
    }
    if (!isEditing) {
      if (persistCurrentDraft()) {
        onDismiss()
      } else {
        errorText = "لطفاً مبلغ معتبر وارد کنید"
      }
      return
    }
    if (currentDraft != lastSavedDraft) {
      if (currentDraft.isValid) {
        if (persistCurrentDraft()) {
          lastSavedDraft = currentDraft
        }
      } else {
        errorText = "لطفاً مبلغ معتبر وارد کنید"
        showInvalidAmountDialog = true
        return
      }
    }
    onDismiss()
  }

  val sheetState =
    rememberModalBottomSheetState(
      skipPartiallyExpanded = true,
      confirmValueChange = { targetValue ->
        if (targetValue == SheetValue.Hidden && hasInvalidPendingEdit) {
          errorText = "لطفاً مبلغ معتبر وارد کنید"
          showInvalidAmountDialog = true
          false
        } else {
          true
        }
      },
    )

  LaunchedEffect(closeAfterVoice, recording) {
    if (closeAfterVoice && recording == null) {
      closeAfterVoice = false
      // Stay open to show what went wrong, unless the sheet was already swiped away.
      if (voiceError == null || !sheetState.isVisible) saveAndClose()
    }
  }

  val jalaliDate = JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(epochDay))
  val todayEpochDay = LocalDate.now().toEpochDay()

  ModalBottomSheet(
    onDismissRequest = { if (isEditing) saveAndClose() else onDismiss() },
    sheetState = sheetState,
    containerColor = colors.groupedBackground,
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // Pinned iOS Modal Navigation Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isEditing) {
          Box(modifier = Modifier.widthIn(min = 76.dp), contentAlignment = Alignment.CenterStart) {
            when {
              !currentDraft.isValid -> {
                Text(
                  text = "مبلغ نامعتبر",
                  color = colors.systemRed,
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = FontWeight.Medium,
                )
              }
              else -> {
                androidx.compose.animation.AnimatedVisibility(
                  visible = showSavedBadge,
                  enter = fadeIn(),
                  exit = fadeOut(),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.CheckCircle,
                      contentDescription = null,
                      tint = colors.systemGreen,
                      modifier = Modifier.size(15.dp),
                    )
                    Text(
                      text = "ذخیره شد",
                      color = colors.systemGreen,
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.Medium,
                    )
                  }
                }
              }
            }
          }
        } else {
          TextButton(onClick = onDismiss) {
            Text(
              text = "انصراف",
              color = colors.systemBlue,
              style = MaterialTheme.typography.bodyLarge,
            )
          }
        }

        Text(
          text = if (isEditing) "ویرایش تراکنش" else "تراکنش جدید",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )

        if (isEditing) {
          Box(modifier = Modifier.widthIn(min = 76.dp), contentAlignment = Alignment.CenterEnd) {
            TextButton(onClick = { saveAndClose() }) {
              Text(
                text = "بستن",
                color = colors.systemBlue,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        } else {
          Spacer(modifier = Modifier.width(64.dp))
        }
      }

      AppleHairlineDivider()

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        AppleSegmentedControl(
          options = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
          selected = type,
          labelFor = { it.persianLabel },
          onSelect = { newType ->
            type = newType
            val nextCategories = categories.filter { it.type == newType }
            if (nextCategories.none { it.id == selectedCategoryId }) {
              val first = nextCategories.firstOrNull()
              selectedCategoryId = first?.id ?: 0L
              if (!userTouchedIncludeToggle && first != null) {
                includeInTotals = !first.excludeFromTotals
              }
            }
          },
        )

      // Grouped iOS Form Card
      AppleGroupedCard {
        // Amount Row
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
          Text(
            text = "مبلغ (${currencyUnit.label})",
            style = MaterialTheme.typography.labelSmall,
            color = if (errorText != null) colors.systemRed else colors.secondaryLabel,
          )
          Spacer(modifier = Modifier.height(6.dp))
          BasicTextField(
            value = amountText,
            onValueChange = { input ->
              val cleaned = normalizeDigits(input)
              if (cleaned.length <= 14) {
                amountText = cleaned
                errorText = null
              }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle =
              MaterialTheme.typography.headlineMedium.copy(
                color = colors.label,
                fontWeight = FontWeight.Bold,
              ),
            cursorBrush = SolidColor(colors.systemBlue),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
              if (amountText.isEmpty()) {
                Text(
                  text = "۰",
                  style = MaterialTheme.typography.headlineMedium,
                  color = colors.tertiaryLabel,
                )
              }
              inner()
            },
          )
          if (errorText != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = errorText!!,
              style = MaterialTheme.typography.bodySmall,
              color = colors.systemRed,
            )
          } else if (previewRial != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = formatAmount(previewRial, currencyUnit, includeUnit = true),
              style = MaterialTheme.typography.bodySmall,
              color = colors.systemBlue,
            )
          }
        }

        AppleHairlineDivider(insetStart = 16.dp)

        // Date Row
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "تاریخ",
              style = MaterialTheme.typography.labelSmall,
              color = colors.secondaryLabel,
            )
            Text(
              text = jalaliDate.formatFull(),
              style = MaterialTheme.typography.bodyLarge,
              color = colors.label,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (epochDay != todayEpochDay) {
              TextButton(onClick = { epochDay = todayEpochDay }) {
                Text("امروز", color = colors.systemBlue)
              }
            }
            IconButton(onClick = { epochDay -= 1L }) {
              Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "روز قبل",
                tint = colors.systemBlue,
              )
            }
            IconButton(onClick = { epochDay += 1L }) {
              Icon(
                Icons.Rounded.ChevronLeft,
                contentDescription = "روز بعد",
                tint = colors.systemBlue,
              )
            }
          }
        }

        AppleHairlineDivider(insetStart = 16.dp)

        // Time Row
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Schedule,
              contentDescription = null,
              tint = colors.systemBlue,
              modifier = Modifier.size(18.dp),
            )
            Column {
              Text(
                text = "ساعت تراکنش",
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryLabel,
              )
              Text(
                text = formatTime(createdAtMillis),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.label,
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { createdAtMillis -= 15L * 60_000L }) {
              Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "۱۵ دقیقه قبل",
                tint = colors.systemBlue,
              )
            }
            IconButton(onClick = { createdAtMillis += 15L * 60_000L }) {
              Icon(
                Icons.Rounded.ChevronLeft,
                contentDescription = "۱۵ دقیقه بعد",
                tint = colors.systemBlue,
              )
            }
          }
        }

        AppleHairlineDivider(insetStart = 16.dp)

        // Bank Name Row
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AccountBalance,
            contentDescription = null,
            tint = colors.systemBlue,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "بانک",
              style = MaterialTheme.typography.labelSmall,
              color = colors.secondaryLabel,
            )
            Spacer(modifier = Modifier.height(4.dp))
            BasicTextField(
              value = bankName,
              onValueChange = { bankName = it },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
              cursorBrush = SolidColor(colors.systemBlue),
              modifier = Modifier.fillMaxWidth(),
              decorationBox = { inner ->
                if (bankName.isEmpty()) {
                  Text(
                    text = "نام بانک (اختیاری)",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.tertiaryLabel,
                  )
                }
                inner()
              },
            )
          }
        }

        AppleHairlineDivider(insetStart = 16.dp)

        // Note Row
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "توضیحات",
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryLabel,
              )
              Spacer(modifier = Modifier.height(4.dp))
              val unsettledLength = dictated.unsettledLength
              val noteVisualTransformation =
                remember(unsettledLength, colors.label) {
                  if (unsettledLength == 0) {
                    VisualTransformation.None
                  } else {
                    VisualTransformation { input ->
                      val styled =
                        AnnotatedString.Builder(input.text).apply {
                          addStyle(
                            SpanStyle(color = colors.label.copy(alpha = 0.48f)),
                            (input.length - unsettledLength).coerceAtLeast(0),
                            input.length,
                          )
                        }
                      TransformedText(styled.toAnnotatedString(), OffsetMapping.Identity)
                    }
                  }
                }
              val shownNote = joinNote(note, dictated.text)
              BasicTextField(
                value = shownNote,
                onValueChange = { note = it },
                readOnly = recording != null,
                maxLines = 3,
                visualTransformation = noteVisualTransformation,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
                cursorBrush = SolidColor(colors.systemBlue),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                  if (shownNote.isEmpty()) {
                    Text(
                      text = "یادداشت اختیاری...",
                      style = MaterialTheme.typography.bodyLarge,
                      color = colors.tertiaryLabel,
                    )
                  }
                  inner()
                },
              )
            }
            val isActive = voicePhase != null
            val micTint = if (isActive) Color.White else colors.systemBlue
            val micBg =
              if (isActive) colors.systemRed else colors.systemBlue.copy(alpha = 0.14f)
            Box(
              modifier =
                Modifier.size(38.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(micBg)
                  .clickable {
                    if (SpeechToText.hasRecordAudioPermission(context)) {
                      startOrStopVoice()
                    } else {
                      recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                  },
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = if (isActive) Icons.Rounded.Stop else Icons.Rounded.Mic,
                contentDescription = if (isActive) "توقف ضبط" else "یادداشت صوتی آفلاین",
                tint = micTint,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          val statusMsg =
            when (voicePhase) {
              VoicePhase.PREPARING -> "در حال آماده‌سازی مدل صوتی آفلاین..."
              VoicePhase.LISTENING -> "در حال گوش دادن... صحبت کنید و برای توقف بزنید"
              VoicePhase.FINISHING -> "در حال نهایی‌سازی متن..."
              null -> voiceError
            }
          if (!statusMsg.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = statusMsg,
              style = MaterialTheme.typography.bodySmall,
              color =
                if (voiceError != null && voicePhase == null) colors.systemRed
                else colors.systemBlue,
            )
          }
        }
      }

      // Categories Picker Card
      Column {
        AppleSectionHeader(title = "دسته‌بندی")
        AppleGroupedCard {
          FlowRow(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            for (category in filteredCategories) {
              val selected = category.id == selectedCategoryId
              val tint = Color(category.colorHex)
              Row(
                modifier =
                  Modifier.clip(RoundedCornerShape(10.dp))
                    .background(
                      if (selected) tint.copy(alpha = 0.16f) else colors.secondaryFill
                    )
                    .border(
                      width = if (selected) 1.5.dp else 0.dp,
                      color = if (selected) tint else Color.Transparent,
                      shape = RoundedCornerShape(10.dp),
                    )
                    .clickable {
                      selectedCategoryId = category.id
                      if (!userTouchedIncludeToggle) {
                        includeInTotals = !category.excludeFromTotals
                      }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = categoryIconFor(category.iconKey),
                  contentDescription = null,
                  tint = tint,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = category.name,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                  color = colors.label,
                )
              }
            }
          }
        }
      }

      // Include in Totals & Reports Toggle
      AppleGroupedCard {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "محاسبه در جمع و گزارش‌ها",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.label,
            )
            Text(
              text =
                if (includeInTotals) {
                  "در جمع درآمد/هزینه و نمودارها لحاظ می‌شود"
                } else {
                  "فقط ثبت می‌شود و در جمع و گزارش‌ها حساب نمی‌شود"
                },
              style = MaterialTheme.typography.bodySmall,
              color = colors.secondaryLabel,
            )
          }
          Switch(
            checked = includeInTotals,
            onCheckedChange = {
              includeInTotals = it
              userTouchedIncludeToggle = true
            },
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.systemGreen,
              ),
          )
        }
      }

      if (initial != null) {
        AppleGroupedCard {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onDelete(initial.transaction) }
                .padding(vertical = 15.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "حذف تراکنش",
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              color = colors.systemRed,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      }

      if (!isEditing) {
        AppleHairlineDivider()
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
          Surface(
            onClick = { saveAndClose() },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = colors.systemBlue,
            contentColor = Color.White,
          ) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "ذخیره تراکنش",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }
  }

  if (showInvalidAmountDialog) {
    AlertDialog(
      onDismissRequest = { showInvalidAmountDialog = false },
      title = {
        Text(
          text = "مبلغ نامعتبر",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
      },
      text = {
        Text(
          text = "مبلغ وارد شده معتبر نیست. اگر پنجره را ببندید، مقدار قبلی تراکنش حفظ می‌شود.",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        TextButton(onClick = { showInvalidAmountDialog = false }) {
          Text(
            text = "ادامه ویرایش",
            color = colors.systemBlue,
            fontWeight = FontWeight.SemiBold,
          )
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            showInvalidAmountDialog = false
            onDismiss()
          }
        ) {
          Text(
            text = "بستن بدون تغییر",
            color = colors.systemRed,
          )
        }
      },
    )
  }
}
