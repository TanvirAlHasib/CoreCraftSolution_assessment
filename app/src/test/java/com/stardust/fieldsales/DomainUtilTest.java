package com.stardust.fieldsales;

import com.stardust.fieldsales.util.DistanceUtil;
import com.stardust.fieldsales.util.MoneyUtil;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for geofence distance calculations and BDT currency formatting.
 */
public class DomainUtilTest {

    @Test
    public void distanceMeters_samePoint_isZeroAndInRange() {
        float dist = DistanceUtil.distanceMeters(23.8103, 90.4125, 23.8103, 90.4125);
        assertEquals(0f, dist, 0.01f);
        assertFalse(DistanceUtil.isOutOfRange(dist));
    }

    @Test
    public void distanceMeters_roughly100Meters_isWithin150mThreshold() {
        // ~0.0009 degrees latitude is ~100 meters north
        float dist = DistanceUtil.distanceMeters(23.8103, 90.4125, 23.8112, 90.4125);
        assertTrue(dist > 85f && dist < 115f);
        assertFalse(DistanceUtil.isOutOfRange(dist));
    }

    @Test
    public void distanceMeters_roughly300Meters_isOutOfRange() {
        // ~0.0027 degrees latitude is ~300 meters north
        float dist = DistanceUtil.distanceMeters(23.8103, 90.4125, 23.8130, 90.4125);
        assertTrue(dist > 250f && dist < 350f);
        assertTrue(DistanceUtil.isOutOfRange(dist));
    }

    @Test
    public void isOutOfRange_respectsExact150mBoundary() {
        assertFalse(DistanceUtil.isOutOfRange(150.0f));
        assertTrue(DistanceUtil.isOutOfRange(150.1f));
    }

    @Test
    public void formatDistance_formatsMetersAndKilometers() {
        assertEquals("42 m", DistanceUtil.formatDistance(42.4f));
        assertEquals("1.5 km", DistanceUtil.formatDistance(1500f));
    }

    @Test
    public void formatBdt_formatsPaisaCorrectly() {
        assertEquals("৳0.00", MoneyUtil.formatBdt(0));
        assertEquals("৳150.00", MoneyUtil.formatBdt(15000));
        assertEquals("৳1,250.50", MoneyUtil.formatBdt(125050));
        assertEquals("-৳50.00", MoneyUtil.formatBdt(-5000));
    }
}
