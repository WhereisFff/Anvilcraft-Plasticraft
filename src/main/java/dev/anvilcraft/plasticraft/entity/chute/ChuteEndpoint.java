package dev.anvilcraft.plasticraft.entity.chute;

import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.molding.bake.ChutePort;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.block.IItemSuctionContainer;
import dev.dubhe.anvilcraft.api.itemhandler.IItemHandlerHolder;
import dev.dubhe.anvilcraft.api.itemhandler.ItemHandlerUtil;
import dev.dubhe.anvilcraft.block.entity.BaseChuteBlockEntity;
import dev.dubhe.anvilcraft.block.entity.MagneticChuteBlockEntity;
import dev.dubhe.anvilcraft.block.entity.SimpleChuteBlockEntity;
import dev.dubhe.anvilcraft.block.entity.SimpleMagneticChuteBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 仅在一次输送中保留对端引用，容器实体移动或相邻方块换面后重新判定接触。 */
final class ChuteEndpoint implements ChuteDistribution.Outlet {
    private static final double EPSILON = 1e-7;
    private static final double GAP = 1 / 16d;
    private final ServerLevel level;
    private final MoldedChute chute;
    private final ChutePort port;
    private final Vec3 normal;
    private final List<Connection> connections = new ArrayList<>();
    private boolean blocked;

    ChuteEndpoint(ServerLevel level, MoldedChute chute, ChutePort port) {
        this.level = level;
        this.chute = chute;
        this.port = port;
        this.normal = port.normal();
        this.findContainers();
    }

    static boolean contacts(ChutePort port, AABB box) {
        return contacts(port, box, GAP);
    }

    private static boolean contacts(ChutePort port, AABB box, double depth) {
        // 切向要求重叠面积大于零，只有沿管口法线才容许一像素缝隙。
        Vec3 normal = port.normal();
        boolean aligned = normal.distanceToSqr(Vec3.atLowerCornerOf(port.face().getNormal())) < EPSILON * EPSILON;
        for (var section : port.sections()) {
            if (!section.bounds().expandTowards(normal.scale(depth + 2 * EPSILON)).deflate(EPSILON).intersects(box)) {
                continue;
            }
            if (aligned && section.u().distanceToSqr(Vec3.atLowerCornerOf(Direction.getNearest(section.u()).getNormal())
                .scale(section.u().length())) < EPSILON * EPSILON) {
                return true;
            }
            if (intersects(section, box, normal, depth)) {
                return true;
            }
        }
        return false;
    }

