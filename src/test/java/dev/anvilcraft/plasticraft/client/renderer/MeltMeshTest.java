package dev.anvilcraft.plasticraft.client.renderer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeltMeshTest {
    @Test
    void bandClipsSlopingFacesWithoutRestartingUvs() {
        float[] vertices = {
            0, 0, 0, 0, 0, 1, 0, 0,
            1, 0.25f, 0, 0, 0, 1, 1, 0.25f,
            1, 1, 0, 0, 0, 1, 1, 1,
            0, 0.75f, 0, 0, 0, 1, 0, 0.75f
        };
        double area = 0;
        for (float[] range : new float[][]{{0, 0.125f}, {0.125f, 0.875f}, {0.875f, 1}}) {
            float[] band = MeltMesh.slice(vertices, range[0], range[1]);
            assertTrue(band.length > 0);
            for (int i = 0; i < band.length; i += 8) {
                int next = i % 32 == 24 ? i - 24 : i + 8;
                assertTrue(band[i + 1] >= range[0] && band[i + 1] <= range[1]);
                assertEquals(band[i], band[i + 6], 1e-6);
                assertEquals(band[i + 1], band[i + 7], 1e-6);
                area += (band[i] * band[next + 1] - band[next] * band[i + 1]) / 2;
            }
        }
        assertEquals(0.75, area, 1e-6);
    }

    @Test
    void horizontalFaceOnSeamAppearsOnce() {
        float[] top = {
            0, 1, 0, 0, 1, 0, 0, 0,
            0, 1, 1, 0, 1, 0, 0, 1,
            1, 1, 1, 0, 1, 0, 1, 1,
            1, 1, 0, 0, 1, 0, 1, 0
        };
        assertEquals(top.length, MeltMesh.slice(top, 0, 1).length);
        assertEquals(0, MeltMesh.slice(top, 1, 2).length);
    }
}
