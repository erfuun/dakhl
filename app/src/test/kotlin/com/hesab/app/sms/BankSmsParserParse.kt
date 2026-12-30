package com.hesab.app.sms

import java.time.ZoneId

/** Returns the transaction in a message only if nothing about it is doubtful. */
internal fun BankSmsParser.parse(
  sender: String,
  body: String,
  timestampMillis: Long,
  zoneId: ZoneId = ZoneId.systemDefault(),
  origin: MessageOrigin = MessageOrigin.UNVERIFIED,
): ParsedBankSms? =
  (read(sender, body, timestampMillis, zoneId, origin) as? BankMessageReading.Transaction)?.parsed
