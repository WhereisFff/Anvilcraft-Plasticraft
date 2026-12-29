package dev.anvilcraft.plasticraft.gametest;

import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import dev.anvilcraft.plasticraft.molding.product.MoldedItemSlots;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.network.HammerUsePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

final class PlasticraftTestData {
    private PlasticraftTestData() {
    }

    static void dismantle(ServerPlayer player, BlockPos pos) {
        player.setPos(Vec3.atBottomCenterOf(pos.north(2)));
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.ANVIL_HAMMER.asStack());
        player.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.NORTH, 0.5), Direction.NORTH, pos, false);
        new HammerUsePacket(pos, InteractionHand.MAIN_HAND, hit).handleOnServer(player);
    }

    static CompoundTag save(Entity entity) {
        ProblemReporter.Collector errors = new ProblemReporter.Collector();
        TagValueOutput output = TagValueOutput.createWithContext(errors, entity.registryAccess());
        entity.saveWithoutId(output);
        check(errors);
        return output.buildResult();
    }

    static void read(HolderLookup.Provider registries, CompoundTag tag, Consumer<ValueInput> load) {
        ProblemReporter.Collector errors = new ProblemReporter.Collector();
        load.accept(TagValueInput.create(errors, registries, tag));
        check(errors);
    }

    private static void check(ProblemReporter.Collector errors) {
        if (errors.hasAnyProblems()) {
            throw new PlasticraftTestFailure(errors.getTreeReport());
        }
    }

    static @Nullable ItemsView items(@Nullable ResourceHandler<ItemResource> handler) {
        return handler == null ? null : new ItemsView(handler);
    }

    static @Nullable FluidsView fluids(@Nullable ResourceHandler<FluidResource> handler) {
        return handler == null ? null : new FluidsView(handler);
    }

    static int charge(EnergyHandler handler, int amount) {
        try (var tx = Transaction.openRoot()) {
            int accepted = handler.insert(amount, tx);
            tx.commit();
            return accepted;
        }
    }

    record ItemsView(ResourceHandler<ItemResource> handler) {
        int getSlots() {
            return handler.size();
        }

        ItemStack getStackInSlot(int slot) {
            return ItemUtil.getStack(handler, slot);
        }

        ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return ItemUtil.insertItemReturnRemaining(handler, slot, stack, simulate, null);
        }

        ItemStack extractItem(int slot, int amount, boolean simulate) {
            return MoldedItemSlots.extractStack(handler, slot, amount, simulate);
        }
    }

    record FluidsView(ResourceHandler<FluidResource> handler) {
        int getTanks() {
            return handler.size();
        }

        int getTankCapacity(int index) {
            return handler.getCapacityAsInt(index, handler.getResource(index));
        }

        FluidStack getFluidInTank(int index) {
            return FluidUtil.getStack(handler, index);
        }

        int fill(FluidStack stack, FluidTransfer action) {
            return action.fill(handler, stack);
        }

        FluidStack drain(FluidStack stack, FluidTransfer action) {
            return action.drain(handler, stack);
        }

        FluidStack drain(int amount, FluidTransfer action) {
            return action.drain(handler, amount);
        }
    }
}
