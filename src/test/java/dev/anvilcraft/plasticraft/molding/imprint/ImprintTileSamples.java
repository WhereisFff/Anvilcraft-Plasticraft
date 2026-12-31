package dev.anvilcraft.plasticraft.molding.imprint;

import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;

import java.util.List;
import java.util.UUID;

/** 让客户端测试使用与放置逻辑相同的裁片构造入口。 */
public final class ImprintTileSamples {
    private ImprintTileSamples() {
    }

    public static ImprintedSurfaces surfaces(List<ImprintTile> tiles) {
        return new ImprintedSurfaces(tiles);
    }

    public static ImprintTile tile(BlockPos pos, Direction face, boolean wallpaper,
                                   PlasticMaterial material, List<ImprintTile.Area> areas) {
        return tile(pos, face, 1, wallpaper, material, areas);
    }

    public static ImprintTile tile(BlockPos pos, Direction face, double depth, boolean wallpaper,
                                   PlasticMaterial material, List<ImprintTile.Area> areas) {
        return new ImprintTile(pos, pos, new UUID(pos.asLong(), face.ordinal()), face, depth, wallpaper, material, DyeColor.WHITE, areas);
    }
}
