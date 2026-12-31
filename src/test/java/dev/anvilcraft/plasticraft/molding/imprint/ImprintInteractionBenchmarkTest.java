package dev.anvilcraft.plasticraft.molding.imprint;

import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImprintInteractionBenchmarkTest {
    private static final int LAYERS = 8;
    private static final int SAMPLES = 7;

    @Test
    void syncChangedLayerAndClipCandidates() {
        var ink = pixels(16);
        var half = pixels(8);
        var previous = new ArrayList<ImprintTile>();
        for (int y = 0; y < LAYERS; y++) {
            previous.add(tile(y, ink));
        }
        var updated = new ArrayList<>(previous);
        updated.set(LAYERS - 1, tile(LAYERS - 1, half));
        var old = ImprintTileSamples.surfaces(previous);
        var next = ImprintTileSamples.surfaces(updated);
        final var holder = new AttachmentHolder() {};
        var writes = new long[SAMPLES];
        var reads = new long[SAMPLES];
        var clips = new long[SAMPLES];
        int bytes = 0;
        for (int run = -3; run < SAMPLES; run++) {
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
            try {
                final long start = System.nanoTime();
                ImprintedSurfaces.SYNC.write(buf, next, false);
                final long written = System.nanoTime();
                var decoded = ImprintedSurfaces.SYNC.read(holder, buf, old);
                final long read = System.nanoTime();
                bytes = buf.writerIndex();
                assertEquals(0, buf.readableBytes());
                for (var expected : updated) {
                    var actual = decoded.tilesAt(expected.pos()).getFirst();
                    assertEquals(expected.areas(), actual.areas());
                    assertEquals(expected.sheetId(), actual.sheetId());
                }
                int nearestSum = 0;
                final long clipStart = System.nanoTime();
                for (int ray = 0; ray < 128; ray++) {
                    double x = (ray % 16 + 0.5) / 16;
                    var from = new Vec3(x, LAYERS + 1, 0.5);
                    var end = new Vec3(x, -1, 0.5);
                    double nearest = Double.POSITIVE_INFINITY;
                    int layer = -1;
                    for (int y = 0; y < LAYERS; y++) {
                        for (var candidate : decoded.tilesAt(new BlockPos(0, y, 0))) {
                            var hit = candidate.clipSelection(from, end);
                            if (hit != null) {
                                double distance = from.distanceToSqr(hit.getLocation());
                                if (distance < nearest) {
                                    nearest = distance;
                                    layer = y;
                                }
                            }
                        }
                    }
                    nearestSum += layer;
                }
                long clipped = System.nanoTime();
                assertEquals(64 * (LAYERS - 1) + 64 * (LAYERS - 2), nearestSum);
                if (run >= 0) {
                    writes[run] = written - start;
                    reads[run] = read - written;
                    clips[run] = clipped - clipStart;
                }
            } finally {
                buf.release();
            }
        }
        System.out.printf(Locale.ROOT, "IMPRINT_SYNC bytes=%d write_ms=%.3f read_with_old_ms=%.3f clip_128x8_ms=%.3f%n",
            bytes, medianMillis(writes), medianMillis(reads), medianMillis(clips));
    }

    @Test
    void subtractHalfBlockOverpaint() {
        var paint = pixels(16);
        var patch = tile(0, pixels(8));
        var samples = new long[SAMPLES];
        for (int run = -3; run < SAMPLES; run++) {
            long start = System.nanoTime();
            var remaining = Area.subtract(paint, patch.coverageAreas());
            long elapsed = System.nanoTime() - start;
            assertEquals(paint.stream().filter(area -> area.x() >= 8).toList(), remaining);
            if (run >= 0) {
                samples[run] = elapsed;
            }
        }
        System.out.printf(Locale.ROOT, "IMPRINT_OVERPAINT subtract_256_by_128_ms=%.3f%n", medianMillis(samples));
    }

    private static ImprintTile tile(int y, List<Area> ink) {
        return ImprintTileSamples.tile(new BlockPos(0, y, 0), Direction.UP, false, PlasticMaterial.UNIVERSAL, ink);
    }

    private static List<Area> pixels(int width) {
        var pixels = new ArrayList<Area>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < width; x++) {
                pixels.add(new Area(x, y, x + 1, y + 1, 0xFF336600 | y << 4 | x));
            }
        }
        return List.copyOf(pixels);
    }

    private static double medianMillis(long[] samples) {
        Arrays.sort(samples);
        return samples[samples.length / 2] / 1_000_000d;
    }
}
