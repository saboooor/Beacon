package com.hilight.core;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class RendererContractTest {

    @Test
    public void compositeServiceVersionCannotReuseReleasedRenderer() {
        int serviceVersion = RendererContract.shizukuServiceVersion(11);

        assertEquals(1118, serviceVersion);
        assertNotEquals(2217, RendererContract.shizukuServiceVersion(22));
        assertNotEquals(1716, RendererContract.shizukuServiceVersion(17));
        assertNotEquals(2215, RendererContract.shizukuServiceVersion(22));
        assertNotEquals(1710, RendererContract.shizukuServiceVersion(17));
        assertNotEquals(1709, RendererContract.shizukuServiceVersion(17));
        assertNotEquals(1708, RendererContract.shizukuServiceVersion(17));
        assertNotEquals(1205, RendererContract.shizukuServiceVersion(12));
        assertNotEquals(1306, RendererContract.shizukuServiceVersion(13));
        assertNotEquals(1407, RendererContract.shizukuServiceVersion(14));
        assertNotEquals(1004, serviceVersion);
        assertNotEquals(1005, serviceVersion);
        assertNotEquals(9, serviceVersion);
    }

    @Test
    public void currentIdentityIsCompatible() {
        assertTrue(RendererContract.isCompatible(
                RendererContract.CONTRACT_VERSION,
                RendererContract.IMPLEMENTATION_REVISION,
                RendererContract.STATUS_SCHEMA_VERSION,
                RendererContract.CLEAR_ALGORITHM_VERSION
        ));
    }

    @Test
    public void missingOrStaleIdentityIsNotCompatible() {
        assertFalse(RendererContract.isCompatible(-1, -1, -1, -1));
        assertFalse(RendererContract.isCompatible(
                RendererContract.CONTRACT_VERSION,
                RendererContract.IMPLEMENTATION_REVISION - 1,
                RendererContract.STATUS_SCHEMA_VERSION,
                RendererContract.CLEAR_ALGORITHM_VERSION
        ));
    }

    @Test(expected = IllegalArgumentException.class)
    public void serviceVersionRejectsInvalidAppCode() {
        RendererContract.shizukuServiceVersion(0);
    }
}
