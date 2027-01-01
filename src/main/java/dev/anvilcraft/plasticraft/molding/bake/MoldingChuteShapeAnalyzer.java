package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker.ElementGeometry;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;

/** 先封住各截面上被管壁包围的空格，再从外侧排除弯头和分叉以外的空气。 */
public final class MoldingChuteShapeAnalyzer {
    private static final MoldingFaceDirection[] FACES = MoldingFaceDirection.values();

    private MoldingChuteShapeAnalyzer() {
    }

    static MoldingFunctionalAnalysis analyze(
        EditableMoldingModel model, MoldingVolumeMask walls, Set<MoldingBarrierFace> barriers,
        MoldingFunctionalAnalysis original, List<ElementGeometry> elements
    ) {
        var result = analyzeGrid(model, walls, barriers, original);
        var exact = ChutePlanes.exact(elements, result.chutePorts());
        if (exact.isEmpty() || exact.get().stream().mapToInt(port -> port.sections().size()).sum() > ChutePort.MAX_PARTS) {
            return result;
        }
        var ports = exact.get();
        for (var port : ports) {
            var bounds = port.opening();
            if (bounds.minX < -1e-7 || bounds.minY < -1e-7 || bounds.minZ < -1e-7
                || bounds.maxX * 16 > walls.sizeX() + 1e-7 || bounds.maxY * 16 > walls.sizeY() + 1e-7
                || bounds.maxZ * 16 > walls.sizeZ() + 1e-7) {
                return result;
            }
        }
        return result.withChute(result.cavityMask(), ports);
    }

    public static MoldingFunctionalAnalysis analyzeClipped(
        EditableMoldingModel model, MoldingVolumeMask walls, Set<MoldingBarrierFace> barriers,
        MoldingFunctionalAnalysis original, MoldingFunctionalAnalysis complete, double cutY
    ) {
        var result = analyzeGrid(model, walls, barriers, original);
        var ports = complete.chutePorts();
        // 只削去外壁的尖角时，斜口仍保持原来的平面与编号。
        if (ports.size() >= 2 && ports.stream().allMatch(port -> port.opening().maxY * 16 <= cutY + 1e-7)
            && complete.cavityMask().bounds().map(bounds -> bounds.maxY() + 1 <= cutY).orElse(false)) {
            return result.withChute(result.cavityMask(), ports);
        }
        List<ChutePort> clipped = new ArrayList<>();
        for (var port : result.chutePorts()) {
            if (port.face() == Direction.UP && Math.abs(port.center().y * 16 - cutY) <= 0.5 + 1e-7) {
                double offset = cutY / 16 - port.center().y;
                clipped.add(port.transform(Direction.UP, point -> point.add(0, offset, 0)));
            } else {
                clipped.add(port);
            }
        }
        return result.withChute(result.cavityMask(), clipped);
    }

    private static MoldingFunctionalAnalysis analyzeGrid(
        EditableMoldingModel model, MoldingVolumeMask walls, Set<MoldingBarrierFace> barriers, MoldingFunctionalAnalysis original
    ) {
        var result = channel(walls, barriers);
        if (!result.ports().isEmpty()) {
            return original.withChute(result.mask(), result.ports());
        }
        // 反向立方体也可以直接作为管壁。只有实心并集不通时，才尝试一次性挖去所有反向体。
        var negatives = MoldingModelBaker.negativeVolumeMasks(model).iterator();
        if (negatives.hasNext()) {
            BitSet cells = walls.copyBits();
            while (negatives.hasNext()) {
                cells.andNot(negatives.next().copyBits());
            }
            result = channel(mask(walls, cells), barriers);
        }
        return original.withChute(result.mask(), result.ports());
    }

    record Channel(MoldingVolumeMask mask, List<ChutePort> ports) {
        private static Channel empty(MoldingVolumeMask walls) {
            return new Channel(new MoldingVolumeMask(walls.sizeX(), walls.sizeY(), walls.sizeZ()), List.of());
        }
    }

    static Channel channel(MoldingVolumeMask walls, Set<MoldingBarrierFace> barriers) {
        BitSet filled = walls.copyBits();
        BitSet outside = new BitSet();
        for (var axis : MoldingFaceDirection.Axis.values()) {
            outside.clear();
            MoldingShellAnalyzer.floodExterior(walls, barriers, outside, axis);
            collectInterior(walls, outside, filled);
        }
        // 弯头中心可能在三个方向都没有完整截面，封住直管后它仍与外界隔绝。
        outside.clear();
        MoldingShellAnalyzer.floodExterior(mask(walls, filled), barriers, outside);
        BitSet inside = new BitSet();
        collectInterior(walls, outside, inside);
        inside.andNot(walls.copyBits());
        return connectedChannel(walls, inside, barriers);
    }

    private static MoldingVolumeMask mask(MoldingVolumeMask dimensions, BitSet bits) {
        return MoldingVolumeMask.fromLongArray(dimensions.sizeX(), dimensions.sizeY(), dimensions.sizeZ(), bits.toLongArray());
    }

    private static void collectInterior(MoldingVolumeMask walls, BitSet outside, BitSet inside) {
        for (int cell = 0; cell < walls.cellCount(); cell++) {
            if (!MoldingShellAnalyzer.isExterior(walls, walls.xOf(cell), walls.yOf(cell), walls.zOf(cell), outside)) {
                inside.set(cell);
            }
        }
    }

