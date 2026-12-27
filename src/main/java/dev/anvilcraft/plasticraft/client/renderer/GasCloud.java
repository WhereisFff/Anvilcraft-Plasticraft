package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment.Volume;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 用出口的目标范围确定连通区域，避免正在渐显的邻接气团在最后一帧才合并。 */
record GasCloud(GasEnvironment gas, List<AABB> boxes, double opacity) {
    private static final int FADE_TICKS = 26;
    private static final int RESIZE_TICKS = 16;

    // 单个出口以中心定位，便于连续变档。合并区域的边界改变时，整圈旧轮廓和新轮廓交叉淡化。
    private record Key(GasEnvironment gas, Vec3 center, List<AABB> parts) {
    }

    static final class Scene {
        private final Map<Key, Transition> transitions = new HashMap<>();

        void update(Collection<Volume> volumes, double now) {
            var old = new HashMap<>(this.transitions);
            for (var cloud : regions(volumes)) {
                var box = cloud.boxes.getFirst();
                var key = new Key(cloud.gas, box.getCenter(), cloud.boxes.size() == 1 ? List.of() : cloud.boxes);
                var transition = old.remove(key);
                if (transition == null) {
                    this.transitions.put(key, new Transition(cloud, now));
                } else {
                    transition.update(cloud, now);
                }
            }
            for (var transition : old.values()) {
                transition.stop(now);
            }
        }

        List<GasCloud> sample(double now) {
            var result = new ArrayList<GasCloud>();
            var iterator = this.transitions.values().iterator();
            while (iterator.hasNext()) {
                var transition = iterator.next();
                var cloud = transition.sample(now);
                if (!transition.active && transition.changes.isEmpty()) {
                    iterator.remove();
                    continue;
                }
                if (cloud.opacity > 0) {
                    result.add(cloud);
                }
            }
            return result;
        }

        boolean isEmpty() {
            return this.transitions.isEmpty();
        }
    }

    private static final class Transition {
        private GasCloud target;
        private AABB from;
        private double resizeStart;
        private boolean active = true;
        private final ArrayDeque<Double> changes = new ArrayDeque<>();

        Transition(GasCloud cloud, double now) {
            this.target = cloud;
            this.from = cloud.boxes.getFirst();
            this.changes.addLast(now);
        }

        void update(GasCloud next, double now) {
            if (this.active && this.target.equals(next)) {
                return;
            }
            var current = this.sample(now);
            if (!this.active) {
                this.changes.addLast(now);
                this.active = true;
            }
            this.from = current.boxes.getFirst();
            this.resizeStart = now;
            this.target = next;
        }

        void stop(double now) {
            if (this.active) {
                this.target = this.sample(now);
                this.from = this.target.boxes.getFirst();
                this.changes.addLast(now);
                this.active = false;
            }
        }

        GasCloud sample(double now) {
            // 相接、分离或异类反超可能在一轮渐变内多次发生。叠加每次开关尚未完成的部分，
            // 让交替出现的轮廓平分可见度，避免每次都重新缓入而使整个区域变暗。
            while (!this.changes.isEmpty() && now - this.changes.getFirst() >= FADE_TICKS) {
                this.changes.removeFirst();
            }
            double alpha = this.active ? 1 : 0;
            int sign = this.active ? -1 : 1;
            for (double change : this.changes.reversed()) {
                alpha += sign * ease(1 - (now - change) / FADE_TICKS);
                sign = -sign;
            }
            alpha = Math.clamp(alpha, 0, 1);
            var boxes = this.target.boxes;
            var to = boxes.getFirst();
            if (!this.from.equals(to) && now < this.resizeStart + RESIZE_TICKS) {
                double t = ease((now - this.resizeStart) / RESIZE_TICKS);
                boxes = List.of(new AABB(
                    this.from.getMinPosition().lerp(to.getMinPosition(), t),
                    this.from.getMaxPosition().lerp(to.getMaxPosition(), t)
                ));
            }
            return alpha == 1 && boxes == this.target.boxes && this.active ? this.target : new GasCloud(this.target.gas, boxes, alpha);
        }

