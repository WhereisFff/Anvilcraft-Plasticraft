package dev.anvilcraft.plasticraft.client.button;

import dev.anvilcraft.lib.v2.rendering.preview.level.SandboxRenderLevel;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

final class MountedBlockView implements BlockAndTintGetter {
    private final ClientLevel host;
    private final BlockPos origin;
    private final Map<BlockPos, BlockState> states;
    private final Map<BlockPos, BlockEntity> entities = new HashMap<>();
    private final Matrix4f local = new Matrix4f();
    private final Matrix4f sampledTransform = new Matrix4f();
    private final Long2LongOpenHashMap sampledCells = new Long2LongOpenHashMap();
    private final Vector3f sample = new Vector3f();
    private final BlockPos.MutableBlockPos world = new BlockPos.MutableBlockPos();
    private Direction facing = Direction.UP;
    private int light;
    private final boolean inWorld;
    private boolean sampleNeighbors;
    private boolean recordingSamples;

    MountedBlockView(ClientLevel host, BlockPos origin, boolean inWorld, Map<BlockPos, BlockState> states, MountedButtonBlock mounted) {
        this.host = host;
        this.origin = origin;
        this.inWorld = inWorld;
        this.states = states;
        if (states.values().stream().noneMatch(BlockState::hasBlockEntity)) {
            return;
        }
        var sandbox = new PreviewLevel(host, this);
        var stack = mounted.material().create();
        var tag = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        var nbt = tag == null ? null : tag.copyTag();
        states.forEach((pos, state) -> {
            if (state.getBlock() instanceof EntityBlock block) {
                var entity = block.newBlockEntity(pos, state);
                if (entity != null) {
                    entity.setLevel(sandbox);
                    this.entities.put(pos, entity);
                }
            }
        });
        for (var entity : this.entities.values()) {
            if (nbt != null && BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType()).toString().equals(nbt.getString("id"))) {
                entity.loadCustomOnly(nbt, host.registryAccess());
            }
            entity.applyComponentsFromItemStack(stack);
        }
    }

    void prepare(Matrix4f transform, Direction facing, int light) {
        this.local.set(transform);
        this.facing = facing;
        this.light = light;
    }

    private BlockPos world(BlockPos pos) {
        var mapped = this.map(pos.getX(), pos.getY(), pos.getZ());
        if (this.recordingSamples) {
            this.sampledCells.put(pos.asLong(), mapped.asLong());
        }
        return mapped;
    }

    private BlockPos map(int x, int y, int z) {
        this.local.transformPosition(this.sample.set(x - this.origin.getX() + 0.5f,
            y - this.origin.getY() + 0.5f, z - this.origin.getZ() + 0.5f));
        return this.world.set(this.origin.getX() + (double) this.sample.x, this.origin.getY() + (double) this.sample.y,
            this.origin.getZ() + (double) this.sample.z);
    }

    void beginSurfaceSampling() {
        this.sampledCells.clear();
        this.recordingSamples = this.inWorld;
    }

    void endSurfaceSampling() {
        this.recordingSamples = false;
        this.sampledTransform.set(this.local);
    }

    // 按压插值只在实际访问过的光照、群系或遮挡采样点跨格时才改变顶点数据。
    boolean sameSurfaceCells() {
        if (this.sampledCells.isEmpty() || this.sampledTransform.equals(this.local)) {
            return true;
        }
        var cells = this.sampledCells.long2LongEntrySet().fastIterator();
        while (cells.hasNext()) {
            var entry = cells.next();
            long pos = entry.getLongKey();
            if (this.map(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos)).asLong() != entry.getLongValue()) {
                return false;
            }
        }
        this.sampledTransform.set(this.local);
        return true;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        var state = this.states.get(pos);
        if (state != null) {
            return state;
        }
        if (this.inWorld && this.sampleNeighbors) {
            var samplePos = this.world(pos);
            if (!samplePos.equals(this.origin)) {
                return this.host.getBlockState(samplePos);
            }
        }
        return Blocks.AIR.defaultBlockState();
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return this.getBlockState(pos).getFluidState();
    }

    @Override
    public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        return this.entities.get(pos);
    }

    @Override
    public ModelData getModelData(BlockPos pos) {
        var entity = this.getBlockEntity(pos);
        return entity == null ? ModelData.EMPTY : entity.getModelData();
    }

    @Override
    public int getBlockTint(BlockPos pos, ColorResolver resolver) {
        return this.inWorld ? this.host.getBlockTint(this.world(pos), resolver)
            : resolver.getColor(this.host.registryAccess().registryOrThrow(Registries.BIOME)
                .getHolderOrThrow(Biomes.PLAINS).value(), pos.getX(), pos.getZ());
    }

    @Override
    public float getShade(Direction face, boolean shade) {
        return this.host.getShade(Direction.rotate(BigRedButtonBlockEntityRenderer.rotation(this.facing), face), shade);
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        return this.inWorld ? this.host.getBrightness(layer, this.world(pos))
            : layer == LightLayer.SKY ? LightTexture.sky(this.light) : LightTexture.block(this.light);
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darkening) {
        return Math.max(this.getBrightness(LightLayer.BLOCK, pos), this.getBrightness(LightLayer.SKY, pos) - darkening);
    }

    long getGameTime() {
        return this.host.getGameTime();
    }

    @Override
    public int getHeight() {
        return this.host.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return this.host.getMinBuildHeight();
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return this.host.getLightEngine();
    }

    void sampleNeighbors(boolean enabled) {
        this.sampleNeighbors = enabled;
    }

    private static final class PreviewLevel extends SandboxRenderLevel {
        private final MountedBlockView view;

        private PreviewLevel(ClientLevel host, MountedBlockView view) {
            super(host.registryAccess(), host.enabledFeatures());
            this.view = view;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return this.view.getBlockState(pos);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return this.view.getFluidState(pos);
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            return this.view.getBlockEntity(pos);
        }

        @Override
        public ModelData getModelData(BlockPos pos) {
            return this.view.getModelData(pos);
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return this.view.getBlockTint(pos, resolver);
        }

        @Override
        public float getShade(Direction face, boolean shade) {
            return this.view.getShade(face, shade);
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            return this.view.getBrightness(layer, pos);
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darkening) {
            return this.view.getRawBrightness(pos, darkening);
        }

        @Override
        public long getGameTime() {
            return this.view.getGameTime();
        }

        @Override
        public Holder<Biome> getBiome(BlockPos pos) {
            return this.view.inWorld ? this.view.host.getBiome(this.view.world(pos)) : super.getBiome(pos);
        }

        @Override
        public LevelEntityGetter<Entity> getEntities() {
            return super.getEntities();
        }
    }
}
