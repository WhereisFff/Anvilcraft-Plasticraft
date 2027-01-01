package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.lib.v2.rendering.preview.level.SandboxRenderLevel;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.item.ClearPlasticBlockItem;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CauldronPlacementPreviewTest {
    private final SandboxRenderLevel level = new SandboxRenderLevel(ClientTestRegistries.ACCESS);
    private final ItemStack cauldron = MoldedPlasticDemoItemStacks.product(PlasticMaterial.CLEAR, MoldingProductTypes.CAULDRON_ID)
        .orElseThrow();

    @BeforeAll
    static void bindPreviewComponents() {
        // 单元测试没有加载世界数据包，预览涉及的物品和流体需要先绑定基础组件。
        for (var fluid : List.of(PlasticMaterial.UNIVERSAL.melt(), PlasticMaterial.CLEAR.melt(), Fluids.WATER)) {
            var holder = BuiltInRegistries.FLUID.get(BuiltInRegistries.FLUID.getKey(fluid)).orElseThrow();
            if (!holder.areComponentsBound()) {
                holder.bindComponents(DataComponentMap.EMPTY);
            }
        }
        for (var item : List.of(PlasticMaterial.CLEAR.productBlock().asItem(), Items.IRON_INGOT)) {
            var holder = BuiltInRegistries.ITEM.get(BuiltInRegistries.ITEM.getKey(item)).orElseThrow();
            if (!holder.areComponentsBound()) {
                holder.bindComponents(DataComponents.COMMON_ITEM_COMPONENTS);
            }
        }
    }

    private ClearPlasticEntity preview(ItemStack stack) {
        var hit = new BlockHitResult(new Vec3(0.5, 64, 0.5), Direction.UP, new BlockPos(0, 63, 0), false);
        var item = assertInstanceOf(ClearPlasticBlockItem.class, stack.getItem());
        return assertInstanceOf(ClearPlasticEntity.class, item.createPlacementEntity(level, null, stack, hit));
    }

    @Test
    void castBowlKeepsAnOpenRimAtFullAndPartialHeight() {
        var model = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.CAULDRON_ID).withElements(List.of(
            MoldingElement.cube("锅体", MoldingVec3.ZERO, new MoldingVec3(48, 16, 48)),
            MoldingElement.cube("内腔", new MoldingVec3(1, 16, 1), new MoldingVec3(47, 1, 47))
        ));
        var baked = MoldingModelBaker.bake(model);
        for (var material : List.of(PlasticMaterial.UNIVERSAL, PlasticMaterial.CLEAR)) {
            for (int amount : List.of(8000, 9216)) {
                var product = MoldedPlasticData.manufacture(model, baked, new FluidStack(material.melt(), amount), amount);
                var ops = ClientTestRegistries.ACCESS.createSerializationContext(NbtOps.INSTANCE);
                var saved = MoldedPlasticData.CODEC.encodeStart(ops, product).getOrThrow();
                var loaded = MoldedPlasticData.CODEC.parse(ops, saved).getOrThrow();
                var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), ClientTestRegistries.ACCESS, ConnectionType.NEOFORGE);
                try {
                    MoldedPlasticData.STREAM_CODEC.encode(buffer, loaded);
                    assertEquals(product, MoldedPlasticData.STREAM_CODEC.decode(buffer));
                    assertFalse(buffer.isReadable());
                } finally {
                    buffer.release();
                }
                assertEquals(MoldingProductTypes.LARGE_CAULDRON_ID, product.finalType());
                double top = amount * 4d / (48 * 48);
                double rim = 0;
                double floor = 0;
                for (var face : product.surfaceMesh()) {
                    if (face.normal().y() == 1) {
                        double area = face.third().subtract(face.first()).cross(face.fourth().subtract(face.second())).y() / 2;
                        if (Math.abs(face.first().y() - top) < 1e-7) {
                            rim += area;
                        } else {
                            assertEquals(1, face.first().y(), 1e-7);
                            floor += area;
                        }
                    }
                }
                assertEquals(48 * 48 - 46 * 46, rim, 1e-6);
                assertEquals(46 * 46, floor, 1e-6);
                for (var hull : product.collisionHulls()) {
                    assertFalse(MoldingModelBaker.convexHullIntersectsCell(hull, 24, 5, 24));
                }
                assertTrue(product.collisionHulls().stream().anyMatch(h -> MoldingModelBaker.convexHullIntersectsCell(h, 24, 0, 24)));
            }
        }
    }

    @Test
    void equalCellCountsKeepFullAndPartialCastsSeparate() {
        var model = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("外壳", MoldingVec3.ZERO, new MoldingVec3(16, 16, 16)),
            MoldingElement.cube("内腔", new MoldingVec3(1, 16, 1), new MoldingVec3(15, 1, 15))
        ));
        var baked = MoldingModelBaker.bake(model);
        var melt = new FluidStack(PlasticMaterial.CLEAR.melt(), 1024);
        var full = MoldedPlasticData.manufacture(model, baked, melt, melt.getAmount());
        int amount = full.volumeMask().volume() / 4;
        var partial = MoldedPlasticData.manufacture(model, baked, melt, amount);
        assertEquals(full.volumeMask().volume(), partial.volumeMask().volume());
        assertEquals(1, full.surfaceBounds().maxY, 1e-7);
        assertEquals(1, full.geometry().collisionShape().bounds().maxY, 1e-7);
        double height = amount / 1024d;
        assertEquals(height, partial.surfaceBounds().maxY, 1e-7);
        assertEquals(height, partial.geometry().collisionShape().bounds().maxY, 1e-7);
    }

    @Test
    void emptyCauldronUsesItsMoldedShape() {
        var entity = preview(cauldron);
        assertTrue(entity.isMoldedCauldron());
        assertEquals(MoldedPlasticData.get(cauldron).orElseThrow().geometry(), entity.plasticraft$getGeometry());
        assertTrue(entity.getSyncedFluids().isEmpty());
    }

    @Test
    void creativeModelsKeepTranslatedOpeningsAndFootCutouts() {
        var feet = MoldedPlasticData.get(cauldron).orElseThrow().volumeMask();
        for (int x : List.of(16, 31)) {
            for (int z : List.of(16, 31)) {
                assertTrue(feet.get(x, 16, z));
                assertFalse(feet.get(x < 24 ? 19 : 28, 16, z < 24 ? 19 : 28));
            }
        }
        assertTrue(feet.get(24, 19, 24));
        assertFalse(feet.get(24, 20, 24));
        var chute = MoldedPlasticDemoItemStacks.product(PlasticMaterial.CLEAR, MoldingProductTypes.CHUTE_ID).orElseThrow();
        var tube = MoldedPlasticData.get(chute).orElseThrow().volumeMask();
        for (int y = 16; y < 32; y++) {
            assertFalse(tube.get(24, y, 24));
        }
        assertTrue(tube.get(18, 30, 24));
        assertFalse(tube.get(18, 31, 24));
    }

    @Test
    void creativeSidesKeepTheirFullTextureAfterPlacement() {
        int checked = 0;
        for (var stack : MoldedPlasticDemoItemStacks.creativeProducts(PlasticMaterial.CLEAR)) {
            var product = MoldedPlasticData.get(stack);
            if (product.isEmpty()) {
                continue;
            }
            var type = product.orElseThrow().finalType();
            if (!MoldingProductTypes.isChute(type) && !MoldingProductTypes.isCauldron(type)) {
                continue;
            }
            var placed = preview(stack).getMoldedData().orElseThrow();
            checked++;
            assertEquals(product.orElseThrow().surfaceMesh(), placed.surfaceMesh());
            var exposed = MoldingModelBaker.manufacture(placed.volumeMask(), List.of()).surfaceMesh();
            double area = exposed.stream().mapToDouble(face -> Math.sqrt(face.second().subtract(face.first())
                .cross(face.fourth().subtract(face.first())).lengthSquared())).sum();
            assertEquals(area, placed.plasticSurfaces().stream().mapToInt(face -> face.pixelWidth() * face.pixelHeight()).sum());
            for (var face : placed.surfaceMesh()) {
                assertTrue(face.second().subtract(face.first()).cross(face.fourth().subtract(face.first())).dot(face.normal()) > 0);
            }
            var core = MoldingModelBaker.hullSurfaces(placed.collisionHulls());
            assertEquals(placed.collisionHulls().size() * 6, core.size());
            for (var side : Direction.Plane.HORIZONTAL) {
                if (MoldingProductTypes.isChute(type)) {
                    checkSide(placed, side, 12, 16, 28);
                    checkSide(placed, side, 16, 28, 32);
                } else {
                    checkSide(placed, side, 16, 19, 32);
                }
            }
        }
        assertEquals(2, checked);
    }

    private static void checkSide(MoldedPlasticData data, Direction side, int width, int bottom, int top) {
        boolean alongX = side.getStepX() != 0;
        var faces = data.plasticSurfaces().stream().filter(face -> {
            var normal = face.normal();
            if (normal.x() != side.getStepX() || normal.z() != side.getStepZ()) {
                return false;
            }
            var point = face.vertices().getFirst();
            double plane = alongX ? point.x() : point.z();
            int sign = side.getStepX() + side.getStepZ();
            return plane == 24 + sign * width / 2 && face.vertices().stream().anyMatch(v -> v.y() > bottom)
                && face.vertices().stream().anyMatch(v -> v.y() < top);
        }).toList();
        String label = data.name() + " " + side;
        assertEquals(1, faces.size(), label);
        assertEquals(width, faces.getFirst().pixelWidth(), label);
        assertEquals(top - bottom, faces.getFirst().pixelHeight(), label);
        assertTrue(faces.getFirst().vertices().stream().allMatch(v -> Math.abs((alongX ? v.z() : v.x()) - 24) * 2 == width
            && (v.y() == bottom || v.y() == top)), label);
    }

    @Test
    void initialContentsAreVisibleAndCanBeCleared() {
        var filled = cauldron.copy();
        var contents = new MoldedPlasticContents(List.of(new MoldedPlasticContents.StoredItem(0, new ItemStack(Items.IRON_INGOT))),
            List.of(new FluidStack(Fluids.WATER, 500)));
        MoldedPlasticData.set(filled, MoldedPlasticData.get(filled).orElseThrow().withContents(contents));
        var entity = preview(filled);
        assertTrue(entity.getSyncedItemInSlot(0).is(Items.IRON_INGOT));
        assertEquals(500, entity.getSyncedFluids().getFirst().getAmount());
        assertEquals(500, entity.getMoldedData().orElseThrow().contents().fluids().getFirst().getAmount());

        var replica = new ClearPlasticEntity(PlasticraftEntities.CLEAR_PLASTIC.get(), level);
        var initial = entity.getEntityData().packDirty();
        assertNotNull(initial);
        replica.getEntityData().assignValues(initial);
        assertEquals(500, replica.getMoldedData().orElseThrow().contents().fluids().getFirst().getAmount());

        entity.setDropStack(cauldron);
        assertTrue(entity.getSyncedItemInSlot(0).isEmpty());
        assertTrue(entity.getMoldedData().orElseThrow().contents().fluids().isEmpty());
        var update = entity.getEntityData().packDirty();
        assertNotNull(update);
        replica.getEntityData().assignValues(update);
        assertTrue(replica.getMoldedData().orElseThrow().contents().fluids().isEmpty());
    }
}