    static boolean connects(ChutePort outlet, ChutePort inlet) {
        var normal = outlet.normal();
        if (normal.dot(inlet.normal()) > -1 + EPSILON) {
            return false;
        }
        for (var a : outlet.sections()) {
            for (var b : inlet.sections()) {
                Vec3 offset = b.center().subtract(a.center());
                double gap = offset.dot(normal);
                if (gap < -EPSILON || gap > GAP + EPSILON) {
                    continue;
                }
                if (overlaps(a, b, offset, a.u()) && overlaps(a, b, offset, a.v())
                    && overlaps(a, b, offset, b.u()) && overlaps(a, b, offset, b.v())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean overlaps(ChutePort.Section a, ChutePort.Section b, Vec3 offset, Vec3 axis) {
        return Math.abs(offset.dot(axis)) < Math.abs(a.u().dot(axis)) + Math.abs(a.v().dot(axis))
            + Math.abs(b.u().dot(axis)) + Math.abs(b.v().dot(axis)) - EPSILON * axis.length();
    }

    // 斜口的外接盒会穿过管壁。沿两个盒子的面法线和棱叉积检查分离轴，保留亚像素开口。
    private static boolean intersects(ChutePort.Section area, AABB box, Vec3 normal, double depth) {
        Vec3 half = box.getMaxPosition().subtract(box.getCenter());
        Vec3 reach = normal.scale(depth / 2 + EPSILON);
        Vec3 offset = box.getCenter().subtract(area.center().add(reach));
        // 世界坐标的三根轴已经由外接盒检查过。
        for (Vec3 edge : List.of(area.u(), area.v(), normal)) {
            if (separated(area, reach, half, offset, edge)
                || separated(area, reach, half, offset, new Vec3(0, edge.z, -edge.y))
                || separated(area, reach, half, offset, new Vec3(-edge.z, 0, edge.x))
                || separated(area, reach, half, offset, new Vec3(edge.y, -edge.x, 0))) {
                return false;
            }
        }
        return true;
    }

    private static boolean separated(ChutePort.Section area, Vec3 reach, Vec3 half, Vec3 offset, Vec3 axis) {
        double radius = Math.abs(area.u().dot(axis)) + Math.abs(area.v().dot(axis)) + Math.abs(reach.dot(axis))
            + Math.abs(half.x * axis.x) + Math.abs(half.y * axis.y) + Math.abs(half.z * axis.z);
        return radius > 0 && Math.abs(offset.dot(axis)) >= radius - EPSILON * axis.length();
    }

    private void findContainers() {
        AABB contact = this.port.opening().expandTowards(this.normal.scale(GAP + 2 * EPSILON)).deflate(EPSILON);
        Direction side = this.port.face().getOpposite();
        var min = BlockPos.containing(contact.getMinPosition());
        var max = BlockPos.containing(contact.getMaxPosition());
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!contacts(this.port, new AABB(pos))) {
                continue;
            }
            if (!this.level.isLoaded(pos)) {
                this.blocked = true;
                continue;
            }
            var block = this.level.getBlockEntity(pos);
            if (block instanceof BondedEntityBlockEntity) {
                continue;
            }
            var handler = this.level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
            if (handler != null) {
                this.connections.add(new Connection(handler, block == null ? pos.immutable() : block));
            }
        }
        if (!this.connections.isEmpty()) {
            return;
        }
        for (var entry : BondedPlasticShapeIndex.interactionEntries(this.level, contact)) {
            if (!this.level.isLoaded(entry.anchor())
                || !(this.level.getBlockEntity(entry.anchor()) instanceof BondedEntityBlockEntity bonded)) {
                continue;
            }
            var target = bonded.getOrCreateRenderEntity();
            if (target instanceof UniversalPlasticEntity plastic) {
                if (plastic != this.chute.host()) {
                    this.addPlastic(plastic, side);
                }
            } else if (target != null && contacts(this.port, target.getBoundingBox())) {
                var items = bonded.getAutomationItemHandler(side);
                if (items != null) {
                    this.connections.add(new Connection(items, bonded));
                }
            }
        }
        for (var entity : this.level.getEntities(this.chute.host(), contact,
            entity -> entity.isAlive() && !(entity instanceof Player) && !(entity instanceof ItemEntity))) {
            if (entity instanceof UniversalPlasticEntity plastic) {
                this.addPlastic(plastic, side);
                continue;
            }
            if (!contacts(this.port, entity.getBoundingBox())) {
                continue;
            }
            var items = entity.getCapability(Capabilities.ItemHandler.ENTITY_AUTOMATION, side);
            if (items == null && entity instanceof IItemHandlerHolder holder) {
                items = holder.getItemHandler();
            }
            if (items == null && !(entity instanceof LivingEntity)) {
                items = entity.getCapability(Capabilities.ItemHandler.ENTITY, null);
            }
            if (items != null && items.getSlots() > 0) {
                this.connections.add(new Connection(items, entity));
            }
        }
    }

    private void addPlastic(UniversalPlasticEntity entity, Direction side) {
        if (entity.isMoldedChute()) {
            var other = entity.chute();
            var flow = other.layout();
            for (int index = 0; index < other.ports().size(); index++) {
                var opposite = ChuteLayout.worldPort(entity, other.ports().get(index));
                if (!connects(this.port, opposite)) {
                    continue;
                }
                // 两个出口相对或下游尚未磁化时，不能把另一根空管当成可抛出物品的空间。
                this.blocked = true;
                if (flow.inputs().contains(index)) {
                    this.connections.add(new Connection(other.inventory(), other));
                    break;
                }
            }
            return;
        }
        if (!contacts(this.port, entity.getBoundingBox())) {
            return;
        }
        var items = entity.getAutomationItemHandler(side);
        if (items != null) {
            this.connections.add(new Connection(items, entity));
        }
    }

    boolean receive() {
        var inventory = this.chute.inventory();
        boolean suction = this.connections.isEmpty();
        for (var connection : this.connections) {
            // 相连的塑料溜槽只由上游推送，避免下游主动抽取绕过均分。
            if (connection.target instanceof MoldedChute) {
                continue;
            }
            if (ItemHandlerUtil.importFromTarget(inventory, 64, stack -> true, connection.items)) {
                return true;
            }
            suction |= connection.target instanceof BlockEntity block
                && IItemSuctionContainer.allowsSuction(this.level, block.getBlockPos());
        }
        if (!suction || this.blocked) {
            return false;
        }
        boolean moved = false;
        AABB area = this.port.opening().expandTowards(this.normal).inflate(EPSILON);
        for (ItemEntity item : this.level.getEntitiesOfClass(ItemEntity.class, area, Entity::isAlive)) {
            ItemStack stack = item.getItem();
            if (stack.isEmpty() || this.chute.justEjected(item) || !contacts(this.port, item.getBoundingBox(), 1)) {
                continue;
            }
            var remaining = ItemHandlerHelper.insertItem(inventory, stack.copy(), false);
            if (remaining.getCount() < stack.getCount()) {
                if (remaining.isEmpty()) {
                    item.discard();
                } else {
                    item.setItem(remaining);
                }
                moved = true;
            }
            if (inventory.full()) {
                break;
            }
        }
        return moved;
    }

    @Override
    public boolean sharesStorage(Set<Object> targets) {
        for (var connection : this.connections) {
            if (!targets.add(connection.target)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int reserve(ItemStack resource, int amount, @Nullable List<ChuteDistribution.Reservation> reservations) {
        if (this.connections.isEmpty()) {
            return this.blocked ? 0 : this.eject(resource, amount, true);
        }
        for (var connection : this.connections) {
            int inserted = connection.reserve(resource, amount, reservations);
            if (inserted > 0) {
                return inserted;
            }
        }
        return 0;
    }

    @Override
    public int send(ItemStack resource, int amount) {
        if (this.connections.isEmpty()) {
            return this.blocked ? 0 : this.eject(resource, amount, false);
        }
        for (var connection : this.connections) {
            boolean empty = connection.emptyChute();
            int accepted = this.chute.inventory().transfer(resource, amount, stack ->
                stack.getCount() - ItemHandlerHelper.insertItem(connection.items, stack, false).getCount());
            if (accepted == 0) {
                continue;
            }
            if (empty) {
                connection.delay(this.level.getGameTime());
            }
            return accepted;
        }
        return 0;
    }

    private int eject(ItemStack resource, int amount, boolean simulate) {
        double radius = (Math.abs(this.normal.x) + Math.abs(this.normal.y) + Math.abs(this.normal.z)) / 8;
        Vec3 center = this.port.center().add(this.normal.scale(radius + EPSILON));
        if (!this.level.noCollision(this.chute.host(), AABB.ofSize(center, 0.25, 0.25, 0.25))) {
            return 0;
        }
        int limit = resource.getMaxStackSize();
        var inventory = this.chute.inventory();
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            if (ItemStack.isSameItemSameComponents(resource, inventory.getStackInSlot(slot))) {
                limit = Math.min(limit, inventory.getSlotLimit(slot));
                break;
            }
        }
        AABB area = this.port.opening().expandTowards(this.normal).inflate(0.125);
        for (ItemEntity nearby : this.level.getEntitiesOfClass(ItemEntity.class, area, Entity::isAlive)) {
            if (ItemStack.isSameItemSameComponents(resource, nearby.getItem())) {
                limit -= nearby.getItem().getCount();
            }
        }
        int dropping = Math.min(amount, limit);
        if (dropping <= 0 || simulate) {
            return Math.max(0, dropping);
        }
        return inventory.transfer(resource, dropping, stack -> {
            var item = new ItemEntity(this.level, center.x, center.y - 0.125, center.z, stack, 0, 0, 0);
            if (this.chute.host().isMagnetized()) {
                item.setDeltaMovement(this.normal.scale(MagneticChuteBlockEntity.getOutputSpeed(this.port.face()).length()));
            }
            item.setDefaultPickUpDelay();
            int count = stack.getCount();
            if (!this.level.addFreshEntity(item)) {
                return 0;
            }
            this.chute.track(item);
            return count;
        });
    }

    private record Connection(IItemHandler items, Object target) {
        private int reserve(ItemStack stack, int amount, @Nullable List<ChuteDistribution.Reservation> reservations) {
            if (reservations == null) {
                return amount - ItemHandlerHelper.insertItem(this.items, stack.copyWithCount(amount), true).getCount();
            }
            int accepted = 0;
            for (int slot = 0; slot < this.items.getSlots() && accepted < amount; slot++) {
                int reserved = this.reserved(slot, stack, reservations);
                if (reserved < 0) {
                    continue;
                }
                int request = Math.min(stack.getMaxStackSize(), amount - accepted + reserved);
                var remainder = this.items.insertItem(slot, stack.copyWithCount(request), true);
                int count = request - remainder.getCount() - reserved;
                if (count > 0) {
                    reservations.add(new ChuteDistribution.Reservation(this.target, slot, stack, count));
                    accepted += count;
                }
            }
            return accepted;
        }

        private int reserved(int slot, ItemStack stack, List<ChuteDistribution.Reservation> reservations) {
            int count = 0;
            for (var entry : reservations) {
                if (entry.target().equals(this.target) && entry.slot() == slot) {
                    if (!ItemStack.isSameItemSameComponents(entry.stack(), stack)) {
                        return -1;
                    }
                    count += entry.count();
                }
            }
            return count;
        }

        private boolean emptyChute() {
            return switch (this.target) {
                case BaseChuteBlockEntity chute -> chute.isEmpty();
                case SimpleChuteBlockEntity chute -> chute.isEmpty();
                case SimpleMagneticChuteBlockEntity chute -> chute.isEmpty();
                case MoldedChute chute -> chute.inventory().isEmpty();
                default -> false;
            };
        }

        private void delay(long tick) {
            int delay = AnvilCraft.CONFIG.machines.chuteMaxCooldown;
            switch (this.target) {
                case BaseChuteBlockEntity chute -> chute.setCooldown(delay - (chute.getTickedGameTime() >= tick ? 1 : 0));
                case SimpleChuteBlockEntity chute -> chute.setCooldown(delay - (chute.getTickedGameTime() >= tick ? 1 : 0));
                case SimpleMagneticChuteBlockEntity chute -> chute.setCooldown(delay - (chute.getTickedGameTime() >= tick ? 1 : 0));
                case MoldedChute chute -> chute.delay(tick);
                default -> {
                    // 普通容器不需要溜槽冷却。
                }
            }
        }
    }
}
