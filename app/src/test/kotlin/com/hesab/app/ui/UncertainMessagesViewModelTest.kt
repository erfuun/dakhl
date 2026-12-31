package com.hesab.app.ui

import com.hesab.app.data.InMemoryHesabDao
import com.hesab.app.data.RoomHesabRepository
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.BankMessageReading
import com.hesab.app.sms.BankSmsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UncertainMessagesViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val dao = InMemoryHesabDao()
  private val repo = RoomHesabRepository(dao)

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  private suspend fun ask(body: String, at: Long) {
    val reading = BankSmsParser.read("+98500012345", body, at) as BankMessageReading.Unsure
    assertTrue(repo.addUncertainMessage("+98500012345", body, reading))
  }

  @Test
  fun recordsInTomanWithoutLosingTheLastRial() =
    runTest(dispatcher) {
      val viewModel = HesabViewModel(repo)
      ask("برداشت: 410,005 ریال", 1_798_140_000_000L)
      val question = repo.getPendingUncertainMessages().single()

      assertFalse(viewModel.recordUncertainMessage(question, "", TransactionType.EXPENSE, true))
      advanceUntilIdle()
      assertEquals(1, repo.getPendingUncertainMessages().size)

      assertTrue(viewModel.recordUncertainMessage(question, "41000", TransactionType.EXPENSE, false))
      advanceUntilIdle()
      assertEquals(410_005L, dao.allTransactions().single().amountRial)
      assertTrue(repo.getPendingUncertainMessages().isEmpty())
    }

  @Test
  fun recordsOtherMessagesOnlyIfTheSenderIsTrusted() =
    runTest(dispatcher) {
      val viewModel = HesabViewModel(repo)
      for (i in 1L..3L) ask("برداشت: ${i}10,000 ریال", 1_798_140_000_000L + i * 60_000L)
      fun answer(trust: Boolean) = runCatching {
        val next = dao.uncertainMessages.value.first { it.body.isNotEmpty() }
        val toman = (next.amountRial / 10).toString()
        viewModel.recordUncertainMessage(next, toman, TransactionType.EXPENSE, trust)
      }

      assertTrue(answer(trust = false).getOrThrow())
      advanceUntilIdle()
      assertEquals(1, dao.allTransactions().size)
      assertTrue(answer(trust = true).getOrThrow())
      advanceUntilIdle()
      assertEquals(3, dao.allTransactions().size)
    }
}
