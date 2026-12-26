package com.wilin.tourrecord.data.geo

import com.wilin.tourrecord.data.model.PhotoItem
import com.wilin.tourrecord.data.model.PlaceGroup
import com.wilin.tourrecord.data.model.TimePeriod
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CountyAggregatorTest {

    private fun date(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day, 12, 0, 0)
    }.timeInMillis

    private fun cityPlace(photos: List<PhotoItem>): PlaceGroup = PlaceGroup(
        id = "city_深圳",
        name = "深圳",
        address = "广东省深圳市",
        latitude = 22.54,
        longitude = 114.05,
        radiusMeters = 10_000.0,
        photos = photos,
        periods = listOf(TimePeriod(photos.minOf { it.dateMillis }, photos.maxOf { it.dateMillis }, photos)),
        cityKey = "深圳",
        provinceKey = "广东省",
    )

    private fun photo(id: Long, lat: Double, lng: Double, millis: Long) = PhotoItem(
        id = id,
        uri = "content://photo/$id",
        dateMillis = millis,
        latitude = lat,
        longitude = lng,
    )

    @Test
    fun `photos are grouped by nearest district`() = runBlocking {
        val photos = listOf(
            photo(1, 22.53, 113.93, date(2024, 12, 20)),
            photo(2, 22.54, 114.05, date(2024, 12, 21)),
            photo(3, 22.55, 114.06, date(2024, 12, 28)),
        )
        val lookup = object : DistrictLookup {
            override suspend fun districtsOf(city: String): List<District> = listOf(
                District("南山区", 22.53, 113.93),
                District("福田区", 22.54, 114.05),
            )
        }
        val result = CountyAggregator.aggregate(cityPlace(photos), lookup)
        assertEquals(2, result.size)
        assertEquals(1, result.first { it.name == "南山区" }.photoCount)
        assertEquals(2, result.first { it.name == "福田区" }.photoCount)
        assertTrue(result.all { it.address.startsWith("广东省深圳市") })
    }

    @Test
    fun `single district keeps the original county ring`() = runBlocking {
        val photos = listOf(photo(1, 25.50, 119.79, date(2024, 12, 28)))
        val place = PlaceGroup(
            id = "city_平潭",
            name = "平潭",
            address = "福建省福州市",
            latitude = 25.50,
            longitude = 119.79,
            radiusMeters = 3_000.0,
            photos = photos,
            periods = listOf(TimePeriod(photos.single().dateMillis, photos.single().dateMillis, photos)),
            cityKey = "平潭",
            provinceKey = "福建省",
        )
        val lookup = object : DistrictLookup {
            override suspend fun districtsOf(city: String): List<District> =
                listOf(District("平潭县", 25.50, 119.79))
        }
        val result = CountyAggregator.aggregate(place, lookup)
        assertEquals(listOf(place), result)
    }
}
