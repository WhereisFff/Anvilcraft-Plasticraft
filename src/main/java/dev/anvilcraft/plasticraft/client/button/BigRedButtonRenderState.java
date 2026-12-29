package dev.anvilcraft.plasticraft.client.button;

import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.renderer.UniversalPlasticItemRenderer;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import org.jspecify.annotations.Nullable;

public class BigRedButtonRenderState extends BlockEntityRenderState {
    public @Nullable BlockModelRenderState model;
    public MountedBlockProjection.@Nullable Frame projection;
    public @Nullable MountedButtonBlock mounted;
    public UniversalPlasticItemRenderer.@Nullable Appearance appearance;
    public @Nullable MoldedPlasticData plastic;
    public PlasticEntityOrientation bottleOrientation = PlasticEntityOrientation.DEFAULT;
    public Vec3 origin = Vec3.ZERO;
    public float progress;
    public Direction facing = Direction.UP;
    public @Nullable StandaloneModelKey<BlockStateModel> capModel;

    public boolean squashes() {
        return this.mounted != null && !this.mounted.state().is(ModBlocks.CHROMATIC_STONE);
    }
}
