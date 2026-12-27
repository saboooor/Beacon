package com.hilight.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;

import java.util.Arrays;
import java.util.Random;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public final class RendererTest {

    @Test
    public void partialChargeBreathesOnlyOnTheLastVisibleSegment() throws Exception {
        JSONObject gauge = new JSONObject().put("pattern", "custom").put("breathe", true)
                .put("level", 42).put("speedMs", 2000)
                .put("colors", new JSONArray(new int[]{0xFF00FF00, 0xFF00C800, 0xFF000000, 0}));
        Renderer renderer = new Renderer();
        assertArrayEquals(new int[]{0xFF00FF00, 0xFF001E00, 0xFF000000, 0xFF000000},
                renderer.frame(gauge, 0, 4));
        assertArrayEquals(new int[]{0xFF00FF00, 0xFF00C800, 0xFF000000, 0xFF000000},
                renderer.frame(gauge, 1000, 4));

        gauge.put("colors", new JSONArray(new int[]{0xFF000000, 0xFF050505, 0xFF030303}));
        assertArrayEquals(new int[]{0xFF000000, 0xFF000000, 0xFF030303},
                renderer.frame(gauge, 0, 3));
        gauge.put("colors", new JSONArray(new int[]{0xFF000000, 0xFF030303}));
        assertArrayEquals(new int[]{0xFF000000, 0xFF030303}, renderer.frame(gauge, 0, 2));
    }

    @Test
    public void boostUsesOneGainForTheMovingHeadAndTrailAndIgnoresDarkPixels() {
        int[] frame = {0xFF552211, 0xFF110000, 0xFF040404, 0xFF000000, 0};
        Renderer.boostFrame(frame, 1.0, 100);
        assertArrayEquals(new int[]{0xFFFF6633, 0xFF330000, 0xFF040404, 0xFF000000, 0}, frame);

        int[] dark = {0, 0xFF0C0000, 0xFF040404};
        Renderer.boostFrame(dark, 1.0, 100);
        assertFalse(FrameVisibility.isVisible(dark));
        assertArrayEquals(new int[]{0, 0xFF0C0000, 0xFF040404}, dark);
    }

    @Test
    public void boostHonoursTheRuleCeilingAndLeavesQuietDimmingAndTaperInControl() throws Exception {
        JSONObject cfg = new JSONObject().put("pattern", "solid").put("color", 0xFF420000L)
                .put("brightness", 0.5).put("notificationBoostPct", 50);
        Renderer renderer = new Renderer();
        assertArrayEquals(new int[]{0xFF500000}, renderer.frame(cfg, 0, 1));
        cfg.put("notificationBoostPct", 200);
        assertArrayEquals(new int[]{0xFF7F0000}, renderer.frame(cfg, 0, 1));
        cfg.put("brightness", 0);
        assertFalse(FrameVisibility.isVisible(renderer.frame(cfg, 0, 1)));

        int[] full = renderer.frame(cfg.put("brightness", 1), 0, 1);
        SafetyGuard guard = new SafetyGuard();
        assertArrayEquals(new int[]{0xFFFF0000}, guard.apply(full, 0, 1));
        assertArrayEquals(new int[]{0xFF8C0000}, guard.apply(full, 20_000, 1));
        guard.setEnabled(false);
        assertArrayEquals(new int[]{0xFF660000}, guard.apply(full, 20_001, 0.4));
    }

    @Test
    public void randomFadeAdvancesOnlyFromTheSuppliedMonotonicTime() throws Exception {
        JSONObject config = new JSONObject()
                .put("mode", "random")
                .put("randomIntervalMs", 1_000)
                .put("randomSmooth", true)
                .put("randomPerLed", true);

        Renderer renderer = new Renderer(new Random(7));
        int[] start = renderer.frame(config, 10_000, 8);
        int[] halfway = renderer.frame(config, 10_500, 8);

        assertFalse(Arrays.equals(start, halfway));

        // A second renderer with the same seed and elapsed times produces the same frames. Epoch
        // wall time between these calls is intentionally irrelevant.
        Renderer replay = new Renderer(new Random(7));
        assertArrayEquals(start, replay.frame(config, 10_000, 8));
        assertArrayEquals(halfway, replay.frame(config, 10_500, 8));
    }
}
