package dev.anvilcraft.plasticraft.molding.imprint;

import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 让客户端测试使用与放置逻辑相同的裁片构造入口。 */
public final class ImprintTileSamples {
    private ImprintTileSamples() {
    }

    public static ImprintedSurfaces surfaces(List<ImprintTile> tiles) {
        return new ImprintedSurfaces(tiles);
    }

    public static int previewCells(ImprintPlacement.Frame frame, ImprintPlacement.Print print) {
        return ImprintPlacement.split(frame, print.mask()).size();
    }

    public static List<ImprintTile> place(ImprintPlacement.Print print) {
        var pattern = print.pattern();
        var frame = new ImprintPlacement.Frame(new BlockPos(8, 8, 8), Direction.UP,
            (16 - pattern.width()) / 2d, (16 - pattern.height()) / 2d, 1);
        var tiles = new ArrayList<ImprintTile>();
        var sheet = new UUID(0, 1);
        ImprintPlacement.split(frame, print).forEach((pos, areas) -> tiles.add(new ImprintTile(pos, frame.pos(),
            sheet, frame.face(), frame.depth(), false, PlasticMaterial.UNIVERSAL, DyeColor.WHITE, areas)));
        return List.copyOf(tiles);
    }

    public static EntitySticker paint(StickerSurface surface, ImprintPlacement.Print print) {
        var plane = new EntitySticker.Plane(new Vec3(0, 1, 0), 1);
        return surface.place(plane, new EntitySticker.Point(0.5, 0.5), print, PlasticMaterial.UNIVERSAL, DyeColor.WHITE);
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
