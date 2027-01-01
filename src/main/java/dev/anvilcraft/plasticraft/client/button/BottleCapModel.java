package dev.anvilcraft.plasticraft.client.button;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.button.ButtonMaterial;
import dev.anvilcraft.plasticraft.button.MountedBottleCap;
import dev.anvilcraft.plasticraft.client.renderer.ChutePortRenderer;
import dev.anvilcraft.plasticraft.client.renderer.MoldedPlasticMeshRenderer;
import dev.anvilcraft.plasticraft.client.renderer.MoldedTrayComponentRenderer;
import dev.anvilcraft.plasticraft.client.renderer.StickerRenderTarget;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.entity.MoldedPlasticCauldronState;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.item.PlasticItemData;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;

final class BottleCapModel {
    private static final Cache<ButtonMaterial, BottleCapModel> MODELS = CacheBuilder.newBuilder().maximumSize(128).build();
    private static @Nullable ButtonMaterial lastMaterial;
    private static @Nullable BottleCapModel lastModel;
    final MoldedPlasticData data;
    final AABB bounds;
    final Vec3 origin;
    private final @Nullable Direction outlet;
    private final boolean translucent;
    private final boolean magnetized;
    private final List<ChuteMode> modes;
    private final @Nullable MountedStickers stickers;
    private final EnumMap<Direction, MoldedPlasticMeshRenderer.PreparedTankFluids> fluids = new EnumMap<>(Direction.class);

    static BottleCapModel get(ButtonMaterial material) {
        if (material != lastMaterial || lastModel == null) {
            lastModel = MODELS.asMap().computeIfAbsent(material, BottleCapModel::new);
            lastMaterial = material;
        }
        return lastModel;
    }

    private BottleCapModel(ButtonMaterial material) {
        var stack = material.create();
        this.data = MoldedPlasticData.get(stack).orElseThrow();
        this.origin = MountedBottleCap.modelOrigin(this.data);
        this.outlet = MoldingProductTypes.isCauldron(this.data.finalType())
            ? MoldedPlasticCauldronState.get(stack).flatMap(MoldedPlasticCauldronState::outletSide).orElse(null) : null;
        var body = MoldedTrayComponentRenderer.renderBounds(this.data);
        var solidBounds = this.outlet == null ? body : body.minmax(MoldedPlasticMeshRenderer.cauldronOutletBounds(this.data, this.outlet));
        this.translucent = PlasticMaterial.fromMelt(this.data.material()).map(PlasticMaterial::isTransparent).orElse(false);
        this.magnetized = PlasticItemData.isMagnetized(stack);
        this.modes = this.magnetized && MoldingProductTypes.isChute(this.data.finalType())
            ? ChutePortRenderer.itemModes(this.data, ChuteContents.get(stack).modes()) : List.of();
        this.stickers = MountedStickers.from(stack, this.data, this.translucent);
        var ink = this.stickers == null ? null : this.stickers.bounds();
        this.bounds = ink == null ? solidBounds : solidBounds.minmax(ink);
    }

    static void pose(PoseStack pose, PlasticEntityOrientation orientation, float press, Vec3 origin) {
        Vec3 mount = MountedBottleCap.mountPoint(orientation.attachmentFace(), press);
        pose.translate(mount.x, mount.y, mount.z);
        PlasticEntityRenderTransforms.rotate(pose, orientation);
        pose.translate(-origin.x, -origin.y, -origin.z);
    }

    void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, Direction up,
                boolean orthographic,
                StickerRenderTarget target) {
        if (this.stickers == null) {
            this.renderBody(pose, buffers, light, overlay, up);
        } else {
            this.stickers.render(pose, buffers, light, overlay, orthographic, target,
                (local, output) -> this.renderBody(local, output, light, overlay, up));
        }
    }

    private void renderBody(PoseStack pose, MultiBufferSource buffers, int light, int overlay, Direction up) {
        if (MoldingProductTypes.isTank(this.data.finalType()) && !this.data.limitOverride() && !this.data.contents().isEmpty()) {
            var layers = this.fluids.computeIfAbsent(up, face -> MoldedPlasticMeshRenderer.prepareTankFluids(this.data,
                Vec3.atLowerCornerOf(face.getNormal())));
            MoldedPlasticMeshRenderer.renderItemTankFluids(layers, pose, buffers, light, this.translucent);
        }
        MoldedPlasticMeshRenderer.render(this.data, pose, buffers, light, -1, this.translucent,
            this.magnetized && this.modes.isEmpty(), null);
        if (!this.modes.isEmpty()) {
            ChutePortRenderer.render(this.data, this.modes, pose, buffers, light);
        }
        if (this.outlet != null) {
            MoldedPlasticMeshRenderer.renderCauldronOutlet(this.data, this.outlet, pose, buffers, light, this.translucent, this.magnetized);
        }
        MoldedTrayComponentRenderer.render(this.data, Minecraft.getInstance().getBlockRenderer(), pose, buffers, light, overlay);
    }

    static void clear() {
        MODELS.invalidateAll();
        lastMaterial = null;
        lastModel = null;
    }
}
