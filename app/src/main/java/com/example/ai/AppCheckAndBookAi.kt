package com.example.ai

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream

private const val APP_CHECK_TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(APP_CHECK_TAG, "App Check debug secret configured.")
            } else {
                Log.w(APP_CHECK_TAG, "No debug token found in Intent extra.")
            }
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(APP_CHECK_TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(APP_CHECK_TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(APP_CHECK_TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(APP_CHECK_TAG, "recaptcha_site_key string resource not found.")
            }
        }
    } catch (e: Exception) {
        Log.e(APP_CHECK_TAG, "Failed to initialize Firebase App Check", e)
    }
}

data class ExtractedBookInfo(
    val title: String = "",
    val author: String = "",
    val publisher: String = "",
    val priceUzs: Long? = null
)

object BookImageUtils {
    fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            if (origW <= 0 || origH <= 0) return null

            var inSample = 1
            while ((origW / inSample) > maxDim * 2 || (origH / inSample) > maxDim * 2) {
                inSample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val ratio = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height)
            if (ratio < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled != decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } catch (e: Exception) {
            Log.e("BookImageUtils", "Failed to decode bitmap", e)
            null
        }
    }

    fun compressJpegBytes(context: Context, uri: Uri, maxDim: Int = 1280, quality: Int = 82): ByteArray? {
        val bmp = decodeScaledBitmap(context, uri, maxDim = maxDim) ?: return null
        return try {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    fun bytesToFirestoreDataUri(
        rawBytes: ByteArray,
        maxDim: Int = 720,
        maxRawBytes: Int = 110_000
    ): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val decoded = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            var inSample = 1
            while ((bounds.outWidth / inSample) > maxDim * 2 || (bounds.outHeight / inSample) > maxDim * 2) {
                inSample *= 2
            }
            BitmapFactory.decodeByteArray(
                rawBytes,
                0,
                rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = inSample }
            )
        } else {
            null
        }

        if (decoded == null) {
            val b64 = Base64.encodeToString(rawBytes.copyOf(minOf(rawBytes.size, maxRawBytes)), Base64.NO_WRAP)
            return "data:image/jpeg;base64,$b64"
        }

        var working: Bitmap = decoded
        try {
            val ratio = minOf(maxDim.toFloat() / working.width, maxDim.toFloat() / working.height)
            if (ratio < 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    working,
                    (working.width * ratio).toInt().coerceAtLeast(1),
                    (working.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled != working) {
                    working.recycle()
                    working = scaled
                }
            }

            var bestBytes: ByteArray? = null
            val qualities = intArrayOf(82, 70, 58, 46, 36)
            for (q in qualities) {
                val out = ByteArrayOutputStream()
                working.compress(Bitmap.CompressFormat.JPEG, q, out)
                val attempt = out.toByteArray()
                bestBytes = attempt
                if (attempt.size <= maxRawBytes) break
            }

            if ((bestBytes?.size ?: Int.MAX_VALUE) > maxRawBytes && (working.width > 420 || working.height > 420)) {
                val shrinkRatio = minOf(420f / working.width, 420f / working.height)
                val smaller = Bitmap.createScaledBitmap(
                    working,
                    (working.width * shrinkRatio).toInt().coerceAtLeast(1),
                    (working.height * shrinkRatio).toInt().coerceAtLeast(1),
                    true
                )
                if (smaller != working) {
                    working.recycle()
                    working = smaller
                }
                val out = ByteArrayOutputStream()
                working.compress(Bitmap.CompressFormat.JPEG, 52, out)
                bestBytes = out.toByteArray()
            }

            val finalBytes = bestBytes ?: rawBytes
            val encoded = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
            return "data:image/jpeg;base64,$encoded"
        } finally {
            working.recycle()
        }
    }

    fun decodeImageModel(urlOrDataUri: String?): Any? {
        if (urlOrDataUri.isNullOrBlank()) return null
        val trimmed = urlOrDataUri.trim()
        if (trimmed.startsWith("data:image", ignoreCase = true)) {
            val commaIdx = trimmed.indexOf(',')
            if (commaIdx <= 0 || commaIdx >= trimmed.lastIndex) return null
            val payload = trimmed.substring(commaIdx + 1)
            return try {
                Base64.decode(payload, Base64.DEFAULT)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
        return trimmed
    }
}

class BookCoverAiAnalyzer {
    private val bookSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Book title printed on the cover or price tag"),
            "author" to Schema.string(description = "Author name if visible on the cover, otherwise empty string"),
            "publisher" to Schema.string(description = "Publisher / Nashriyot name if visible, otherwise empty string"),
            "priceUzs" to Schema.integer(description = "Price in UZS (som) if a price sticker is visible, otherwise 0", nullable = true)
        ),
        optionalProperties = listOf("author", "publisher", "priceUzs")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = bookSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun extractBookInfo(bitmap: Bitmap): Result<ExtractedBookInfo> {
        return try {
            val prompt = content {
                image(bitmap)
                text(
                    "Ushbu kitob muqovasi (yoki narx yorligʻi) rasmidan kitob nomi, muallifi, nashriyoti (publisher) va agar narx stikerida koʻrinsa soʻmdagi narxini (priceUzs) aniq ajratib JSON koʻrinishida qaytaring. Koʻrinmagan maydonlarni boʻsh satr yoki 0 qoldiring."
                )
            }
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI model boʻsh javob qaytardi"))
            }
            val json = JSONObject(jsonString)
            val title = json.optString("title", "").trim()
            val author = json.optString("author", "").trim()
            val publisher = json.optString("publisher", "").trim()
            val rawPrice = json.optLong("priceUzs", 0L)
            Result.success(
                ExtractedBookInfo(
                    title = title,
                    author = author,
                    publisher = publisher,
                    priceUzs = rawPrice.takeIf { it >= 1000L }
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI book extraction timed out", e)
            Result.failure(IllegalStateException("AI tahlili vaqti tugadi. Qaytadan urinib koʻring."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI book extraction failed", e)
            Result.failure(e)
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private companion object {
        const val TAG = "BookCoverAi"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
