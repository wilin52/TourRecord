package com.wilin.tourrecord.data.geo

import com.wilin.tourrecord.data.model.PhotoItem
import com.wilin.tourrecord.data.model.PlaceGroup
import com.wilin.tourrecord.data.model.TimePeriod
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapHierarchyTest {

    private fun date(year: Int, month: Int, day: Int): Long = Calendar.getInstance().apply {
        clear()
        set(year, month - 1, day, 12, 0, 0)
    }.timeInMillis

    private fun place(
        id: String,
        province: String,
        latitude: Double,
        longitude: Double,
        dates: List<Long>,
    ): PlaceGroup {
        val photos = dates.mapIndexed { index, millis ->
            PhotoItem(
                id = (id.hashCode().toLong() * 1000) + index,
                uri = "content://$id/$index",
                dateMillis = millis,
                latitude = latitude,
                longitude = longitude,
            )
        }
        return PlaceGroup(
            id = id,
            name = province,
            address = province,
            latitude = latitude,
            longitude = longitude,
            radiusMeters = 3_000.0,
            photos = photos,
            periods = listOf(TimePeriod(dates.min(), dates.max(), photos)),
            cityKey = id,
            provinceKey = province,
        )
    }

    @Test
    fun `zoom thresholds map to country province city county`() {
        assertEquals(MapLevel.COUNTRY, MapLevel.fromZoom(4.0f))
        assertEquals(MapLevel.PROVINCE, MapLevel.fromZoom(5.5f))
        assertEquals(MapLevel.CITY, MapLevel.fromZoom(8.0f))
        assertEquals(MapLevel.COUNTY, MapLevel.fromZoom(10.0f))
    }

    @Test
    fun `country level collapses all places into one country ring`() {
        val places = listOf(
            place("杭州", "浙江省", 30.25, 120.15, listOf(date(2024, 11, 1))),
            place("深圳", "广东省", 22.54, 114.05, listOf(date(2024, 12, 20))),
        )
        val result = MapHierarchy.aggregate(places, MapLevel.COUNTRY)
        assertEquals(1, result.size)
        assertEquals("中国", result.single().name)
        assertEquals(2, result.single().photoCount)
        assertEquals(10_000.0, result.single().radiusMeters, 0.1)
    }

    @Test
    fun `province level creates one ring per province`() {
        val places = listOf(
            place("杭州", "浙江省", 30.25, 120.15, listOf(date(2024, 11, 1))),
            place("宁波", "浙江省", 29.87, 121.54, listOf(date(2024, 11, 5))),
            place("深圳", "广东省", 22.54, 114.05, listOf(date(2024, 12, 20))),
        )
        val result = MapHierarchy.aggregate(places, MapLevel.PROVINCE)
        assertEquals(2, result.size)
        val zhejiang = result.first { it.name == "浙江省" }
        assertEquals(2, zhejiang.photoCount)
        assertEquals("浙江省", zhejiang.provinceKey)
        val guangdong = result.first { it.name == "广东省" }
        assertEquals(1, guangdong.photoCount)
    }

    @Test
    fun `province level includes coordinate places without provinceKey`() {
        val fujian = place("平潭", "福建省", 25.50, 119.79, listOf(date(2024, 12, 28)))
        val coordinate = PlaceGroup(
            id = "coord",
            name = "25.524,116.709",
            address = "",
            latitude = 25.524,
            longitude = 116.709,
            radiusMeters = 1_000.0,
            photos = listOf(
                PhotoItem(
                    id = 99,
                    uri = "content://coord/99",
                    dateMillis = date(2024, 12, 20),
                    latitude = 25.524,
                    longitude = 116.709,
                ),
            ),
            periods = emptyList(),
            cityKey = null,
            provinceKey = null,
        )
        val province = MapHierarchy.aggregate(listOf(fujian, coordinate), MapLevel.PROVINCE)
        assertEquals(1, province.size)
        assertEquals("福建省", province.single().name)
        assertEquals(2, province.single().photoCount)

        val country = MapHierarchy.aggregate(listOf(fujian, coordinate), MapLevel.COUNTRY)
        assertEquals(2, country.single().photoCount)
    }

    @Test
    fun `country level province names are ignored and inferred from coordinates`() {
        val fujian = place("平潭", "福建省", 25.50, 119.79, listOf(date(2024, 12, 28)))
        val falseCountry = PlaceGroup(
            id = "false_country",
            name = "某地点",
            address = "",
            latitude = 25.524,
            longitude = 116.709,
            radiusMeters = 1_000.0,
            photos = listOf(
                PhotoItem(
                    id = 100,
                    uri = "content://false/100",
                    dateMillis = date(2024, 12, 20),
                    latitude = 25.524,
                    longitude = 116.709,
                ),
            ),
            periods = emptyList(),
            cityKey = null,
            provinceKey = "中华人民共和国",
        )
        val province = MapHierarchy.aggregate(listOf(fujian, falseCountry), MapLevel.PROVINCE)
        assertEquals(1, province.size)
        assertEquals("福建省", province.single().name)
        assertEquals(2, province.single().photoCount)
    }

    @Test
    fun `city and county levels keep the finest places`() {
        val places = listOf(
            place("杭州", "浙江省", 30.25, 120.15, listOf(date(2024, 11, 1))),
            place("平潭", "福建省", 25.50, 119.79, listOf(date(2024, 12, 28))),
        )
        assertEquals(places, MapHierarchy.aggregate(places, MapLevel.CITY))
        assertEquals(places, MapHierarchy.aggregate(places, MapLevel.COUNTY))
    }
}
