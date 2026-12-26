package com.wilin.tourrecord.data.geo

import com.wilin.tourrecord.data.model.PhotoItem
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceClustererTest {

    private val hangzhouLat = 30.2500
    private val hangzhouLng = 120.1500

    private fun date(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day, 12, 0, 0)
    }.timeInMillis

    private fun photo(
        id: Long,
        dateMillis: Long,
        latitude: Double = hangzhouLat,
        longitude: Double = hangzhouLng,
    ) = PhotoItem(
        id = id,
        uri = "content://media/external/images/media/$id",
        dateMillis = dateMillis,
        latitude = latitude,
        longitude = longitude,
    )

    @Test
    fun `consecutive gaps within one week chain into one period`() {
        // 10.15 与 11.1 相隔 17 天 -> 新段；11.1、11.5、11.8 相邻间隔 4、3 天 -> 同一段。
        val photos = listOf(
            photo(1, date(2024, 10, 15)),
            photo(2, date(2024, 11, 1)),
            photo(3, date(2024, 11, 5)),
            photo(4, date(2024, 11, 8)),
        )

        val places = PlaceClusterer.build(photos)

        assertEquals(1, places.size)
        val periods = places.first().periods
        assertEquals(2, periods.size)
        assertEquals(1, periods[0].photoCount)
        assertEquals(date(2024, 10, 15), periods[0].startMillis)
        assertEquals(3, periods[1].photoCount)
        assertEquals(date(2024, 11, 1), periods[1].startMillis)
        assertEquals(date(2024, 11, 8), periods[1].endMillis)
    }

    @Test
    fun `gap of exactly seven days stays in the same period`() {
        val photos = listOf(
            photo(1, date(2024, 11, 1)),
            photo(2, date(2024, 11, 8)),
        )
        val periods = PlaceClusterer.splitPeriods(photos)
        assertEquals(1, periods.size)
        assertEquals(2, periods.first().photoCount)
    }

    @Test
    fun `gap over seven days creates a new period`() {
        val photos = listOf(
            photo(1, date(2024, 11, 1)),
            photo(2, date(2024, 11, 9)),
        )
        val periods = PlaceClusterer.splitPeriods(photos)
        assertEquals(2, periods.size)
    }

    @Test
    fun `chained short gaps merge even when total span exceeds one week`() {
        // 11.1 -> 11.5 -> 11.8 -> 11.12，相邻间隔 4、3、4 天，总跨度 11 天。
        val photos = listOf(
            photo(1, date(2024, 11, 1)),
            photo(2, date(2024, 11, 5)),
            photo(3, date(2024, 11, 8)),
            photo(4, date(2024, 11, 12)),
        )
        val periods = PlaceClusterer.splitPeriods(photos)
        assertEquals(1, periods.size)
        assertEquals(4, periods.first().photoCount)
    }

    @Test
    fun `nearby photos merge and distant photos split`() {
        val photos = listOf(
            photo(1, date(2024, 11, 1), hangzhouLat, hangzhouLng),
            photo(2, date(2024, 11, 2), hangzhouLat + 0.0045, hangzhouLng), // 约 500 米
            photo(3, date(2024, 11, 3), hangzhouLat + 0.0400, hangzhouLng), // 约 4.4 公里
        )
        val places = PlaceClusterer.build(photos)
        assertEquals(2, places.size)
        assertEquals(3, places.sumOf { it.photoCount })
        assertTrue(places.any { it.photoCount == 2 })
        assertTrue(places.any { it.photoCount == 1 })
    }

    @Test
    fun `photos without location are ignored`() {
        val photos = listOf(
            photo(1, date(2024, 11, 1)),
            PhotoItem(2, "content://2", date(2024, 11, 2), null, null),
        )
        val places = PlaceClusterer.build(photos)
        assertEquals(1, places.size)
        assertEquals(1, places.first().photoCount)
    }

    @Test
    fun `place radius is compact after visual reduction`() {
        val photos = listOf(
            photo(1, date(2024, 11, 1)),
            photo(2, date(2024, 11, 2), hangzhouLat + 0.0045, hangzhouLng),
        )
        val place = PlaceClusterer.build(photos).single()
        assertTrue(place.radiusMeters >= 400.0)
        assertTrue(place.radiusMeters <= 2_000.0)
    }

    @Test
    fun `clusters in the same city are merged into one city place`() {
        // 两个相距约 6 公里的杭州地点，空间上分开，但城市相同。
        val photos = listOf(
            photo(1, date(2024, 11, 1), 30.2466, 120.1490),
            photo(2, date(2024, 11, 5), 30.2800, 120.2000),
        )
        val spatial = PlaceClusterer.build(photos)
        assertEquals(2, spatial.size)

        val resolved = spatial.map {
            it.copy(cityKey = "杭州", name = "杭州", address = "浙江省杭州市")
        }
        val merged = PlaceClusterer.mergeByCity(resolved)

        assertEquals(1, merged.size)
        val city = merged.single()
        assertEquals("杭州", city.name)
        assertEquals("浙江省杭州市", city.address)
        assertEquals("杭州", city.cityKey)
        assertEquals(2, city.photoCount)
        assertEquals(1, city.periodCount)
        assertTrue(city.id.startsWith("city_"))
        assertTrue(city.radiusMeters >= 1_500.0)
    }

    @Test
    fun `unrecognized clusters are kept as independent places`() {
        val photos = listOf(photo(1, date(2024, 11, 1)))
        val spatial = PlaceClusterer.build(photos)
        val merged = PlaceClusterer.mergeByCity(spatial)
        assertEquals(1, merged.size)
        assertTrue(merged.single().cityKey == null)
    }

    @Test
    fun `periods are sorted by time inside a place`() {
        val photos = listOf(
            photo(3, date(2024, 12, 1)),
            photo(1, date(2024, 10, 1)),
            photo(2, date(2024, 10, 2)),
        )
        val place = PlaceClusterer.build(photos).single()
        assertEquals(date(2024, 10, 1), place.periods.first().startMillis)
        assertEquals(date(2024, 12, 1), place.periods.last().startMillis)
    }
}
