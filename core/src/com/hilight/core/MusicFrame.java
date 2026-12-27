package com.hilight.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/** A single brightness byte per LED, LED 1 in the low byte. No audio or playback metadata. */
public final class MusicFrame {
    public static final String FILE_NAME = "music-levels";
    private static final int SIZE = 4 * Long.BYTES;
    private final ByteBuffer packet = ByteBuffer.allocate(SIZE);

    static boolean fresh(long at, long now) {
        // Allow a few missed polls on the 100 ms file bridge, then fail dark.
        return at >= 0 && at <= now && now - at < 400;
    }

    public static void apply(int[] colors, long levels) {
        for (int i = 0; i < colors.length; i++) {
            colors[i] = Renderer.scale(colors[i], (levels & 255) / 255.0);
            levels >>>= 8;
        }
    }

    /** Reuse one fixed-size buffer on the writer. Bookend the packet to reject torn reads. */
    public byte[] encode(long id, long elapsedMs, long levels) {
        packet.clear();
        packet.putLong(elapsedMs).putLong(id).putLong(levels).putLong(elapsedMs);
        return packet.array();
    }

    void read(File file, Engine engine) {
        try (FileInputStream input = new FileInputStream(file)) {
            if (input.read(packet.array()) != SIZE) return;
            packet.rewind();
            long elapsedMs = packet.getLong();
            long id = packet.getLong();
            long levels = packet.getLong();
            if (elapsedMs == packet.getLong()) engine.setMusicLevels(id, elapsedMs, levels);
        } catch (IOException | SecurityException ignored) {
            // The app removes the file on stop. Expiry handles a failed or missing writer.
        }
    }
}
