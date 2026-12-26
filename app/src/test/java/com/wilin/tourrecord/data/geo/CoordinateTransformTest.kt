package com.wilin.tourrecord.data.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordinateTransformTest {

    @Test
    fun `coordinates outside China are unchanged`() {
        val (lat, lng) = CoordinateTransform.wgs84ToGcj02(35.6762, 139.6503)
        assertEquals(35.6762, lat, 0.0000001)
        assertEquals(139.6503, lng, 0.0000001)
    }

    @Test
    fun `coordinates inside China are shifted slightly`() {
        val (lat, lng) = CoordinateTransform.wgs84ToGcj02(39.9042, 116.4074)
        assertNotEquals(39.9042, lat, 0.0000001)
        assertNotEquals(116.4074, lng, 0.0000001)
        assertTrue(kotlin.math.abs(lat - 39.9042) < 0.02)
        assertTrue(kotlin.math.abs(lng - 116.4074) < 0.02)
    }
}
