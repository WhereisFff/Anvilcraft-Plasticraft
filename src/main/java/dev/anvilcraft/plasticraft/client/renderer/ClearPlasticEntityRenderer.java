package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.client.event.PlasticHammerInteractionHandler;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderHelper;
import dev.anvilcraft.plasticraft.client.renderer.entity.UniversalPlasticEntityRenderer;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.PlasticModelPose;
import dev.anvilcraft.plasticraft.entity.ResinAnvilEntity;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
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

    private static boolean collectingMounted;
    private static StickerGeometry mountedDepth;
    private static StickerGeometry mountedShells;

    public static boolean collectingMounted() {
        return collectingMounted;
    }

    public static void collectMounted(StickerGeometry depth, StickerGeometry shells) {
        if (mountedShells == null) {
            mountedDepth = depth;
            mountedShells = shells;
        } else {
            mountedDepth.append(depth);
            mountedShells.append(shells);
        }
    }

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

    @SubscribeEvent
    public static void renderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            collectingMounted = true;
            mountedDepth = null;
            mountedShells = null;
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            collectingMounted = false;
            renderOpaqueFluidPrepass(event);
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            DEFERRED_BLOCK_ENTITIES.clear();
            mountedDepth = null;
            mountedShells = null;
            return;
        }

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(minecraft.isPaused());
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        ClearPlasticRenderTypes.beginDeferredPass(camera, partialTick);
        dispatcher.setRenderShadow(false);
        try {
            List<DeferredPlastic> plastics = collectPlastics(level, partialTick, camera);
            // 距离在收集时就算好；交给比较器每次比较时再算等于把包围盒运算乘上排序的比较次数。
            plastics.sort(Comparator.comparingDouble(DeferredPlastic::cameraDistance).reversed());
            StickerGeometry shells = mountedShells;
            for (DeferredPlastic plastic : plastics) {
                if (shells == null && !plastic.entity.stickers().isEmpty()) {
                    shells = new StickerGeometry();
                    shells.trackCubes();
                    break;
                }
            }
            for (DeferredPlastic plastic : plastics) {
                renderPlastic(event, pose, shells == null ? buffers : shells, dispatcher, plastic.entity, plastic.partialTick);
            }
            if (shells != null) {
                shells.sortWorldStickers(event.getModelViewMatrix());
                shells.draw(new PoseStack(), buffers, false, StickerRenderTarget.WORLD);
            }
            // 逐实体刷写会把批次数量钉死在实体数量上。共享同一图集的相邻实体交给 BufferSource 自然合批：
            // RenderType 切换（例如壳体与内部流体交替）本就会强制刷写，因此绘制顺序仍是排序后的由远及近。
            buffers.endBatch();
        } finally {
            dispatcher.setRenderShadow(true);
            mountedShells = null;
            ClearPlasticRenderTypes.endDeferredPass();
            pose.popPose();
            DEFERRED_BLOCK_ENTITIES.clear();
        }
    }

    /** 在半透明目标复制主深度前绘制不透明内容，延迟锅壳据此只覆盖位于液面前方的像素。 */
    private static void renderOpaqueFluidPrepass(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            DEFERRED_BLOCK_ENTITIES.clear();
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(minecraft.isPaused());
        Vec3 camera = event.getCamera().getPosition();
        List<DeferredPlastic> plastics = collectPlastics(level, partialTick, camera);
        // 没有透明塑料时不必绑定目标，也不必为延迟阶段复制一次全屏深度。
        if (plastics.isEmpty() && mountedDepth == null) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        minecraft.getMainRenderTarget().bindWrite(false);
        try {
            StickerGeometry depth = mountedDepth;
            mountedDepth = null;
            for (DeferredPlastic plastic : plastics) {
                if (plastic.entity instanceof UniversalPlasticEntity universal) {
                    renderOpaqueFluidContents(event, pose, buffers, dispatcher, universal, plastic.partialTick);
                }
                if (plastic.entity.stickers().isEmpty()) {
                    continue;
                }
                var position = plastic.entity.getPosition(plastic.partialTick);
                var bounds = plastic.entity.getBoundingBox().move(position.subtract(plastic.entity.position()));
                if (!event.getFrustum().isVisible(bounds)) {
                    continue;
                }
                if (depth == null) {
                    depth = new StickerGeometry();
                }
                pose.pushPose();
                pose.translate(position.x, position.y, position.z);
                pose.mulPose(PlasticModelPose.of(plastic.entity, null, plastic.partialTick).matrix());
                EntityStickerRenderer.render(plastic.entity.stickers(), pose, depth,
                    packedLight(dispatcher, plastic.entity, plastic.partialTick), OverlayTexture.NO_OVERLAY,
                    EntityStickerRenderer.Pass.OPAQUE_DEPTH);
                pose.popPose();
            }
            if (depth != null) {
                depth.groupOpaqueMaterials();
                depth.draw(new PoseStack(), buffers, false, StickerRenderTarget.CURRENT);
                buffers.endLastBatch();
            }
            buffers.endBatch(RenderType.cutout());
            buffers.endBatch(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            syncItemEntityDepth(minecraft);
        } finally {
            pose.popPose();
        }
    }

    /** 延迟阶段的锅内物品绘制到 ITEM_ENTITY_TARGET；预绘后重新复制主深度使其遮挡关系更新。 */
    private static void syncItemEntityDepth(Minecraft minecraft) {
        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        RenderTarget itemTarget = minecraft.levelRenderer.getItemEntityTarget();
        if (itemTarget != null) {
            itemTarget.copyDepthFrom(mainTarget);
        }
        mainTarget.bindWrite(false);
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
            plastics.add(new DeferredPlastic(plastic, partialTick, cameraDistance(plastic, partialTick, camera)));
        }
        for (BondedEntityBlockEntity blockEntity : DEFERRED_BLOCK_ENTITIES) {
            AbstractPlasticEntity plastic = queuedPlastic(blockEntity, level);
            if (plastic == null || !plastic.isAlive()) continue;
            plastics.add(new DeferredPlastic(plastic, 1.0F, cameraDistance(plastic, 1.0F, camera)));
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

    private static boolean renderPlastic(
        RenderLevelStageEvent event,
        PoseStack pose,
        MultiBufferSource buffers,
        EntityRenderDispatcher dispatcher,
        AbstractPlasticEntity plastic,
        float partialTick
    ) {
        Vec3 position = plastic.getPosition(partialTick);
        AABB bounds = plastic.getBoundingBox().move(position.subtract(plastic.position()));
        if (!event.getFrustum().isVisible(bounds)) return false;

        pose.pushPose();
        pose.translate(position.x, position.y, position.z);
        try {
            dispatcher.render(
                plastic,
                0.0D,
                0.0D,
                0.0D,
                plastic.getYRot(),
                partialTick,
                pose,
                buffers,
                packedLight(dispatcher, plastic, partialTick)
            );
            return true;
        } finally {
            pose.popPose();
        }
    }

    private static int packedLight(EntityRenderDispatcher dispatcher, AbstractPlasticEntity entity, float partialTick) {
        return entity instanceof UniversalPlasticEntity plastic ? UniversalPlasticEntityRenderer.packedLight(plastic)
            : dispatcher.getPackedLightCoords(entity, partialTick);
    }

    private static void renderOpaqueFluidContents(
        RenderLevelStageEvent event,
        PoseStack pose,
        MultiBufferSource buffers,
        EntityRenderDispatcher dispatcher,
        UniversalPlasticEntity plastic,
        float partialTick
    ) {
        Vec3 position = plastic.getPosition(partialTick);
        AABB bounds = plastic.getBoundingBox().move(position.subtract(plastic.position()));
        if (!event.getFrustum().isVisible(bounds)
            || !(dispatcher.getRenderer(plastic) instanceof UniversalPlasticEntityRenderer renderer)) {
            return;
        }
        pose.pushPose();
        pose.translate(position.x, position.y, position.z);
        try {
            renderer.renderOpaqueFluidContents(
                plastic,
                partialTick,
                pose,
                buffers,
                UniversalPlasticEntityRenderer.packedLight(plastic)
            );
        } finally {
            pose.popPose();
        }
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
            proxy = material.entityType().create(level);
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

    private record DeferredPlastic(AbstractPlasticEntity entity, float partialTick, double cameraDistance) {
    }
}