        private static double ease(double t) {
            t = Math.clamp(t, 0, 1);
            return t * t * (3 - 2 * t);
        }
    }

    private record Outlet(Volume volume, AABB box) {
        Outlet(Volume volume) {
            this(volume, new AABB(volume.center()).inflate(volume.radius()));
        }
    }

    static List<GasCloud> regions(Collection<Volume> volumes) {
        var gases = new EnumMap<GasEnvironment, List<AABB>>(GasEnvironment.class);
        var sources = volumes.stream().filter(v -> v.radius() > 0).map(Outlet::new)
            .sorted(Comparator.comparingDouble((Outlet o) -> o.box.minX)
                .thenComparingDouble(o -> -o.box.maxX).thenComparing(o -> o.volume.center())).toList();
        // 同档流量即使反复变化，也只在异类的交界真正改变时切换轮廓。
        int start = 0;
        for (int i = 0; i < sources.size(); i++) {
            var outlet = sources.get(i);
            while (sources.get(start).box.maxX <= outlet.box.minX) {
                start++;
            }
            var parts = new ArrayList<AABB>();
            parts.add(outlet.box);
            for (int j = start; j < sources.size() && !parts.isEmpty(); j++) {
                var other = sources.get(j);
                if (other.box.minX >= outlet.box.maxX) {
                    break;
                }
                if (other.volume.gas() != outlet.volume.gas() && other.volume.outranks(outlet.volume)) {
                    subtract(parts, other.box);
                }
            }
            var boxes = gases.computeIfAbsent(outlet.volume.gas(), ignored -> new ArrayList<>());
            for (var box : boxes) {
                if (box.maxX > outlet.box.minX) {
                    subtract(parts, box);
                }
            }
            boxes.addAll(parts);
        }
        var result = new ArrayList<GasCloud>();
        gases.forEach((gas, boxes) -> {
            boxes.sort(Comparator.comparingDouble(box -> box.maxX));
            while (!boxes.isEmpty()) {
                var connected = new ArrayList<AABB>();
                connected.add(boxes.removeLast());
                for (int i = 0; i < connected.size(); i++) {
                    var box = connected.get(i);
                    for (int j = boxes.size() - 1; j >= 0; j--) {
                        var other = boxes.get(j);
                        if (other.maxX < box.minX) {
                            break;
                        }
                        if (other.minX <= box.maxX && other.minY <= box.maxY && other.maxY >= box.minY
                            && other.minZ <= box.maxZ && other.maxZ >= box.minZ) {
                            connected.add(boxes.remove(j));
                        }
                    }
                }
                result.add(new GasCloud(gas, connected, 1));
            }
        });
        return result;
    }

    private static void subtract(List<AABB> parts, AABB cut) {
        for (int i = parts.size() - 1; i >= 0; i--) {
            var box = parts.get(i);
            if (!box.intersects(cut)) {
                continue;
            }
            parts.remove(i);
            if (box.minX < cut.minX) {
                parts.add(box.setMaxX(cut.minX));
                box = box.setMinX(cut.minX);
            }
            if (box.maxX > cut.maxX) {
                parts.add(box.setMinX(cut.maxX));
                box = box.setMaxX(cut.maxX);
            }
            if (box.minY < cut.minY) {
                parts.add(box.setMaxY(cut.minY));
                box = box.setMinY(cut.minY);
            }
            if (box.maxY > cut.maxY) {
                parts.add(box.setMinY(cut.maxY));
                box = box.setMaxY(cut.maxY);
            }
            if (box.minZ < cut.minZ) {
                parts.add(box.setMaxZ(cut.minZ));
            }
            if (box.maxZ > cut.maxZ) {
                parts.add(box.setMinZ(cut.maxZ));
            }
        }
    }
}
