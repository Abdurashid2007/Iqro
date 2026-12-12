package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.InputStream
import kotlin.math.abs

object CsvCatalogLoader {
    private const val TAG = "CsvCatalogLoader"
    private const val ASSET_FILE = "kitoblar.csv"

    fun loadBundledCatalog(context: Context): List<Book> {
        return try {
            context.assets.open(ASSET_FILE).use { stream ->
                parseCsvStream(stream)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load bundled kitoblar.csv", e)
            emptyList()
        }
    }

    fun loadFromUri(context: Context, uri: Uri): List<Book> {
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            parseCsvStream(stream)
        } ?: emptyList()
    }

    fun parseCsvStream(inputStream: InputStream): List<Book> {
        val rawText = inputStream.bufferedReader(Charsets.UTF_8).readText()
            .removePrefix("\uFEFF")
        if (rawText.isBlank()) return emptyList()

        val rows = parseRfc4180Csv(rawText)
        if (rows.isEmpty()) return emptyList()

        val header = rows.first().map { it.trim().lowercase().removePrefix("\uFEFF") }
        val hasHeader = header.contains("nomi") || header.contains("title") || header.contains("narx")
        val dataRows = if (hasHeader) rows.drop(1) else rows

        val idIdx = header.indexOfFirst { it == "id" }.takeIf { hasHeader && it >= 0 } ?: 0
        val titleIdx = header.indexOfFirst { it == "nomi" || it == "title" }.takeIf { hasHeader && it >= 0 } ?: 1
        val authorIdx = header.indexOfFirst { it == "muallif" || it == "author" }.takeIf { hasHeader && it >= 0 } ?: 2
        val priceIdx = header.indexOfFirst { it == "narx" || it == "price" }.takeIf { hasHeader && it >= 0 } ?: 3
        val catIdx = header.indexOfFirst { it == "bolim" || it == "category" }.takeIf { hasHeader && it >= 0 } ?: 4

        val palettes = CoverPalette.entries
        val seenIds = mutableSetOf<String>()

        return dataRows.mapIndexedNotNull { index, cols ->
            if (cols.size < 4) return@mapIndexedNotNull null
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty().take(160)
            if (title.length < 2) return@mapIndexedNotNull null

            val priceDigits = cols.getOrNull(priceIdx).orEmpty().filter { it.isDigit() }
            val priceUzs = priceDigits.toLongOrNull() ?: 0L
            if (priceUzs < 1000L) return@mapIndexedNotNull null

            val rawId = cols.getOrNull(idIdx)?.trim().orEmpty()
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val safeId = when {
                rawId.isNotBlank() && seenIds.add(rawId) -> rawId
                else -> {
                    val generated = "iqro_${abs(title.hashCode())}_$index"
                    seenIds.add(generated)
                    generated
                }
            }

            val author = cols.getOrNull(authorIdx)?.trim().orEmpty().take(140)
            val category = BookCategory.fromCsvBolim(cols.getOrNull(catIdx).orEmpty())
            val palette = palettes[abs((safeId + title).hashCode()) % palettes.size]

            val autoDescription = buildString {
                append("${category.label} boʻlimidagi nashr")
                if (author.isNotBlank()) append(" • Muallif: $author")
                append(". Iqro kitoblar doʻkoni katalogidan Quva shafyori yoki pochta orqali buyurtma berish mumkin.")
            }

            Book(
                id = safeId,
                title = title,
                author = author,
                category = category.key,
                description = autoDescription.take(1500),
                priceUzs = priceUzs,
                pages = 0L,
                publishYear = 2024L,
                language = "Oʻzbekcha",
                isbn = "",
                stockCount = 10L,
                rating = 4.9,
                coverPalette = palette.key,
                active = true,
                featured = index < 8
            )
        }
    }

    private fun parseRfc4180Csv(content: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < content.length) {
            val ch = content[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < content.length && content[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                ch == '\r' -> {
                    if (i + 1 < content.length && content[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                ch == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }
}
