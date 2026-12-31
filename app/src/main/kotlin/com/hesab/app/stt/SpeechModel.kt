package com.hesab.app.stt

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * The bundled Persian and English model, kept in memory once loaded. Only [isLoaded] may be used outside
 * the recognition thread.
 */
internal object SpeechModel {
  private const val LANGUAGE = "fa"

  private const val EXPENSE_WORDS =
    "قهوه، کافه، اسنپ، اسنپ‌فود، دیجی‌کالا، سوپرمارکت، تاکسی، ناهار، شام، صبحانه، اینترنت، داروخانه، بنزین، نان، میوه، خرید، بلوبانک، ویپاد، قبض، اجاره"
  private const val EXPENSE_WORDS_SCORE = 1.2f

  @Volatile private var models = 0L

  val isLoaded: Boolean
    get() = models != 0L

  private val cores: List<Int> by lazy { fastCores(readCoreCapacities()) }

  private val coreMask: Long
    get() = cores.fold(0L) { mask, core -> mask or (1L shl core) }

  fun load(context: Context) {
    // Every time, because Android can move the thread to other cores while the app is in the background.
    if (cores.isNotEmpty() && !SpeechLibrary.useCores(coreMask)) {
      Log.w("DakhlSpeech", "Could not move recognition to cores $cores")
    }
    if (isLoaded) return
    // Cores that are all alike leave half for the screen and the microphone.
    val threads =
      if (cores.isNotEmpty()) cores.size
      else (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
    try {
      models =
        SpeechLibrary.loadModels(
          speechModel = unpack(context, "en-fa.tzf").path,
          vadModel = unpack(context, "silero_vad.onnx").path,
          threads = threads,
        )
    } catch (e: IllegalStateException) {
      throw SpeechException("خطا در بارگذاری مدل صوتی آفلاین.", e)
    } catch (e: IOException) {
      throw SpeechException("خطا در بارگذاری مدل صوتی آفلاین.", e)
    }
  }

  fun openDecoder(context: Context): SpeechDecoder {
    load(context)
    val session =
      try {
        SpeechLibrary.openSession(models, LANGUAGE, EXPENSE_WORDS, EXPENSE_WORDS_SCORE)
      } catch (e: IllegalStateException) {
        throw SpeechException("خطا در شروع جلسه تشخیص گفتار.", e)
      }
    return TinyAsrDecoder(session)
  }

  /** Copies a model out of the APK, because the library reads models from files. */
  private fun unpack(context: Context, name: String): File {
    val file = File(context.filesDir, "tinyasr/$name")
    if (file.exists()) return file
    file.parentFile?.mkdirs()
    // Renamed only when complete, so a file with the final name is never half written.
    val unfinished = File(file.path + ".tmp")
    val stream =
      runCatching { GZIPInputStream(context.assets.open("tinyasr/$name.gz")) }
        .getOrElse { context.assets.open("tinyasr/$name") }
    stream.use { asset -> unfinished.outputStream().use(asset::copyTo) }
    if (!unfinished.renameTo(file)) throw IOException("Could not rename $unfinished")
    return file
  }
}

private class TinyAsrDecoder(private val session: Long) : SpeechDecoder {
  override fun feed(samples: ShortArray): String =
    SpeechLibrary.feed(session, FloatArray(samples.size) { samples[it] / 32_768f }).decodeToString()

  override fun finish(): String = SpeechLibrary.finish(session).decodeToString()

  override fun close() = SpeechLibrary.closeSession(session)
}

/**
 * The cores to recognize on, given each core's capacity: all except the slowest kind, because every step
 * waits for its slowest thread. Empty if the cores don't differ.
 */
internal fun fastCores(capacities: List<Int>): List<Int> {
  val slowest = capacities.minOrNull() ?: return emptyList()
  return capacities.indices.filter { capacities[it] > slowest }
}

/** Relative speed of each core as the kernel reports it. Empty if it doesn't. */
private fun readCoreCapacities(): List<Int> =
  generateSequence(0) { it + 1 }
    .map { core ->
      runCatching { File("/sys/devices/system/cpu/cpu$core/cpu_capacity").readText().trim().toInt() }
        .getOrNull()
    }
    .takeWhile { it != null }
    .filterNotNull()
    .toList()
