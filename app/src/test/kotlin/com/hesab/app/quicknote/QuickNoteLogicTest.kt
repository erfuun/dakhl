package com.hesab.app.quicknote

import com.hesab.app.data.InMemoryHesabDao
import com.hesab.app.data.NoteChange
import com.hesab.app.data.RoomHesabRepository
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.ParsedBankSms
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuickNoteLogicTest {
  private val dao = InMemoryHesabDao()
  private val repo = RoomHesabRepository(dao)

  private val parsed =
    ParsedBankSms(
      amountRial = 1_250_000L,
      type = TransactionType.EXPENSE,
      suggestedCategoryName = "خرید",
      note = "بلوبانک • پیامک خودکار",
      epochDay = 20_817L,
      smsHash = "quick-note-hash",
      bankName = "بلوبانک",
      timestampMillis = 1_798_600_000_000L,
    )

  @Test
  fun returnsCapturedTransactionOnlyOnce() = runTest {
    val saved = repo.saveParsedSmsTransactionAndGetEntity(parsed)
    assertEquals(dao.allTransactions().single(), saved)
    assertNull(repo.saveParsedSmsTransactionAndGetEntity(parsed))
  }

  @Test
  fun loadsTransactionByIdRegardlessOfMonth() = runTest {
    val saved = repo.saveParsedSmsTransactionAndGetEntity(parsed)!!
    val loaded = repo.getTransactionWithCategory(saved.id)
    assertEquals(saved, loaded?.transaction)
    assertEquals(saved.categoryId, loaded?.category?.id)
    assertNull(repo.getTransactionWithCategory(saved.id + 1))
  }

  @Test
  fun savesNoteButRejectsBlankOnes() = runTest {
    val id = repo.saveParsedSmsTransactionAndGetEntity(parsed)!!.id
    assertFalse(repo.updateTransactionNote(id, "   "))
    assertEquals(parsed.note, dao.getTransactionById(id)?.note)
    assertTrue(repo.updateTransactionNote(id, " قهوه و شیرینی "))
    assertEquals("قهوه و شیرینی", dao.getTransactionById(id)?.note)
    assertFalse(repo.updateTransactionNote(id + 1, "قهوه"))
  }

  @Test
  fun tellsAnOpenSheetAboutSavedNotes() = runTest {
    val id = repo.saveParsedSmsTransactionAndGetEntity(parsed)!!.id
    val changes = mutableListOf<NoteChange>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repo.noteChanges.collect { changes += it }
    }
    repo.updateTransactionNote(id, " ")
    repo.updateTransactionNote(id, " قهوه ")
    assertEquals(listOf(NoteChange(id, "قهوه")), changes)
  }
}
