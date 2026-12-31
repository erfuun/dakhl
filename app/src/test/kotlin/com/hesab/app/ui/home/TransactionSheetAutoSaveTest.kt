package com.hesab.app.ui.home

import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionSheetAutoSaveTest {
  private val baseDraft =
    TransactionDraft(
      amountRial = 500_000L,
      type = TransactionType.EXPENSE,
      categoryId = 2L,
      note = "ناهار",
      epochDay = 20_000L,
      createdAtMillis = 1_700_000_000_000L,
      bankName = "ملت",
      excludeOverride = null,
    )

  @Test
  fun skipsAutoSaveWhenUnchanged() {
    assertNull(autoSaveDelayMillis(baseDraft, baseDraft.copy()))
  }

  @Test
  fun skipsAutoSaveWhenInvalid() {
    val emptyAmount = baseDraft.copy(amountRial = null)
    val missingCategory = baseDraft.copy(categoryId = 0L)
    assertFalse(emptyAmount.isValid)
    assertFalse(missingCategory.isValid)
    assertNull(autoSaveDelayMillis(baseDraft, emptyAmount))
    assertNull(autoSaveDelayMillis(baseDraft, missingCategory))
  }

  @Test
  fun debouncesTextOnlyEdits() {
    assertEquals(
      TEXT_AUTOSAVE_DEBOUNCE_MS,
      autoSaveDelayMillis(baseDraft, baseDraft.copy(amountRial = 750_000L)),
    )
    assertEquals(
      TEXT_AUTOSAVE_DEBOUNCE_MS,
      autoSaveDelayMillis(baseDraft, baseDraft.copy(note = "شام")),
    )
    assertEquals(
      TEXT_AUTOSAVE_DEBOUNCE_MS,
      autoSaveDelayMillis(baseDraft, baseDraft.copy(bankName = "سامان")),
    )
  }

  @Test
  fun savesTapDrivenEditsImmediately() {
    assertEquals(0L, autoSaveDelayMillis(baseDraft, baseDraft.copy(categoryId = 5L)))
    assertEquals(0L, autoSaveDelayMillis(baseDraft, baseDraft.copy(type = TransactionType.INCOME)))
    assertEquals(0L, autoSaveDelayMillis(baseDraft, baseDraft.copy(epochDay = 20_001L)))
    assertEquals(
      0L,
      autoSaveDelayMillis(baseDraft, baseDraft.copy(createdAtMillis = 1_700_000_900_000L)),
    )
    assertEquals(0L, autoSaveDelayMillis(baseDraft, baseDraft.copy(excludeOverride = true)))
  }

  @Test
  fun resolvesExcludeOverrideAgainstCategoryDefault() {
    val regularCategory =
      CategoryEntity(
        id = 1L,
        name = "خوراک",
        type = TransactionType.EXPENSE,
        iconKey = "restaurant",
        colorHex = 0xFF000000L,
        excludeFromTotals = false,
      )
    val liquidityCategory =
      CategoryEntity(
        id = 2L,
        name = "مدیریت نقدینگی",
        type = TransactionType.EXPENSE,
        iconKey = "swap_horiz",
        colorHex = 0xFF000000L,
        excludeFromTotals = true,
      )

    assertNull(resolveExcludeOverride(includeInTotals = true, category = regularCategory))
    assertEquals(true, resolveExcludeOverride(includeInTotals = false, category = regularCategory))
    assertNull(resolveExcludeOverride(includeInTotals = false, category = liquidityCategory))
    assertEquals(false, resolveExcludeOverride(includeInTotals = true, category = liquidityCategory))
    assertTrue(baseDraft.isValid)
  }

  @Test
  fun takesOverOutsideNoteWithoutLosingUnsavedText() {
    assertEquals("قهوه", mergeOutsideNote(outside = "قهوه", typed = "ناهار ", lastSaved = "ناهار"))
    assertEquals("قهوه", mergeOutsideNote(outside = "قهوه", typed = " ", lastSaved = "ناهار"))
    assertEquals(
      "قهوه ناهار با علی",
      mergeOutsideNote(outside = "قهوه", typed = "ناهار با علی", lastSaved = "ناهار"),
    )
  }
}
