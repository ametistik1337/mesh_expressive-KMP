package ru.mesh.expressive.data.remote

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoskvenokApiTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun enablingDocKeepsEveryAlreadyConnectedService() {
        val current = MoskvenokSettings(
            profile = listOf(1, 7, 22),
            favorites = listOf(2, 7)
        )

        val updated = MoskvenokApi.withDocEnabled(current, docId = 31)

        assertEquals(listOf(1, 7, 22, 31), updated.profile)
        assertEquals(listOf(2, 7, 31), updated.favorites)
    }

    @Test
    fun enablingAlreadyConnectedDocDoesNotDuplicateIt() {
        val current = MoskvenokSettings(
            profile = listOf(1, 22),
            favorites = listOf(22)
        )

        val updated = MoskvenokApi.withDocEnabled(current)

        assertEquals(listOf(1, 22), updated.profile)
        assertEquals(listOf(22), updated.favorites)
    }

    @Test
    fun missingListsAreTreatedAsEmptyButPreserveNewDoc() {
        val updated = MoskvenokApi.withDocEnabled(MoskvenokSettings())

        assertEquals(listOf(MoskvenokApi.MOSKVENOK_DOC_ID), updated.profile)
        assertEquals(listOf(MoskvenokApi.MOSKVENOK_DOC_ID), updated.favorites)
    }

    @Test
    fun enabledCheckUsesSelectedProfileList() {
        assertTrue(MoskvenokApi.isDocEnabled(MoskvenokSettings(profile = listOf(1, 22))))
        assertFalse(MoskvenokApi.isDocEnabled(MoskvenokSettings(profile = listOf(1, 7))))
        assertFalse(MoskvenokApi.isDocEnabled(null))
    }

    @Test
    fun settingsWithoutEitherListAreRejectedBeforeSaving() {
        assertFalse(MoskvenokApi.canMergeSettings(null))
        assertFalse(MoskvenokApi.canMergeSettings(MoskvenokSettings()))
        assertTrue(MoskvenokApi.canMergeSettings(MoskvenokSettings(profile = emptyList())))
        assertTrue(MoskvenokApi.canMergeSettings(MoskvenokSettings(favorites = emptyList())))
    }

    @Test
    fun refreshWithoutMessageStillMeansDocumentsAreProcessing() {
        assertTrue(MoskvenokApi.isProcessing(MoskvenokObjectsResponse(refresh = 1)))
        assertTrue(MoskvenokApi.isProcessing(MoskvenokDocumentResponse(refresh = 5)))
        assertFalse(MoskvenokApi.isProcessing(MoskvenokObjectsResponse(refresh = 0)))
        assertFalse(MoskvenokApi.isProcessing(MoskvenokDocumentResponse(refresh = 0)))
        assertFalse(MoskvenokApi.isProcessing(MoskvenokObjectsResponse()))
    }

    @Test
    fun serverRefreshIsUsedAsRetryPauseInSeconds() {
        assertEquals(1_000L, MoskvenokApi.refreshDelayMs(1))
        assertEquals(7_000L, MoskvenokApi.refreshDelayMs(7))
        assertEquals(5_000L, MoskvenokApi.refreshDelayMs(null))
        assertEquals(5_000L, MoskvenokApi.refreshDelayMs(0))
        assertEquals(5_000L, MoskvenokApi.refreshDelayMs(-3))
        assertEquals(30_000L, MoskvenokApi.refreshDelayMs(600))
    }

    @Test
    fun sessionRefreshResponseReadsDocsAvailability() {
        val parsed = json.decodeFromString<MoskvenokSessionRefreshResponse>(
            """{"favs":2,"docs":2,"doc_usersettings_empty":"false"}"""
        )

        assertEquals(2, parsed.docs)
        assertEquals(2, parsed.favs)
        assertEquals("false", parsed.docUsersettingsEmpty)
        assertFalse(MoskvenokApi.isProcessing(parsed))
    }

    @Test
    fun sessionRefreshCanStillReportProcessing() {
        assertTrue(MoskvenokApi.isProcessing(MoskvenokSessionRefreshResponse(refresh = 1)))
        assertFalse(MoskvenokApi.isProcessing(MoskvenokSessionRefreshResponse(refresh = 0)))
        val empty: MoskvenokSessionRefreshResponse? = null
        assertFalse(MoskvenokApi.isProcessing(empty))
    }

    @Test
    fun sessionRefreshRequestKeepsAndroidPlatform() {
        assertEquals(
            """{"platform":"android"}""",
            json.encodeToString(MoskvenokSessionRefreshRequest())
        )
    }

    @Test
    fun buildMealTransactionDetailsIncludesAllItemsAndQuantitiesFromReceipt() {
        val multiItemOrder = OrderItemDTO(
            orderId = 101L,
            price = 12900,
            items = listOf(
                OrderSubItemDTO(dish = DishDTO(name = "Сок \"Сады Придонья\"", price = 4900, amount = 1)),
                OrderSubItemDTO(dish = DishDTO(name = "Пицца школьная", price = 8000, amount = 1)),
            )
        )
        val (multiTitle, multiList) = ru.mesh.expressive.data.repository.buildMealTransactionDetails(multiItemOrder)
        assertEquals("Сок \"Сады Придонья\", Пицца школьная", multiTitle)
        assertEquals(2, multiList.size)

        val multiQtyOrder = OrderItemDTO(
            orderId = 102L,
            price = 9400,
            items = listOf(
                OrderSubItemDTO(dish = DishDTO(name = "Сок \"Сады Придонья\"", price = 4700, amount = 2)),
            )
        )
        val (qtyTitle, qtyList) = ru.mesh.expressive.data.repository.buildMealTransactionDetails(multiQtyOrder)
        assertEquals("Сок \"Сады Придонья\" ×2", qtyTitle)
        assertEquals(2, qtyList.single().amount)
        assertEquals(47.0, qtyList.single().priceRub ?: 0.0, 0.01)

        val nonSelectableMultiComplex = OrderItemDTO(
            orderId = 103L,
            price = 12900,
            items = listOf(
                OrderSubItemDTO(
                    complex = ComplexDTO(
                        name = "Сок \"Сады Придонья\"",
                        allowSelectItems = false,
                        amount = 1,
                        complexItems = listOf(
                            ComplexItemDTO(name = "Сок \"Сады Придонья\"", price = 4900, amount = 1),
                            ComplexItemDTO(name = "Пицца школьная", price = 8000, amount = 1)
                        )
                    )
                )
            )
        )
        val (complexTitle, complexList) = ru.mesh.expressive.data.repository.buildMealTransactionDetails(nonSelectableMultiComplex)
        assertEquals("Сок \"Сады Придонья\", Пицца школьная", complexTitle)
        assertEquals(2, complexList.size)
        assertEquals(49.0, complexList[0].priceRub ?: 0.0, 0.01)
        assertEquals(80.0, complexList[1].priceRub ?: 0.0, 0.01)
    }
}
