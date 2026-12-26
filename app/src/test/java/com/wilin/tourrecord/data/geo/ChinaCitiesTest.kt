package com.wilin.tourrecord.data.geo

import com.wilin.tourrecord.data.model.PhotoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChinaCitiesTest {

    @Test
    fun `shenzhen coordinates resolve to shenzhen`() {
        val city = ChinaCities.nearest(22.5431, 114.0579)
        assertEquals("深圳", city?.key)
        assertEquals("广东省深圳市", city?.address)
    }

    @Test
    fun `hangzhou west lake resolves to hangzhou`() {
        val city = ChinaCities.nearest(30.2466, 120.1490)
        assertEquals("杭州", city?.key)
        assertEquals("浙江省杭州市", city?.address)
    }

    @Test
    fun `sanya resolves to sanya`() {
        val city = ChinaCities.nearest(18.2297, 109.6350)
        assertEquals("三亚", city?.key)
        assertEquals("海南省三亚市", city?.address)
    }

    @Test
    fun `city names are normalized for grouping`() {
        assertEquals("深圳", ChinaCities.normalizeCityKey("深圳市"))
        assertEquals("北京", ChinaCities.normalizeCityKey("北京市"))
        assertEquals("杭州", ChinaCities.normalizeCityKey("杭州"))
        assertNull(ChinaCities.normalizeCityKey("[]"))
        assertNull(ChinaCities.normalizeCityKey(""))
    }

    @Test
    fun `city address combines province and city`() {
        assertEquals(
            "广东省深圳市",
            ChinaCities.buildCityAddress("广东省", "深圳市", "深圳市南山区"),
        )
        assertEquals(
            "北京市",
            ChinaCities.buildCityAddress("北京市", "北京市", ""),
        )
    }

    @Test
    fun `pingtan north and south routes resolve to one destination`() {
        val north = ChinaCities.nearest(25.6500, 119.9000)
        val south = ChinaCities.nearest(25.4000, 119.7500)
        assertEquals("平潭", north?.key)
        assertEquals("平潭", south?.key)
        assertEquals("福建省平潭县", north?.address)
    }

    @Test
    fun `liancheng county points merge into one place`() {
        val points = listOf(
            PhotoItem(1, "content://1", 1_732_000_000_000, 25.524, 116.709),
            PhotoItem(2, "content://2", 1_732_100_000_000, 25.576, 116.707),
        )
        val clusters = PlaceClusterer.build(points)
        assertEquals(2, clusters.size)
        val places = clusters.map { cluster ->
            val city = ChinaCities.nearest(cluster.latitude, cluster.longitude)
            assertEquals("连城县", city?.name)
            cluster.copy(
                name = city!!.name,
                address = city.address,
                cityKey = city.key,
                provinceKey = city.province,
            )
        }
        val merged = PlaceClusterer.mergeByCity(places)
        assertEquals(1, merged.size)
        assertEquals("连城县", merged.single().name)
        assertEquals(2, merged.single().photoCount)
        assertEquals("福建省龙岩市连城县", merged.single().address)
    }

    @Test
    fun `a distant neighboring county is not captured by liancheng`() {
        // 长汀县城一带不应被 30 km 外的连城县捕获；交给逆地理识别。
        org.junit.Assert.assertNotEquals("连城", ChinaCities.nearest(25.83, 116.36)?.key)
    }

    @Test
    fun `liancheng coordinates infer fujian province`() {
        assertEquals("福建省", ChinaCities.nearestProvince(25.524, 116.709))
        assertEquals("福建省", ChinaCities.nearestProvince(25.576, 116.707))
    }

    @Test
    fun `country and foreign names are not valid province names`() {
        assertEquals("福建省", ChinaCities.normalizeProvince("福建省"))
        org.junit.Assert.assertNull(ChinaCities.normalizeProvince("中华人民共和国"))
        org.junit.Assert.assertNull(ChinaCities.normalizeProvince("中国"))
        org.junit.Assert.assertNull(ChinaCities.normalizeProvince("奈良县"))
    }

    @Test
    fun `foreign coordinates have no offline chinese city`() {
        assertNull(ChinaCities.nearest(35.6762, 139.6503))
    }
}
