package com.jjkmod.core.energy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnergyBarLayoutTest {
    static final int W = 81;

    @Test
    void beginnerTrackIsShorterThanFullRow() {
        EnergyBarLayout g4 = EnergyBarLayout.compute(1000, 1000, W);
        EnergyBarLayout g2 = EnergyBarLayout.compute(2500, 2500, W);
        assertTrue(g4.trackWidth() < g2.trackWidth(), "capacity grows physically");
        assertEquals(W, g2.trackWidth());
        assertEquals(g4.trackWidth(), g4.fillWidth(), "full reserve looks full");
        assertEquals(1, g4.totalLayers());
    }

    @Test
    void drainsRightToLeft() {
        int prev = Integer.MAX_VALUE;
        for (double e = 1000; e >= 0; e -= 100) {
            int fill = EnergyBarLayout.compute(e, 1000, W).fillWidth();
            assertTrue(fill <= prev);
            prev = fill;
        }
        assertEquals(0, EnergyBarLayout.compute(0, 1000, W).fillWidth());
    }

    @Test
    void largeCapacityStacksLayersInsteadOfOverflowing() {
        EnergyBarLayout full = EnergyBarLayout.compute(20000, 20000, W);
        assertEquals(8, full.totalLayers());
        assertEquals(W, full.trackWidth(), "never wider than one row");
        assertEquals(W, full.fillWidth());
        assertEquals(7, full.completeLayers());

        EnergyBarLayout special = EnergyBarLayout.compute(6000, 6000, W);
        assertEquals(3, special.totalLayers());
        assertEquals(2, special.completeLayers());
        assertEquals(W, special.fillWidth(), "a full reserve always looks full, even with a short top layer");

        EnergyBarLayout mid = EnergyBarLayout.compute(3750, 6000, W);
        assertEquals(1, mid.completeLayers());
        assertEquals(Math.round(W * 0.5), mid.fillWidth());
    }

    @Test
    void boundaryShowsLowerLayerFull() {
        EnergyBarLayout b = EnergyBarLayout.compute(2500, 6000, W);
        assertEquals(0, b.completeLayers());
        assertEquals(W, b.fillWidth());
    }

    @Test
    void lowFlagAndDegenerateInput() {
        assertTrue(EnergyBarLayout.compute(150, 1000, W).low());
        assertFalse(EnergyBarLayout.compute(500, 1000, W).low());
        EnergyBarLayout none = EnergyBarLayout.compute(10, 0, W);
        assertEquals(0, none.trackWidth());
        EnergyBarLayout over = EnergyBarLayout.compute(5000, 1000, W);
        assertEquals(over.trackWidth(), over.fillWidth(), "clamped to max");
    }
}
