package dev.anvilcraft.plasticraft.vapor;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.vapor.event.LargeCauldronProcessEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

/** 协调一个气化源、顶层流体和炼药锅正上方的消费者。仅在服务器线程调用。 */
public final class VaporizationManager {
    private VaporizationManager() {
    }

    public static void tick(ServerLevel level, VaporizationCauldron cauldron) {
        if (!cauldron.isMainVaporizationPart()) return;
        VaporizationContext context = new VaporizationContext(level, cauldron);
        NeoForge.EVENT_BUS.post(new LargeCauldronProcessEvent(
            context,
            LargeCauldronProcessEvent.Phase.BEFORE_VAPORIZATION
        ));
        processFirstSource(context);
        NeoForge.EVENT_BUS.post(new LargeCauldronProcessEvent(
            context,
            LargeCauldronProcessEvent.Phase.AFTER_VAPORIZATION
        ));
    }

    public static int receiveVapor(VaporizationContext context, VaporStack vapor, VaporAction action) {
        if (vapor.isEmpty()) {
            return 0;
        }
        IVaporConsumer consumer = findConsumer(context);
        if (consumer == null) {
            return 0;
        }
        return Math.clamp(consumer.receiveVapor(vapor, action, context), 0, vapor.amount());
    }

    public static @Nullable IVaporConsumer findConsumer(VaporizationContext context) {
        if (!context.cauldron().canConnectOutlet()) {
            return null;
        }
        return context.level().getCapability(
            VaporCapabilities.VAPOR_CONSUMER,
            context.outletPos(),
            Direction.DOWN
        );
    }

    /**
     * 炼药锅正上方九格是否都被完整碰撞方块封闭。
     * 消费者自行处理排气路径，因为其输入结构可能占用这些格子。
     */
    public static boolean isOutletBlocked(VaporizationContext context) {
        if (!context.cauldron().canConnectOutlet()) {
            return false;
        }
        BlockPos center = context.outletPos();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos pos = center.offset(x, 0, z);
                if (!context.level().getBlockState(pos).isCollisionShapeFullBlock(context.level(), pos)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 单独处理气化，供不发布本体大锅事件的容器使用。 */
    public static void processFirstSource(VaporizationContext context) {
        IVaporConsumer consumer = findConsumer(context);
        boolean sealedOutlet = consumer == null
            ? isOutletBlocked(context)
            : consumer.sealsOutlet(context);
        for (VaporizationSource source : VaporizationSources.getSources()) {
            FluidStack available = context.topFluid();
            if (available.isEmpty()) return;
            int limit = consumer == null ? Integer.MAX_VALUE : consumer.intakeLimit(context);
            VaporizationOffer maximum = source.createOffer(context, available.copy(), limit);
            if (!isValidOffer(maximum, available, limit)) continue;

            VaporizationOffer offer = maximum;
            int accepted = simulateAcceptance(consumer, maximum.output(), context);
            if (sealedOutlet && accepted < maximum.output().amount()) {
                if (accepted <= 0) {
                    continue;
                }
                offer = source.createOffer(context, available.copy(), accepted);
                if (!isValidOffer(offer, available, accepted)) {
                    continue;
                }
                accepted = simulateAcceptance(consumer, offer.output(), context);
                if (accepted != offer.output().amount()) {
                    continue;
                }
            }

            if (!context.cauldron().vaporize(offer, IFluidHandler.FluidAction.SIMULATE)) {
                continue;
            }
            if (!context.cauldron().vaporize(offer, IFluidHandler.FluidAction.EXECUTE)) {
                AnvilcraftPlasticraft.LOGGER.error(
                    "Vaporization source {} could not commit its simulated fluids at {}",
                    source.id(),
                    context.cauldronPos()
                );
                return;
            }

            source.commit(context, offer);
            int delivered = 0;
            if (consumer != null && accepted > 0) {
                VaporStack delivery = offer.output().withAmount(accepted);
                delivered = Math.clamp(
                    consumer.receiveVapor(delivery, VaporAction.EXECUTE, context),
                    0,
                    delivery.amount()
                );
                if (delivered != delivery.amount() && sealedOutlet) {
                    AnvilcraftPlasticraft.LOGGER.error(
                        "Vapor consumer at {} accepted {} mB after simulating {} mB",
                        context.outletPos(),
                        delivered,
                        delivery.amount()
                    );
                }
            }
            if (!sealedOutlet && delivered < offer.output().amount()) {
                source.release(context, offer, offer.output().withAmount(offer.output().amount() - delivered));
            }
            return;
        }
    }

    private static int simulateAcceptance(
        @Nullable IVaporConsumer consumer,
        VaporStack vapor,
        VaporizationContext context
    ) {
        if (consumer == null || vapor.isEmpty()) return 0;
        return Math.clamp(
            consumer.receiveVapor(vapor, VaporAction.SIMULATE, context),
            0,
            vapor.amount()
        );
    }

    private static boolean isValidOffer(
        @Nullable VaporizationOffer offer,
        FluidStack available,
        int maxVapor
    ) {
        if (offer == null || offer.output().amount() > maxVapor) return false;
        FluidStack input = offer.input();
        return input.getAmount() <= available.getAmount()
            && FluidStack.isSameFluidSameComponents(input, available);
    }
}
