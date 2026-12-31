package dev.anvilcraft.plasticraft.block;

import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.PlasticCauldron;
import dev.anvilcraft.plasticraft.entity.PlasticCauldrons;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.entity.FishTankBlockEntity;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.block.workstation.FishTankBlock;
import dev.dubhe.anvilcraft.util.CauldronUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import org.jspecify.annotations.Nullable;

/** 接触后限制实体行动的高粘性树脂流体方块。 */
public class HighViscosityResinFluidBlock extends LiquidBlock {
    private static final Vec3 PLAYER_SPEED = new Vec3(0.25D, 0.05D, 0.25D);
    private static final double FISH_TANK_CONTENT_MIN = 1.0D / 16.0D;
    private static final double FISH_TANK_CONTENT_MAX = 15.0D / 16.0D;
    private static final double FISH_TANK_CONTENT_HEIGHT = 7.0D / 8.0D;

    public HighViscosityResinFluidBlock(FlowingFluid fluid, Properties properties) {
        super(fluid, properties);
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effectApplier, boolean isPrecise) {
        stickEntity(state, entity);
    }

    public static void stickEntity(BlockState state, Entity entity) {
        if (entity instanceof Player) {
            entity.makeStuckInBlock(state, PLAYER_SPEED);
            return;
        }
        entity.makeStuckInBlock(state, Vec3.ZERO);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.needsSync = true;
    }

    /** 在本体容器的真实液面内应用树脂的粘滞效果。 */
    public static void stickEntityInContainer(BlockState state, Level level, BlockPos pos, Entity entity) {
        Contact contact = contactInContainer(state, level, pos, entity);
        if (contact == Contact.MELT) {
            entity.makeStuckInBlock(state, PLAYER_SPEED);
        } else if (contact == Contact.RESIN) {
            stickEntity(state, entity);
        }
    }

    public static boolean isEntityInsideContainer(BlockState state, Level level, BlockPos pos, Entity entity) {
        return contactInContainer(state, level, pos, entity) != Contact.NONE;
    }

    private static Contact contactInContainer(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (state.getBlock() instanceof FishTankBlock) {
            return fishTankContact(level, pos, entity);
        }
        if (state.getBlock() instanceof LargeCauldronBlock) {
            return largeCauldronContact(level, pos, state, entity);
        }
        if (state.getBlock() instanceof UniversalPlasticMeltCauldronBlock cauldron) {
            return cauldron.containsEntity(state, pos, entity) ? Contact.MELT : Contact.NONE;
        }
        PlasticCauldron cauldron = boundCauldron(level, pos);
        return cauldron != null && cauldron.plasticraft$isEntityInsidePlasticMelt(entity) ? Contact.MELT : Contact.NONE;
    }

    private static @Nullable PlasticCauldron boundCauldron(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof BondedEntityBlockEntity bonded)) {
            return null;
        }
        return PlasticCauldrons.of(bonded.getOrCreateRenderEntity());
    }

    private static Contact fishTankContact(Level level, BlockPos pos, Entity entity) {
        if (!(level.getBlockEntity(pos) instanceof FishTankBlockEntity tank)) {
            return Contact.NONE;
        }
        FluidStack fluid = FluidUtil.getStack(tank.getFluidHandler(), 0);
        Contact contact = Contact.of(fluid);
        if (contact == Contact.NONE) {
            return Contact.NONE;
        }

        double fill = Math.clamp(
            (double) fluid.getAmount() / tank.getFluidHandler().getCapacityAsInt(0, tank.getFluidHandler().getResource(0)),
            0.0D,
            1.0D
        );
        double minX = pos.getX() + FISH_TANK_CONTENT_MIN;
        double minY = pos.getY() + FISH_TANK_CONTENT_MIN;
        double minZ = pos.getZ() + FISH_TANK_CONTENT_MIN;
        double maxX = pos.getX() + FISH_TANK_CONTENT_MAX;
        double maxY = minY + FISH_TANK_CONTENT_HEIGHT * fill;
        double maxZ = pos.getZ() + FISH_TANK_CONTENT_MAX;
        return maxY > minY && new AABB(minX, minY, minZ, maxX, maxY, maxZ)
            .intersects(entity.getBoundingBox()) ? contact : Contact.NONE;
    }

    private static Contact largeCauldronContact(Level level, BlockPos pos, BlockState state, Entity entity) {
        LargeCauldronBlockEntity cauldron = LargeCauldronBlockEntity.getMain(level, pos, state);
        if (cauldron == null) {
            return Contact.NONE;
        }
        var fluids = cauldron.getFluids();
        AABB area = CauldronUtil.getInnerArea(pos, state);
        AABB bounds = entity.getBoundingBox();
        if (!area.intersects(bounds)) {
            return Contact.NONE;
        }
        double minY = area.minY;
        double heightPerUnit = area.getYsize() / LargeCauldronFluidHandler.totalCapacity();
        Contact contact = Contact.NONE;
        for (int layer = 0; layer < fluids.getLayerCount() && minY < bounds.maxY; layer++) {
            FluidStack fluid = fluids.getFluidInTank(layer);
            double maxY = minY + heightPerUnit * fluid.getAmount();
            if (maxY > bounds.minY) {
                Contact current = Contact.of(fluid);
                if (current == Contact.MELT) {
                    return Contact.MELT;
                }
                if (current == Contact.RESIN) {
                    contact = Contact.RESIN;
                }
            }
            minY = maxY;
        }
        return contact;
    }

    private enum Contact {
        NONE, RESIN, MELT;

        static Contact of(FluidStack fluid) {
            if (fluid.is(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get())) {
                return RESIN;
            }
            return PlasticMaterial.isMelt(fluid) ? MELT : NONE;
        }
    }

    public static boolean isEntityTouching(Entity entity) {
        AABB bounds = entity.getBoundingBox().deflate(1.0E-7D);
        int minX = Mth.floor(bounds.minX);
        int minY = Mth.floor(bounds.minY);
        int minZ = Mth.floor(bounds.minZ);
        int maxX = Mth.floor(bounds.maxX);
        int maxY = Mth.floor(bounds.maxY);
        int maxZ = Mth.floor(bounds.maxZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.set(x, y, z);
                    BlockState state = entity.level().getBlockState(pos);
                    if (state.is(PlasticraftBlocks.LIQUID_HIGH_VISCOSITY_RESIN.get())) return true;
                    if (state.getBlock() instanceof HighViscosityResinCauldronBlock cauldron
                        && cauldron.containsEntity(state, pos, entity)) {
                        return true;
                    }
                    if (isEntityInsideContainer(state, entity.level(), pos, entity)) return true;
                }
            }
        }
        return false;
    }

    /** 判断实体是否接触塑料熔体；熔体容器中的实体仍由各容器入口施加减速。 */
    public static boolean isPlasticMeltTouching(Entity entity) {
        AABB bounds = entity.getBoundingBox().deflate(1.0E-7D);
        int minX = Mth.floor(bounds.minX);
        int minY = Mth.floor(bounds.minY);
        int minZ = Mth.floor(bounds.minZ);
        int maxX = Mth.floor(bounds.maxX);
        int maxY = Mth.floor(bounds.maxY);
        int maxZ = Mth.floor(bounds.maxZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.set(x, y, z);
                    BlockState state = entity.level().getBlockState(pos);
                    if (PlasticMaterial.fromMeltBlock(state).isPresent()
                        || contactInContainer(state, entity.level(), pos, entity) == Contact.MELT) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
