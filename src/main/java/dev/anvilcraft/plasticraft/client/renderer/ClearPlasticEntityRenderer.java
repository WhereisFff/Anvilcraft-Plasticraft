package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.client.event.PlasticHammerInteractionHandler;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderHelper;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderer;
import dev.anvilcraft.plasticraft.client.renderer.entity.ResinAnvilRenderer;
import dev.anvilcraft.plasticraft.client.renderer.entity.UniversalPlasticEntityRenderer;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.ResinAnvilEntity;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** 在世界半透明内容提交后绘制透明塑料方块和实体，确保共享面使用同一套剔除与明暗规则。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class ClearPlasticEntityRenderer {
    private static final Set<BondedEntityBlockEntity> DEFERRED_BLOCK_ENTITIES = Collections.newSetFromMap(
        new IdentityHashMap<>()
    );
    private static final Map<BondedEntityBlockEntity, UniversalPlasticEntity> STATIC_BLOCK_PROXIES = new WeakHashMap<>();

    private ClearPlasticEntityRenderer() {
    }

    public static boolean enqueue(BondedEntityBlockEntity blockEntity) {
        var state = blockEntity.getBlockState();
        if (!PlasticEntityRenderHelper.isTransparent(state)
            && !(blockEntity.isInitialized() && state.is(PlasticraftBlocks.RESIN_ANVIL.get()))) {
            return false;
        }
        if (blockEntity.isInitialized() && blockEntity.isHammerDeflected()) {
            return false;
        }
        if (blockEntity.isInitialized()
            && (!(blockEntity.getOrCreateRenderEntity() instanceof AbstractPlasticEntity plastic)
                || !deferred(plastic) || PlasticHammerInteractionHandler.getPreview(plastic) != null)) {
            return false;
        }
        DEFERRED_BLOCK_ENTITIES.add(blockEntity);
        return true;
    }

    private static final ContextKey<PlasticRenderGeometry> CONTENTS = new ContextKey<>(AnvilcraftPlasticraft.of("clear_contents"));
    private static final ContextKey<PlasticRenderGeometry> SHELLS = new ContextKey<>(AnvilcraftPlasticraft.of("clear_shells"));

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        ClientLevel level = event.getLevel();
        Vec3 camera = event.getCamera().position();
        float partialTick = event.getDeltaTracker().getGameTimeDeltaPartialTick(Minecraft.getInstance().isPaused());
        List<DeferredPlastic> plastics = collectPlastics(level, partialTick, camera);
        DEFERRED_BLOCK_ENTITIES.clear();
        if (plastics.isEmpty()) {
            return;
        }
        plastics.sort(Comparator.comparingDouble(DeferredPlastic::cameraDistance).reversed());
        PlasticRenderGeometry contents = new PlasticRenderGeometry();
        PlasticRenderGeometry shells = new PlasticRenderGeometry();
        if (plastics.stream().anyMatch(entry -> !entry.entity.stickers().isEmpty())) {
            shells.trackCubes();
        }
        var dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        for (DeferredPlastic entry : plastics) {
            AbstractPlasticEntity plastic = entry.entity;
            Vec3 position = plastic.getPosition(entry.partialTick);
            if (!event.getFrustum().isVisible(plastic.getBoundingBox().move(position.subtract(plastic.position())))) {
                continue;
            }
            PoseStack pose = new PoseStack();
            pose.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
            if (entry.worldEntity) {
                PlasticEntityRenderer.applyHitWobble(plastic, entry.partialTick, pose);
            }
            Runnable shell;
            if (plastic instanceof UniversalPlasticEntity universal
                && dispatcher.getRenderer(universal) instanceof UniversalPlasticEntityRenderer renderer) {
                int light = UniversalPlasticEntityRenderer.packedLight(universal);
                renderer.renderOpaqueFluidContents(universal, entry.partialTick, pose, contents, light);
                shell = () -> renderer.extractGeometry(universal, entry.partialTick, pose, shells, light);
            } else if (plastic instanceof ResinAnvilEntity resin && dispatcher.getRenderer(resin) instanceof ResinAnvilRenderer renderer) {
                int light = renderer.getPackedLightCoords(resin, entry.partialTick);
                renderer.extractStickerDepth(resin, entry.partialTick, pose, contents, light);
                shell = () -> renderer.extractGeometry(resin, entry.partialTick, pose, shells, light);
            } else {
                continue;
            }
            ClearPlasticRenderTypes.beginDeferredPass(camera, partialTick);
            try {
                shell.run();
            } finally {
                ClearPlasticRenderTypes.endDeferredPass();
            }
        }
        contents.groupOpaqueMaterials();
        shells.sortWorldStickers(event.getRenderState().cameraRenderState.viewRotationMatrix);
        event.getRenderState().setRenderData(CONTENTS, contents);
        event.getRenderState().setRenderData(SHELLS, shells);
    }

    @SubscribeEvent
    public static void renderContents(RenderLevelStageEvent.AfterOpaqueFeatures event) {
        var state = event.getLevelRenderState();
        var contents = state.getRenderData(CONTENTS);
        if (contents != null) {
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            contents.draw(event.getPoseStack(), buffers, state.cameraRenderState);
            // 原版在此事件结束后复制主深度，预绘必须在回调内完成刷批。
            buffers.endBatch();
        }
    }

    @SubscribeEvent
    public static void renderShells(RenderLevelStageEvent.AfterTranslucentBlocks event) {
        var state = event.getLevelRenderState();
        var shells = state.getRenderData(SHELLS);
        if (shells != null) {
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            shells.draw(event.getPoseStack(), buffers, state.cameraRenderState);
            buffers.endBatch();
        }
    }

    private static List<DeferredPlastic> collectPlastics(ClientLevel level, float partialTick, Vec3 camera) {
        List<DeferredPlastic> plastics = new ArrayList<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof AbstractPlasticEntity plastic)
                || !plastic.isAlive()
                || !deferred(plastic)
                || PlasticHammerInteractionHandler.getPreview(plastic) != null) {
                continue;
            }
            plastics.add(new DeferredPlastic(plastic, partialTick, cameraDistance(plastic, partialTick, camera), true));
        }
        for (BondedEntityBlockEntity blockEntity : DEFERRED_BLOCK_ENTITIES) {
            AbstractPlasticEntity plastic = queuedPlastic(blockEntity, level);
            if (plastic == null || !plastic.isAlive()) continue;
            plastics.add(new DeferredPlastic(plastic, 1.0F, cameraDistance(plastic, 1.0F, camera), false));
        }
        return plastics;
    }

    private static boolean deferred(AbstractPlasticEntity entity) {
        return entity instanceof UniversalPlasticEntity plastic && PlasticEntityRenderHelper.isTransparent(plastic)
            || entity instanceof ResinAnvilEntity && !entity.stickers().isEmpty();
    }

    private static double cameraDistance(AbstractPlasticEntity entity, float partialTick, Vec3 camera) {
        Vec3 position = entity.getPosition(partialTick);
        AABB bounds = entity.getBoundingBox().move(position.subtract(entity.position()));
        return bounds.getCenter().distanceToSqr(camera);
    }

    private static AbstractPlasticEntity queuedPlastic(BondedEntityBlockEntity blockEntity, ClientLevel level) {
        if (blockEntity.isRemoved()
            || blockEntity.getLevel() != level) {
            return null;
        }
        if (blockEntity.isInitialized()) {
            return blockEntity.getOrCreateRenderEntity() instanceof AbstractPlasticEntity plastic && deferred(plastic)
                ? plastic
                : null;
        }
        if (!PlasticEntityRenderHelper.isTransparent(blockEntity.getBlockState())) {
            return null;
        }
        PlasticMaterial material = PlasticMaterial.fromProductBlock(blockEntity.getBlockState()).orElseThrow();
        UniversalPlasticEntity proxy = STATIC_BLOCK_PROXIES.get(blockEntity);
        if (proxy == null || proxy.level() != level || proxy.getType() != material.entityType()) {
            proxy = material.entityType().create(level, EntitySpawnReason.LOAD);
            if (proxy == null) return null;
            STATIC_BLOCK_PROXIES.put(blockEntity, proxy);
        }
        PlasticEntityOrientation orientation = PlasticEntityOrientation.DEFAULT;
        proxy.setDisplayState(blockEntity.getBlockState());
        proxy.setOrientation(orientation);
        proxy.setPos(proxy.plasticraft$placementPosition(blockEntity.getBlockPos(), orientation));
        proxy.setNoGravity(true);
        proxy.setDeltaMovement(Vec3.ZERO);
        return proxy;
    }

    private record DeferredPlastic(AbstractPlasticEntity entity, float partialTick, double cameraDistance, boolean worldEntity) {
    }
}
