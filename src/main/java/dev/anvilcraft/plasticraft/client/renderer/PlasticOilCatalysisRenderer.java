package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.PlasticOilCauldronBlock;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.block.entity.UniversalPlasticMeltBlockEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.network.PlasticOilCatalysisSyncPacket;
import dev.anvilcraft.plasticraft.recipe.PlasticOilCatalysis.Reaction;
import dev.dubhe.anvilcraft.client.support.FluidRenderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 缓存催化进度，并在塑料油上叠加逐渐变得不透明的熔体纹理。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class PlasticOilCatalysisRenderer {
    private static final int COMPLETE_HOLD_TICKS = 20;
    private static final float MAX_PROGRESS_PER_SYNC = 0.025F;
    private static final float MAX_PREDICTION_TICKS = 22.0F;
    private static final float BOX_OFFSET = 0.0005F;
    private static final float CAULDRON_MIN_XZ = 2.0F / 16.0F;
    private static final float CAULDRON_MAX_XZ = 14.0F / 16.0F;
    private static final Map<Long, VisualState> STATES = new HashMap<>();
    private static final Map<UUID, VisualState> ENTITY_STATES = new HashMap<>();
    private static ClientLevel syncedLevel;

    private PlasticOilCatalysisRenderer() {
    }

    public static void handleSync(Level level, PlasticOilCatalysisSyncPacket packet) {
        if (!(level instanceof ClientLevel clientLevel)) {
            return;
        }
        ensureLevel(clientLevel);
        if (packet.owner().isPresent()) {
            updateState(ENTITY_STATES, packet.owner().get(), packet, clientLevel.getGameTime());
        } else {
            updateState(STATES, packet.pos().asLong(), packet, clientLevel.getGameTime());
        }
    }

    private static <K> void updateState(Map<K, VisualState> states, K key, PlasticOilCatalysisSyncPacket packet, long time) {
        if (packet.reaction().isEmpty()) {
            states.remove(key);
            return;
        }
        // 实体离开追踪范围时没有固定方块可检查。正常进度每 20 刻内至少同步一次。
        long expiresAt = packet.owner().isPresent() ? time + 60 : Long.MAX_VALUE;
        if (packet.progress() >= 1 && packet.progressPerTick() == 0) {
            expiresAt = time + COMPLETE_HOLD_TICKS;
        }
        states.put(key, new VisualState(packet.reaction().get(), packet.progress(), packet.progressPerTick(),
            packet.serverGameTime(), expiresAt));
    }

    public static FluidStack overlay(Entity entity, int layer, FluidStack fluid, float partialTick) {
        return overlay(entity.level(), ENTITY_STATES.get(entity.getUUID()), layer, fluid, partialTick);
    }

    public static FluidStack overlay(Level level, BlockPos pos, int layer, FluidStack fluid, float partialTick) {
        return overlay(level, STATES.get(pos.asLong()), layer, fluid, partialTick);
    }

    private static FluidStack overlay(Level level, @Nullable VisualState state, int layer, FluidStack fluid, float partialTick) {
        if (level != syncedLevel || state == null || state.expired(level.getGameTime()) || !state.reaction().matches(layer, fluid)) {
            return FluidStack.EMPTY;
        }
        float progress = state.progress(level.getGameTime(), partialTick);
        FluidStack overlay = state.reaction().result().copy();
        UniversalPlasticMeltFluidExtension.setCatalysisOpacity(overlay, smoothStep(progress));
        return overlay;
    }

    private static final ContextKey<PlasticRenderGeometry> GEOMETRY = new ContextKey<>(AnvilcraftPlasticraft.of("oil_catalysis"));

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = event.getLevel();
        if (level == null || level != syncedLevel || STATES.isEmpty()) return;

        PoseStack pose = new PoseStack();
        Vec3 camera = event.getCamera().position();
        PlasticRenderGeometry buffers = new PlasticRenderGeometry();
        float partialTick = event.getDeltaTracker().getGameTimeDeltaPartialTick(minecraft.isPaused());
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (long key : List.copyOf(STATES.keySet())) {
            BlockPos pos = BlockPos.of(key);
            if (!level.hasChunkAt(pos) || !event.getFrustum().isVisible(new AABB(pos))) continue;

            BlockState state = level.getBlockState(pos);
            boolean plasticOilCauldron = state.is(PlasticraftBlocks.PLASTIC_OIL_CAULDRON.get());
            boolean universalMeltCauldron = state.is(PlasticraftBlocks.UNIVERSAL_PLASTIC_MELT_CAULDRON.get());
            boolean cauldron = plasticOilCauldron || universalMeltCauldron;
            boolean plasticOilSource = level.getFluidState(pos).isSourceOfType(PlasticraftFluids.PLASTIC_OIL.get());
            boolean universalMeltSource = level.getFluidState(pos)
                .isSourceOfType(PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get());
            boolean source = plasticOilSource || universalMeltSource;
            if (!cauldron && !source) continue;
            FluidStack sourceFluid = new FluidStack(
                plasticOilCauldron || plasticOilSource
                    ? PlasticraftFluids.PLASTIC_OIL.get()
                    : PlasticraftFluids.UNIVERSAL_PLASTIC_MELT.get(),
                cauldron ? state.getValue(PlasticOilCauldronBlock.LEVEL) * 250 : 1_000
            );
            if (universalMeltCauldron) {
                PlasticMeltColor.set(sourceFluid, state.getValue(UniversalPlasticMeltCauldronBlock.COLOR));
            } else if (universalMeltSource
                && level.getBlockEntity(pos) instanceof UniversalPlasticMeltBlockEntity melt) {
                PlasticMeltColor.set(sourceFluid, melt.getColor());
            }

            FluidStack overlay = overlay(level, pos, 0, sourceFluid, partialTick);
            if (overlay.isEmpty()) {
                continue;
            }
            pose.pushPose();
            pose.translate(pos.getX(), pos.getY(), pos.getZ());
            int packedLight = LevelRenderer.getLightCoords(level, pos);
            if (cauldron) {
                float surface = cauldronSurface(state.getValue(PlasticOilCauldronBlock.LEVEL));
                renderContainerOverlay(
                    overlay,
                    CAULDRON_MIN_XZ,
                    surface - 0.001F,
                    CAULDRON_MIN_XZ,
                    CAULDRON_MAX_XZ,
                    surface,
                    CAULDRON_MAX_XZ,
                    buffers,
                    pose,
                    packedLight,
                    false,
                    false
                );
            } else {
                float surface = Math.min(0.999F, level.getFluidState(pos).getHeight(level, pos));
                renderContainerOverlay(
                    overlay,
                    0.001F,
                    0.001F,
                    0.001F,
                    0.999F,
                    surface,
                    0.999F,
                    buffers,
                    pose,
                    packedLight,
                    true,
                    false
                );
            }
            pose.popPose();
        }
        pose.popPose();
        event.getRenderState().setRenderData(GEOMETRY, buffers);
    }

    @SubscribeEvent
    public static void renderExtracted(RenderLevelStageEvent.AfterTranslucentBlocks event) {
        var state = event.getLevelRenderState();
        var geometry = state.getRenderData(GEOMETRY);
        if (geometry != null) {
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            geometry.draw(event.getPoseStack(), buffers, state.cameraRenderState);
            buffers.endBatch();
        }
    }

    @SubscribeEvent
    public static void clientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != syncedLevel) {
            STATES.clear();
            ENTITY_STATES.clear();
            syncedLevel = level;
        }
        if (level == null || STATES.isEmpty() && ENTITY_STATES.isEmpty()) {
            return;
        }
        long gameTime = level.getGameTime();
        ENTITY_STATES.values().removeIf(state -> state.expired(gameTime));
        STATES.entrySet().removeIf(entry -> {
            BlockPos pos = BlockPos.of(entry.getKey());
            return entry.getValue().expired(gameTime) || !level.hasChunkAt(pos);
        });
    }

    public static void renderContainerOverlay(
        FluidStack overlay,
        float minX,
        float minY,
        float minZ,
        float maxX,
        float maxY,
        float maxZ,
        MultiBufferSource buffers,
        PoseStack pose,
        int packedLight,
        boolean renderBottom,
        boolean deferredTransparent
    ) {
        if (overlay.isEmpty()) {
            return;
        }
        FluidRenderHelper.INSTANCE.renderFluidBox(
            FluidRenderOpacity.model(overlay).stillMaterial().sprite(), FluidResource.of(overlay),
            minX - BOX_OFFSET,
            minY - BOX_OFFSET,
            minZ - BOX_OFFSET,
            maxX + BOX_OFFSET,
            maxY + BOX_OFFSET,
            maxZ + BOX_OFFSET,
            FluidRenderOpacity.tint(overlay),
            FluidRenderOpacity.vertices(buffers, deferredTransparent ? ClearPlasticRenderTypes.fluid() : Sheets.translucentBlockSheet()),
            pose.last(),
            packedLight,
            renderBottom,
            false
        );
    }

    private static float smoothStep(float value) {
        return value * value * (3.0F - 2.0F * value);
    }

    private static float cauldronSurface(int level) {
        return switch (level) {
            case 1 -> 6.0F / 16.0F;
            case 2 -> 9.0F / 16.0F;
            case 3 -> 12.0F / 16.0F;
            default -> 15.0F / 16.0F;
        };
    }

    private static void ensureLevel(ClientLevel level) {
        if (syncedLevel == level) return;
        STATES.clear();
        ENTITY_STATES.clear();
        syncedLevel = level;
    }

    private record VisualState(Reaction reaction, float progress, float rate, long serverGameTime, long expiresAt) {
        private float progress(long gameTime, float partialTick) {
            float predictionTicks = this.rate <= 0.0F
                ? 0.0F
                : Mth.clamp(Mth.ceil(MAX_PROGRESS_PER_SYNC / this.rate) + 2.0F, 2.0F, MAX_PREDICTION_TICKS);
            float elapsed = Mth.clamp((float) (gameTime - this.serverGameTime) + partialTick, 0.0F, predictionTicks);
            return Mth.clamp(this.progress + this.rate * elapsed, 0.0F, 1.0F);
        }

        private boolean expired(long gameTime) {
            return gameTime > this.expiresAt;
        }
    }
}
