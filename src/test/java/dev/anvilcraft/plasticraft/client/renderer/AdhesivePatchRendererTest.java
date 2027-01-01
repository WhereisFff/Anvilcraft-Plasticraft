package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.entity.adhesive.SurfaceAdhesiveService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdhesivePatchRendererTest {
    @Test
    void greenOutlineHugsTheSupportOnAllSixFaces() {
        var pos = new BlockPos(7, -12, -5);
        var offset = new Vec3(0.125, -0.25, 0.175);
        for (var face : Direction.values()) {
            var bounds = SurfaceAdhesiveService.patchBounds(pos, face, offset);
            var contact = Vec3.atCenterOf(pos).add(offset).relative(face, 0.5);
            var lines = new ArrayList<ThickLineRenderer.Segment>();
            AdhesivePatchRenderer.addFaceOutline(lines, bounds, face, true);
            assertEquals(4, lines.size());
            for (int i = 0; i < lines.size(); i++) {
                var line = lines.get(i);
                assertEquals(line.to(), lines.get((i + 1) % lines.size()).from());
                var delta = line.from().subtract(contact);
                double depth = delta.get(face.getAxis()) * face.getAxisDirection().getStep();
                assertTrue(depth > 0 && depth < contact.distanceTo(bounds.getCenter()));
            }
        }
    }
}
