package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateAccess;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.MoldedPlasticCrateOpenPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CratePanelTest {
    @Test
    void resinRemainsDistinctFromWhitePlasticWhenOpeningACrate() {
        Fluids.EMPTY.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get().builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        PlasticMaterial.UNIVERSAL.melt().builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        var resin = MoldedPlasticDemoItemStacks.resinCrate();
        int capacity = MoldingProductTypes.capacityFor(MoldingProductTypes.CRATE_ID, resin.cavityMask().volume());
        var plastic = resin.withFunction(MoldingProductTypes.CRATE_ID, capacity, resin.cavityMask())
            .withMaterial(new FluidStack(PlasticMaterial.UNIVERSAL.melt(), 1));
        assertTrue(open(resin).material().isEmpty());
        assertEquals(Optional.of(PlasticMaterial.UNIVERSAL), open(plastic).material());
    }

    private static MoldedPlasticCrateOpenPacket open(MoldedPlasticData data) {
        var packet = new MoldedPlasticCrateOpenPacket(BlockPos.ZERO, Component.literal("example"),
            Optional.ofNullable(MoldedPlasticCrateAccess.panelMaterial(data)), DyeColor.WHITE);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            MoldedPlasticCrateOpenPacket.STREAM_CODEC.encode(buffer, packet);
            var received = MoldedPlasticCrateOpenPacket.STREAM_CODEC.decode(buffer);
            assertEquals(packet, received);
            assertFalse(buffer.isReadable());
            return received;
        } finally {
            buffer.release();
        }
    }
}
