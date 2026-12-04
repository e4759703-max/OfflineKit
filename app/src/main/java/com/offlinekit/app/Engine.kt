package com.offlinekit.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

object Engine {
    lateinit var ctx: Context
    var tts: TextToSpeech? = null
    var ttsReady by mutableStateOf(false)
    private var player: MediaPlayer? = null

    fun init(c: Context) {
        ctx = c
        copyBundled()
        tts = TextToSpeech(ctx) { ttsReady = it == TextToSpeech.SUCCESS }
    }

    // ---------- network ----------
    fun online(): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.activeNetwork ?: return false
        val c = cm.getNetworkCapabilities(n) ?: return false
        return c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun http(url: String, post: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20000; c.readTimeout = 60000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        if (post != null) {
            c.doOutput = true; c.requestMethod = "POST"
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(post.toByteArray()) }
        }
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    // ---------- OCR ----------
    val tessDir: File get() = File(ctx.filesDir, "tessdata").apply { mkdirs() }
    fun hasOcr(code: String) = File(tessDir, "$code.traineddata").exists()

    private fun copyBundled() {
        try {
            ctx.assets.list("tessdata")?.forEach { n ->
                val f = File(tessDir, n)
                if (!f.exists()) ctx.assets.open("tessdata/$n").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
        } catch (_: Exception) {}
    }

    suspend fun downloadOcr(code: String, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val tmp = File(tessDir, "$code.part")
        val c = URL("https://github.com/tesseract-ocr/tessdata_fast/raw/main/$code.traineddata")
            .openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true; c.connectTimeout = 20000; c.readTimeout = 60000
        val total = c.contentLengthLong.coerceAtLeast(1)
        c.inputStream.use { i ->
            tmp.outputStream().use { o ->
                val buf = ByteArray(32 * 1024); var done = 0L
                while (true) {
                    val r = i.read(buf); if (r < 0) break
                    o.write(buf, 0, r); done += r
                    onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        tmp.renameTo(File(tessDir, "$code.traineddata"))
    }

    fun deleteOcr(code: String) { File(tessDir, "$code.traineddata").delete() }

    fun loadBitmap(uri: Uri): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        val s = maxOf(1, maxOf(o.outWidth, o.outHeight) / 2500)
        val o2 = BitmapFactory.Options().apply { inSampleSize = s }
        return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
    }

    suspend fun ocr(b: Bitmap, l: Lang, mode: Int): Pair<String, String> = withContext(Dispatchers.Default) {
        val have = hasOcr(l.tess)
        val on = online()
        val offline = when (mode) { 1 -> true; 2 -> false; else -> have || !on }
        if (offline) {
            if (!have) error("نموذج اللغة غير محمّل ولا يوجد إنترنت")
            Pair(ocrOffline(b, l), "تم المسح أوفلاين")
        } else {
            if (!on) error("لا يوجد إنترنت")
            Pair(ocrOnline(b), "تم المسح أونلاين")
        }
    }

    private fun ocrOffline(b: Bitmap, l: Lang): String {
        val langs = if (l.tess != "eng" && hasOcr("eng")) "${l.tess}+eng" else l.tess
        val api = TessBaseAPI()
        try {
            if (!api.init(ctx.filesDir.absolutePath, langs)) error("تعذر تحميل نموذج OCR")
            api.setImage(b)
            return (api.utF8Text ?: "").trim()
        } finally { api.recycle() }
    }

    private fun ocrOnline(b: Bitmap): String {
        val scale = 1600f / maxOf(b.width, b.height)
        val bm = if (scale < 1f) Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true) else b
        var q = 80
        var bytes: ByteArray
        do {
            val bo = ByteArrayOutputStream(); bm.compress(Bitmap.CompressFormat.JPEG, q, bo)
            bytes = bo.toByteArray(); q -= 10
        } while (bytes.size > 950_000 && q > 20)
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val body = "apikey=helloworld&language=auto&OCREngine=2&base64Image=" +
            URLEncoder.encode("data:image/jpeg;base64,$b64", "UTF-8")
        val j = JSONObject(http("https://api.ocr.space/parse/image", body))
        if (j.optBoolean("IsErroredOnProcessing")) error(j.optJSONArray("ErrorMessage")?.optString(0) ?: "فشل OCR")
        val r = j.getJSONArray("ParsedResults")
        return (0 until r.length()).joinToString("\n") { r.getJSONObject(it).optString("ParsedText") }.trim()
    }

    // ---------- Translation ----------
    fun mlOk(l: Lang) = TranslateLanguage.fromLanguageTag(l.ml) != null
    private val mgr get() = RemoteModelManager.getInstance()
    private fun model(code: String) = TranslateRemoteModel.Builder(code).build()

    suspend fun modelOn(l: Lang): Boolean = try {
        mgr.isModelDownloaded(model(TranslateLanguage.fromLanguageTag(l.ml)!!)).await()
    } catch (_: Exception) { false }

    suspend fun downloadModel(l: Lang) {
        for (code in listOf(TranslateLanguage.fromLanguageTag(l.ml)!!, TranslateLanguage.ENGLISH).distinct())
            mgr.download(model(code), DownloadConditions.Builder().build()).await()
    }

    suspend fun deleteModel(l: Lang) { mgr.deleteDownloadedModel(model(TranslateLanguage.fromLanguageTag(l.ml)!!)).await() }

    suspend fun translate(text: String, src: Lang?, tgt: Lang, mode: Int): Pair<String, String> = withContext(Dispatchers.IO) {
        val en = Lang("eng", "en")
        val canOff = src != null && mlOk(src) && mlOk(tgt) && modelOn(src) && modelOn(tgt) &&
            (src.ml == "en" || tgt.ml == "en" || modelOn(en))
        val on = online()
        val offline = when (mode) { 1 -> true; 2 -> false; else -> canOff || !on }
        if (offline) {
            if (!canOff) error("نماذج الترجمة غير محمّلة (حمّل اللغتين) أو اختر لغة مصدر")
            val t = Translation.getClient(
                TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.fromLanguageTag(src!!.ml)!!)
                    .setTargetLanguage(TranslateLanguage.fromLanguageTag(tgt.ml)!!).build()
            )
            try { Pair(t.translate(text).await(), "ترجمة أوفلاين") } finally { t.close() }
        } else {
            if (!on) error("لا يوجد إنترنت")
            Pair(translateOnline(text, src?.tag ?: "auto", tgt.tag), "ترجمة أونلاين")
        }
    }

    private fun translateOnline(text: String, sl: String, tl: String): String {
        val sb = StringBuilder()
        for (chunk in text.chunked(1500)) {
            val u = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$tl&dt=t&q=" +
                URLEncoder.encode(chunk, "UTF-8")
            val a = JSONArray(http(u)).getJSONArray(0)
            for (i in 0 until a.length()) sb.append(a.getJSONArray(i).optString(0))
        }
        return sb.toString()
    }

    // ---------- Voice ----------
    fun offlineVoice(l: Lang): Boolean {
        val lang = Locale.forLanguageTag(l.tag).language
        return try { tts?.voices?.any { it.locale.language == lang && !it.isNetworkConnectionRequired } == true } catch (_: Exception) { false }
    }

    fun stop() { tts?.stop(); player?.release(); player = null }

    fun speak(text: String, l: Lang, mode: Int): String {
        stop()
        val t = tts
        val r = t?.setLanguage(Locale.forLanguageTag(l.tag)) ?: TextToSpeech.LANG_NOT_SUPPORTED
        val missing = r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED
        val off = offlineVoice(l)
        val useLocal = when (mode) { 1 -> true; 2 -> false; else -> !missing && (off || !online()) }
        if (useLocal) {
            if (missing) return "صوت هذه اللغة غير مثبت. ثبّت بيانات الصوت"
            t!!.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u")
            return "نطق أوفلاين من محرك الجهاز"
        }
        if (!online()) return "لا يوجد إنترنت"
        val chunks = text.chunked(180)
        playChunks(chunks, 0, l.ml)
        return "نطق أونلاين"
    }

    private fun playChunks(chunks: List<String>, i: Int, tl: String) {
        if (i >= chunks.size) return
        Thread {
            try {
                val url = "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=$tl&q=" +
                    URLEncoder.encode(chunks[i], "UTF-8")
                val f = File(ctx.cacheDir, "tts$i.mp3")
                val c = URL(url).openConnection() as HttpURLConnection
                c.setRequestProperty("User-Agent", "Mozilla/5.0")
                c.inputStream.use { inp -> f.outputStream().use { inp.copyTo(it) } }
                val mp = MediaPlayer()
                mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                mp.setDataSource(f.absolutePath); mp.prepare()
                mp.setOnCompletionListener { it.release(); playChunks(chunks, i + 1, tl) }
                player = mp; mp.start()
            } catch (_: Exception) {}
        }.start()
    }
}
