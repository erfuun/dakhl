package com.hesab.app.sms

import android.content.Context

object SmsSenderPrefs {
  private const val PREFS_NAME = "hesab_auto_track"
  private const val KEY_FILTER_MODE = "sender_filter_mode"
  private const val KEY_BLOCKED_SENDERS = "blocked_senders"
  private const val KEY_ALLOWED_SENDERS = "allowed_senders"

  private fun prefs(context: Context) =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun getFilterMode(context: Context): SenderFilterMode {
    val raw = prefs(context).getString(KEY_FILTER_MODE, SenderFilterMode.BLOCKLIST.name)
    return SenderFilterMode.entries.firstOrNull { it.name == raw } ?: SenderFilterMode.BLOCKLIST
  }

  fun setFilterMode(context: Context, mode: SenderFilterMode) {
    prefs(context).edit().putString(KEY_FILTER_MODE, mode.name).apply()
  }

  fun getBlockedSenders(context: Context): Set<String> =
    prefs(context).getStringSet(KEY_BLOCKED_SENDERS, emptySet())?.toSet() ?: emptySet()

  fun getAllowedSenders(context: Context): Set<String> =
    prefs(context).getStringSet(KEY_ALLOWED_SENDERS, emptySet())?.toSet() ?: emptySet()

  fun addBlockedSender(context: Context, sender: String): Boolean {
    val normalized = SmsSenderFilter.normalizeSender(sender)
    if (normalized.isEmpty()) return false
    val updated = getBlockedSenders(context) + normalized
    val updatedAllowed = getAllowedSenders(context) - normalized
    prefs(context)
      .edit()
      .putStringSet(KEY_BLOCKED_SENDERS, updated)
      .putStringSet(KEY_ALLOWED_SENDERS, updatedAllowed)
      .apply()
    return true
  }

  fun removeBlockedSender(context: Context, sender: String) {
    val normalized = SmsSenderFilter.normalizeSender(sender)
    val updated = getBlockedSenders(context) - normalized
    prefs(context).edit().putStringSet(KEY_BLOCKED_SENDERS, updated).apply()
  }

  fun addAllowedSender(context: Context, sender: String): Boolean {
    val normalized = SmsSenderFilter.normalizeSender(sender)
    if (normalized.isEmpty()) return false
    val updated = getAllowedSenders(context) + normalized
    val updatedBlocked = getBlockedSenders(context) - normalized
    prefs(context)
      .edit()
      .putStringSet(KEY_ALLOWED_SENDERS, updated)
      .putStringSet(KEY_BLOCKED_SENDERS, updatedBlocked)
      .apply()
    return true
  }

  fun removeAllowedSender(context: Context, sender: String) {
    val normalized = SmsSenderFilter.normalizeSender(sender)
    val updated = getAllowedSenders(context) - normalized
    prefs(context).edit().putStringSet(KEY_ALLOWED_SENDERS, updated).apply()
  }

  fun shouldProcessSender(context: Context, sender: String): Boolean =
    accessOf(context, sender) == SenderAccess.ALLOWED

  fun accessOf(context: Context, sender: String): SenderAccess =
    SmsSenderFilter.accessOf(
      sender = sender,
      mode = getFilterMode(context),
      blockedSenders = getBlockedSenders(context),
      allowedSenders = getAllowedSenders(context),
    )

  fun originOf(context: Context, sender: String): MessageOrigin =
    if (SmsSenderFilter.isApproved(sender, getBlockedSenders(context), getAllowedSenders(context))) {
      MessageOrigin.APPROVED_SENDER
    } else {
      MessageOrigin.UNVERIFIED
    }
}
