package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class ImprintRim {
    private ImprintRim() {
    }

    static List<Edge> boundaries(List<Area> areas, List<Neighbor> neighbors) {
        Map<Double, TreeMap<Double, Transition>> vertical = new TreeMap<>();
        Map<Double, TreeMap<Double, Transition>> horizontal = new TreeMap<>();
        for (Area area : areas) {
            add(vertical, area.x(), area.y(), area.endY(), -1, area.color());
            add(vertical, area.endX(), area.y(), area.endY(), 1, area.color());
            add(horizontal, area.y(), area.x(), area.endX(), -1, area.color());
            add(horizontal, area.endY(), area.x(), area.endX(), 1, area.color());
        }
        // 同张墙纸在格界两侧的边方向相反，相互抵消。孔洞和没有相邻裁片的部分留下侧面。
        for (Neighbor neighbor : neighbors) {
            for (Area area : neighbor.areas) {
                switch (neighbor.side) {
                    case LEFT -> {
                        if (area.endX() == ImprintTile.SIZE) {
                            add(vertical, 0, area.y(), area.endY(), 1, area.color());
                        }
                    }
                    case RIGHT -> {
                        if (area.x() == 0) {
                            add(vertical, ImprintTile.SIZE, area.y(), area.endY(), -1, area.color());
                        }
                    }
                    case TOP -> {
                        if (area.endY() == ImprintTile.SIZE) {
                            add(horizontal, 0, area.x(), area.endX(), 1, area.color());
                        }
                    }
                    case BOTTOM -> {
                        if (area.y() == 0) {
                            add(horizontal, ImprintTile.SIZE, area.x(), area.endX(), -1, area.color());
                        }
                    }
                }
            }
        }
        List<Edge> result = new ArrayList<>();
        collect(result, vertical, Side.LEFT, Side.RIGHT);
        collect(result, horizontal, Side.TOP, Side.BOTTOM);
        return result;
    }

    private static void add(Map<Double, TreeMap<Double, Transition>> lines, double line, double start, double end, int sign, int color) {
        var vertices = lines.computeIfAbsent(line, ignored -> new TreeMap<>());
        vertices.merge(start, new Transition(sign, color), Transition::combine);
        vertices.merge(end, new Transition(-sign, color), Transition::combine);
    }

    private static void collect(List<Edge> result, Map<Double, TreeMap<Double, Transition>> lines, Side negative, Side positive) {
        lines.forEach((line, vertices) -> {
            double start = 0;
            int winding = 0;
            int color = 0;
            for (var vertex : vertices.entrySet()) {
                Transition transition = vertex.getValue();
                if (transition.winding == 0 && transition.colors == 0) {
                    continue;
                }
                if (winding < 0 && line != ImprintTile.SIZE) {
                    result.add(new Edge(negative, line, start, vertex.getKey(), color));
                } else if (winding > 0 && line != 0) {
                    result.add(new Edge(positive, line, start, vertex.getKey(), color));
                }
                winding += transition.winding;
                color ^= transition.colors;
                start = vertex.getKey();
            }
        });
    }

    // 每段颜色在进入和离开时各翻转一次。内部边两侧抵消，外边只留下紧邻该边的像素颜色。
    private record Transition(int winding, int colors) {
        Transition combine(Transition other) {
            return new Transition(this.winding + other.winding, this.colors ^ other.colors);
        }
    }

    record Neighbor(Side side, List<Area> areas) {
    }

    record Edge(Side side, double line, double start, double end, int color) {
        Vec3 point(ImprintTile tile, double coordinate, double depth) {
            return this.side == Side.LEFT || this.side == Side.RIGHT
                ? tile.point(this.line, coordinate, depth)
                : tile.point(coordinate, this.line, depth);
        }

        Vec3[] wall(ImprintTile tile, double top, double bottom) {
            Vec3 a = point(tile, this.start, top);
            Vec3 b = point(tile, this.end, top);
            Vec3 c = point(tile, this.end, bottom);
            Vec3 d = point(tile, this.start, bottom);
            if (this.side == Side.LEFT || this.side == Side.BOTTOM) {
                return new Vec3[]{d, c, b, a};
            }
            return new Vec3[]{a, b, c, d};
        }
    }

    enum Side {
        LEFT, RIGHT, TOP, BOTTOM;

        Direction direction(Direction face) {
            return switch (this) {
                case LEFT -> ImprintTile.right(face).getOpposite();
                case RIGHT -> ImprintTile.right(face);
                case TOP -> ImprintTile.down(face).getOpposite();
                case BOTTOM -> ImprintTile.down(face);
            };
        }
    }
}
