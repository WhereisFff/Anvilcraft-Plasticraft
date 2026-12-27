package dev.anvilcraft.plasticraft.entity;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Lifecycle;
import dev.anvilcraft.lib.v2.rendering.preview.level.SandboxRenderLevel;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondLink;
import dev.anvilcraft.plasticraft.entity.adhesive.EntityBondState;
import dev.anvilcraft.plasticraft.init.PlasticraftAttachments;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientHeadCarryTest {
    private static final RegistryAccess REGISTRIES = registries();
    private final SandboxRenderLevel level = new SandboxRenderLevel(REGISTRIES);
    private Player player;
    private UniversalPlasticEntity load;
    private Vec3 offset;
    private boolean local;

    @BeforeEach
    void prepareFlight() {
        player = new Player(level, BlockPos.ZERO, 0, new GameProfile(UUID.randomUUID(), "carrier")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return true;
            }

            @Override
            public boolean isLocalPlayer() {
                return local;
            }
        };
        player.moveTo(8, 64, 8);
        player.getAbilities().flying = true;
        level.addEntity(player);
        load = block();
        offset = new Vec3(0.125, player.getBbHeight() + load.getY() - load.getBoundingBox().minY, -0.25);
        load.moveTo(player.position().add(offset));
        level.addEntity(load);
    }

    private void confirmContact() {
        receiveContact(contactBlock());
    }

    private UniversalPlasticEntity contactBlock() {
        var server = block();
        server.moveTo(player.position().add(offset));
        server.getEntityData().packDirty();
        server.observeHeadCarry(player, server);
        return server;
    }

    private void receivePosition(Vec3 pos) {
        load.lerpTo(pos.x, pos.y, pos.z, 0, 0, 3);
    }

    private void receiveContact(UniversalPlasticEntity server) {
        var update = server.getEntityData().packDirty();
        assertNotNull(update);
        receivePosition(server.position());
        load.getEntityData().assignValues(update);
    }

    private UniversalPlasticEntity block() {
        return new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), level) {
            @Override
            protected ItemStack createDefaultDropStack() {
                return ItemStack.EMPTY;
            }
        };
    }

    @Test
    void everyFrameTracksTheCarrierEvenWhenTheLoadTicksFirst() {
        confirmContact();
        for (int tick = 0; tick < 24; tick++) {
            Vec3 delta = new Vec3(tick % 3 == 0 ? 1.6 : -0.8, tick % 2 == 0 ? 0.65 : 0, tick % 4 < 2 ? -0.85 : 0.85);
            receivePosition(load.position().add(-1, -0.3, 1));
            advance(tick, delta, tick % 4 < 2);
            assertAligned(tick);
        }
    }

    private void assertAligned(int tick) {
        var previous = new Vec3(load.xOld, load.yOld, load.zOld);
        for (float frame : new float[]{0, 0.25f, 0.5f, 0.75f, 1}) {
            Vec3 expected = player.getPosition(frame).add(offset);
            String when = "第 " + tick + " 刻，渲染进度 " + frame;
            assertEquals(0, expected.distanceTo(load.getPosition(frame)), 1e-6, "透明渲染和选取框滞后 " + when);
            assertEquals(0, expected.distanceTo(previous.lerp(load.position(), frame)), 1e-6, "实体渲染滞后 " + when);
        }
    }

    @Test
    void catchFallingBlockWhileAlreadyFlying() {
        catchInFlight(true);
    }

    @Test
    void remotePlayerCatchesFallingBlockInFlight() {
        catchInFlight(false);
    }

    private void catchInFlight(boolean local) {
        Vec3 flight = new Vec3(0, 0, 0.7);
        Vec3 contact = player.position().add(flight).add(offset);
        load.moveTo(contact.add(0, 1.1, 0));
        receivePosition(contact.add(0, 0.35, 0));
        advance(0, flight, local);
        assertTrue(load.getBoundingBox().minY > player.getBoundingBox().maxY);

        // 接触包到达时，客户端仍在插值此前的下落轨迹。之后每刻的位置包都比本地飞行慢一步。
        confirmContact();
        assertAligned(0);
        for (int tick = 1; tick <= 12; tick++) {
            if (tick > 1) {
                receivePosition(player.position().add(offset));
            }
            advance(tick, flight, local);
            assertAligned(tick);
        }
    }

    @Test
    void contactCanArriveAfterFlyingAhead() {
        var server = contactBlock();
        load.moveTo(server.position().add(0, 0.8, 0));
        advance(0, new Vec3(1.2, 0.25, 0), true);
        receiveContact(server);
        assertAligned(0);
        advance(1, new Vec3(0.9, 0.45, -0.6), true);
        assertAligned(1);
    }

    @Test
    void normalDescentWhileWaitingForContactKeepsTheBlock() {
        var server = contactBlock();
        load.moveTo(server.position().add(0, 0.8, 0));
        Vec3 flight = new Vec3(0.6, -0.11, 0);
        for (int tick = 0; tick < 3; tick++) {
            advance(tick, flight, true);
        }
        receiveContact(server);
        for (int tick = 3; tick < 12; tick++) {
            receivePosition(server.position().add(flight.scale(tick - 2)));
            advance(tick, flight, true);
            assertEquals(player.getX() + offset.x, load.getX(), 1e-6, "缓降时把累计落差当成俯冲，飞行第 " + tick + " 刻");
            assertTrue(load.getBoundingBox().minY >= player.getBoundingBox().maxY - 1e-6);
        }
    }

    @Test
    void takeOffAfterCatchingOnTheGround() {
        player.getAbilities().flying = false;
        player.setOnGround(true);
        load.moveTo(player.position().add(offset).add(0, 0.8, 0));
        confirmContact();
        advance(0, new Vec3(0.28, 0, 0), true);
        assertAligned(0);
        player.setOnGround(false);
        player.getAbilities().flying = true;
        advance(1, new Vec3(1.2, 0.65, 0), true);
        assertAligned(1);
    }

    @Test
    void lateContactDoesNotReattachAfterDivingAway() {
        var server = contactBlock();
        load.moveTo(server.position().add(0, 0.8, 0));
        advance(0, new Vec3(1.2, -1.25, 0), true);
        receiveContact(server);
        advance(1, new Vec3(1.2, 0, 0), true);
        assertEquals(server.getX(), load.getX(), 1e-6, "已俯冲飞出，迟到的接触包重新吸附制品");
        assertTrue(load.getBoundingBox().minY > player.getBoundingBox().maxY);
    }

    @Test
    void passengerOnBondedProductUsesTheSameInterpolationInterval() {
        confirmContact();
        var seat = block();
        Vec3 gap = new Vec3(1, 0, 0);
        seat.moveTo(load.position().add(gap));
        level.addEntity(seat);
        load.setData(PlasticraftAttachments.ENTITY_BONDS, new EntityBondState(load.getUUID(), load.getId(), Vec3.ZERO, false,
            List.of(new EntityBondLink(Direction.EAST, seat.getUUID(), seat.getId(), Direction.WEST))));
        seat.setData(PlasticraftAttachments.ENTITY_BONDS, new EntityBondState(load.getUUID(), load.getId(), gap, false,
            List.of(new EntityBondLink(Direction.WEST, load.getUUID(), load.getId(), Direction.EAST))));
        var passenger = new ArmorStand(EntityType.ARMOR_STAND, level);
        assertTrue(passenger.startRiding(seat, true));
        seat.positionRider(passenger);
        Vec3 seatOffset = passenger.position().subtract(seat.position());
        for (int tick = 0; tick < 4; tick++) {
            tickProduct(seat);
            passenger.setOldPosAndRot();
            passenger.tickCount++;
            seat.positionRider(passenger);
            advance(tick, new Vec3(-0.85, 0.4, 1.2), false);
            for (float frame : new float[]{0, 0.5f, 1}) {
                Vec3 expected = player.getPosition(frame).add(offset).add(gap);
                assertEquals(0, expected.distanceTo(seat.getPosition(frame)), 1e-6, "胶合从件与主件不同步");
                assertEquals(0, expected.add(seatOffset).distanceTo(passenger.getPosition(frame)), 1e-6, "乘客与座位不同步");
            }
        }
    }

    @Test
    void descentOpensAGapAndRisingClosesIt() {
        confirmContact();
        double start = load.getY();
        advance(0, new Vec3(1.2, -0.16, 0), true);
        assertTrue(load.getY() < start && load.getY() > player.getY() + offset.y);
        assertEquals(player.getX() + offset.x, load.getX(), 1e-6);
        advance(1, new Vec3(-0.6, 0.5, 0), true);
        assertEquals(0, player.position().add(offset).distanceTo(load.position()), 1e-6);
    }

    @Test
    void localDiveReleasesTheLoad() {
        diveAndRise(true);
    }

    @Test
    void remoteDiveReleasesTheLoad() {
        diveAndRise(false);
    }

    @Test
    void remotePlayerCanFlyOutAfterDescendingVertically() {
        confirmContact();
        Vec3 before = load.position();
        advance(0, new Vec3(0, -1.25, 0), false);
        advance(1, new Vec3(1.5, 0, 0), false);
        advance(2, new Vec3(1.5, 1.25, 0), false);
        assertEquals(before.x, load.getX(), 1e-6, "从下沿横向飞出后制品仍被牵引");
    }

    @Test
    void remotePlayerCanCatchTheLoadAfterVerticalSeparation() {
        confirmContact();
        advance(0, new Vec3(0, -1.25, 0), false);
        advance(1, new Vec3(0, 1.25, 0), false);
        advance(2, new Vec3(1.2, 0, -0.65), false);
        assertEquals(0, player.position().add(offset).distanceTo(load.position()), 1e-6);
    }

    private void diveAndRise(boolean local) {
        confirmContact();
        Vec3 before = load.position();
        advance(0, new Vec3(0, -1.25, 1.4), local);
        advance(1, new Vec3(0, 1.25, 1.4), local);
        assertEquals(before.z, load.getZ(), 1e-6, "俯冲后旧的托举记录把制品拉了回来");
    }

    private void advance(int tick, Vec3 delta, boolean local) {
        this.local = local;
        ((ClientLevel.ClientLevelData) level.getLevelData()).setGameTime(tick);
        boolean loadFirst = tick % 2 == 0;
        if (loadFirst) {
            tickProduct(load);
        }
        player.setOldPosAndRot();
        player.tickCount++;
        Vec3 next = player.position().add(delta);
        if (local) {
            player.move(MoverType.SELF, delta);
        } else {
            // 远端玩家的位置由原版插值推进，绕过本地移动碰撞。
            player.setPos(next);
        }
        if (!loadFirst) {
            tickProduct(load);
        }
        EventHooks.fireLevelTickPre(level, () -> true);
        assertEquals(0, player.position().distanceTo(next), 1e-6, "第 " + tick + " 刻玩家移动被阻挡");
    }

    private static void tickProduct(UniversalPlasticEntity product) {
        assertFalse(EventHooks.fireEntityTickPre(product).isCanceled());
        product.setOldPosAndRot();
        product.tickCount++;
        product.tick();
        EventHooks.fireEntityTickPost(product);
    }

    private static RegistryAccess registries() {
        var lookup = VanillaRegistries.createLookup();
        return new RegistryAccess.ImmutableRegistryAccess(List.of(
            copy(lookup, Registries.DIMENSION_TYPE), copy(lookup, Registries.BIOME), copy(lookup, Registries.DAMAGE_TYPE)
        ));
    }

    private static <T> Registry<T> copy(HolderLookup.Provider lookup, ResourceKey<Registry<T>> key) {
        var registry = new MappedRegistry<>(key, Lifecycle.stable());
        lookup.lookupOrThrow(key).listElements().forEach(entry -> Registry.register(registry, entry.key(), entry.value()));
        return registry.freeze();
    }
}
