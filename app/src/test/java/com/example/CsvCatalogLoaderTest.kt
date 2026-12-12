package com.example

import com.example.data.AdminConfig
import com.example.data.BookCategory
import com.example.data.CsvCatalogLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CsvCatalogLoaderTest {
    @Test
    fun parsesAllBooksFromBundledCsv() {
        val candidates = listOf(
            File("src/main/assets/kitoblar.csv"),
            File("app/src/main/assets/kitoblar.csv")
        )
        val csvFile = candidates.firstOrNull { it.exists() }
            ?: error("kitoblar.csv not found in test working dir: ${File(".").absolutePath}")

        val books = csvFile.inputStream().use { CsvCatalogLoader.parseCsvStream(it) }
        assertEquals(483, books.size)
        assertTrue(books.all { it.title.length in 2..180 })
        assertTrue(books.all { it.priceUzs >= 1000L })
        assertTrue(books.any { it.categoryEnum() == BookCategory.DINIY })
        assertTrue(books.any { it.categoryEnum() == BookCategory.OQUV })
        assertTrue(books.any { it.categoryEnum() == BookCategory.LUGAT })
        assertTrue(books.any { it.author.isEmpty() })
        assertTrue(books.any { it.title == "Atom odatlar" && it.priceUzs == 50000L })
    }

    @Test
    fun adminEmailRequiresVerifiedStatus() {
        assertTrue(AdminConfig.isAdminEmail("abdurashidbakhtiyarov316@gmail.com", isEmailVerified = true))
        assertTrue(AdminConfig.isAdminEmail("  AbdurashidBakhtiyarov316@gmail.com ", isEmailVerified = true))
        assertFalse(AdminConfig.isAdminEmail("abdurashidbakhtiyarov316@gmail.com", isEmailVerified = false))
        assertFalse(AdminConfig.isAdminEmail("otheruser@gmail.com", isEmailVerified = true))
        assertFalse(AdminConfig.isAdminEmail(null, isEmailVerified = true))
    }
}
