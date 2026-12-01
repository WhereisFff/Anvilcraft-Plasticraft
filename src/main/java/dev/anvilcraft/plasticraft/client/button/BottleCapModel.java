package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.client.renderer.MoldedPlasticMeshRenderer;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import net.minecraft.core.component.DataComponentGetter;
import org.jspecify.annotations.Nullable;

final class BottleCapModel {
    private BottleCapModel() {
    }

    static @Nullable MoldedPlasticData data(DataComponentGetter components) {
        var cap = ButtonCaps.plastic(components);
        return cap == null ? null : cap.get(PlasticraftDataComponents.MOLDED_PLASTIC.get());
    }

    static MountedBlockProjection.Frame geometry(MoldedPlasticData data, int light) {
        var geometry = new PlasticRenderGeometry();
        var material = PlasticMaterial.fromMeltOrNull(data.materialView());
        MoldedPlasticMeshRenderer.render(data, new PoseStack(), geometry, light, -1, material != null && material.isTransparent());
        return (pose, collector, camera, packedLight, overlay, outline) -> geometry.submit(pose, collector, camera);
    }
}