    /** 遍历顺序只取决于模型局部坐标，翻转实体和重载后仍能按同一编号找到原管口。 */
    private static Channel connectedChannel(MoldingVolumeMask walls, BitSet cells, Set<MoldingBarrierFace> barriers) {
        if (cells.isEmpty()) {
            return Channel.empty(walls);
        }
        var channel = mask(walls, cells);
        List<ChutePort> ports = new ArrayList<>();
        BitSet openings = new BitSet();
        BitSet connected = new BitSet();
        int total = 0;
        for (var face : FACES) {
            for (int cell = cells.nextSetBit(0); cell >= 0; cell = cells.nextSetBit(cell + 1)) {
                int x = walls.xOf(cell);
                int y = walls.yOf(cell);
                int z = walls.zOf(cell);
                int nx = x + face.stepX();
                int ny = y + face.stepY();
                int nz = z + face.stepZ();
                if (!channel.get(nx, ny, nz) && !walls.get(nx, ny, nz)
                    && !MoldingShellAnalyzer.blocked(walls, barriers, x, y, z, face)) {
                    openings.set(cell);
                }
            }
            if (openings.isEmpty()) {
                continue;
            }
            if (connected.isEmpty()) {
                // 只要求带开口的管腔相通，装饰件内部的密封气泡不参与输送。
                connected = connectedCells(channel, barriers, openings.nextSetBit(0));
            }
            for (int cell = openings.nextSetBit(0); cell >= 0; cell = openings.nextSetBit(cell + 1)) {
                if (!connected.get(cell)) {
                    return Channel.empty(walls);
                }
                var port = takePort(walls, barriers, face, openings, cell);
                if (port == null || total + port.sections().size() > ChutePort.MAX_PARTS) {
                    return Channel.empty(walls);
                }
                total += port.sections().size();
                ports.add(port);
            }
        }
        if (ports.size() < 2) {
            return Channel.empty(walls);
        }
        return new Channel(connected.equals(cells) ? channel : mask(walls, connected), List.copyOf(ports));
    }

    private static BitSet connectedCells(MoldingVolumeMask channel, Set<MoldingBarrierFace> barriers, int start) {
        BitSet reached = new BitSet();
        IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
        reached.set(start);
        queue.enqueue(start);
        while (!queue.isEmpty()) {
            int cell = queue.dequeueInt();
            int x = channel.xOf(cell);
            int y = channel.yOf(cell);
            int z = channel.zOf(cell);
            for (var direction : FACES) {
                int nx = x + direction.stepX();
                int ny = y + direction.stepY();
                int nz = z + direction.stepZ();
                if (!channel.get(nx, ny, nz)) {
                    continue;
                }
                int next = channel.indexOf(nx, ny, nz);
                if (!reached.get(next) && !MoldingShellAnalyzer.blocked(channel, barriers, x, y, z, direction)) {
                    reached.set(next);
                    queue.enqueue(next);
                }
            }
        }
        return reached;
    }

    private static @Nullable ChutePort takePort(
        MoldingVolumeMask walls, Set<MoldingBarrierFace> barriers, MoldingFaceDirection face, BitSet openings, int start
    ) {
        IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
        queue.enqueue(start);
        openings.clear(start);
        int width = face.axis() == MoldingFaceDirection.Axis.X ? walls.sizeZ() : walls.sizeX();
        BitSet plane = new BitSet();
        int depth = switch (face.axis()) {
            case X -> walls.xOf(start) + Math.max(0, face.stepX());
            case Y -> walls.yOf(start) + Math.max(0, face.stepY());
            case Z -> walls.zOf(start) + Math.max(0, face.stepZ());
        };
        while (!queue.isEmpty()) {
            int cell = queue.dequeueInt();
            int x = walls.xOf(cell);
            int y = walls.yOf(cell);
            int z = walls.zOf(cell);
            int u = face.axis() == MoldingFaceDirection.Axis.X ? z : x;
            int v = face.axis() == MoldingFaceDirection.Axis.Y ? z : y;
            plane.set(v * width + u);
            for (var direction : FACES) {
                if (direction.axis() == face.axis()) {
                    continue;
                }
                int nx = x + direction.stepX();
                int ny = y + direction.stepY();
                int nz = z + direction.stepZ();
                if (!walls.containsCoordinate(nx, ny, nz)) {
                    continue;
                }
                int next = walls.indexOf(nx, ny, nz);
                if (openings.get(next) && !MoldingShellAnalyzer.blocked(walls, barriers, x, y, z, direction)) {
                    openings.clear(next);
                    queue.enqueue(next);
                }
            }
        }
        var direction = switch (face) {
            case NEGATIVE_X -> Direction.WEST;
            case POSITIVE_X -> Direction.EAST;
            case NEGATIVE_Y -> Direction.DOWN;
            case POSITIVE_Y -> Direction.UP;
            case NEGATIVE_Z -> Direction.NORTH;
            case POSITIVE_Z -> Direction.SOUTH;
        };
        // 合并相邻格面，凹形和带孔截面不能直接用整块外接矩形代替。
        List<ChutePort.Section> sections = new ArrayList<>();
        for (int bit = plane.nextSetBit(0); bit >= 0; bit = plane.nextSetBit(bit + 1)) {
            int left = bit % width;
            int bottom = bit / width;
            int right = Math.min(width, plane.nextClearBit(bit) - bottom * width);
            int top = bottom;
            while (plane.nextClearBit(top * width + left) >= top * width + right) {
                plane.clear(top * width + left, top * width + right);
                top++;
            }
            var bounds = switch (face.axis()) {
                case X -> new AABB(depth, bottom, left, depth, top, right);
                case Y -> new AABB(left, depth, bottom, right, depth, top);
                case Z -> new AABB(left, bottom, depth, right, top, depth);
            };
            sections.add(ChutePort.Section.of(direction, new AABB(
                bounds.getMinPosition().scale(1 / 16d), bounds.getMaxPosition().scale(1 / 16d))));
            if (sections.size() == ChutePort.MAX_PARTS && !plane.isEmpty()) {
                return null;
            }
        }
        return new ChutePort(direction, sections);
    }
}
