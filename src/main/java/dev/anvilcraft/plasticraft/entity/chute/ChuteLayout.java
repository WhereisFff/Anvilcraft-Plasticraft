package dev.anvilcraft.plasticraft.entity.chute;

import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.molding.bake.ChutePort;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.dubhe.anvilcraft.util.GravityManager;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 以管口中心沿反引力方向的投影排序，手动设置始终按模型原始编号保存。 */
public record ChuteLayout(List<ChuteMode> modes, List<Integer> inputs, List<Integer> outputs, List<Integer> overflows) {
    private static final double EPSILON = 1e-7;

    public static Vec3 localGravity(UniversalPlasticEntity host) {
        // 粘合方块的显示实体禁用自身下落，管内物品仍受所在位置的引力影响。
        Vec3 gravity = GravityManager.getNetGravityVectorForFallingBlock(host).normalize();
        var orientation = host.getOrientation();
        return new Vec3(
            gravity.dot(Vec3.atLowerCornerOf(orientation.orthogonalAxis().getUnitVec3i())),
            gravity.dot(Vec3.atLowerCornerOf(orientation.attachmentFace().getUnitVec3i())),
            gravity.dot(Vec3.atLowerCornerOf(orientation.longAxis().getUnitVec3i()))
        );
    }

    public static ChuteLayout resolve(List<ChutePort> ports, Vec3 gravity, boolean magnetic, List<ChuteMode> settings) {
        double[] heights = new double[ports.size()];
        double high = Double.NEGATIVE_INFINITY;
        double low = Double.POSITIVE_INFINITY;
        for (int i = 0; i < ports.size(); i++) {
            heights[i] = -ports.get(i).opening().getCenter().dot(gravity);
            high = Math.max(high, heights[i]);
            low = Math.min(low, heights[i]);
        }
        boolean level = high - low < EPSILON;
        List<ChuteMode> modes = new ArrayList<>();
        List<Integer> inputs = new ArrayList<>();
        List<Integer> outputs = new ArrayList<>();
        List<Integer> overflows = new ArrayList<>();
        for (int i = 0; i < ports.size(); i++) {
            boolean input = level ? i >= (ports.size() + 1) / 2 : heights[i] > (high + low) / 2 + EPSILON;
            ChuteMode mode = magnetic && settings.size() == ports.size() ? settings.get(i)
                : input ? ChuteMode.INPUT : ChuteMode.OUTPUT;
            modes.add(mode);
            if (!magnetic && level) {
                continue;
            }
            var group = switch (mode) {
                case INPUT -> inputs;
                case OUTPUT -> outputs;
                case OVERFLOW -> overflows;
            };
            group.add(i);
        }
        Comparator<Integer> height = Comparator.comparingDouble(index -> heights[index]);
        inputs.sort(height.reversed());
        outputs.sort(height);
        overflows.sort(height);
        return new ChuteLayout(List.copyOf(modes), List.copyOf(inputs), List.copyOf(outputs), List.copyOf(overflows));
    }

    static ChutePort worldPort(UniversalPlasticEntity host, ChutePort port) {
        var geometry = host.plasticraft$getGeometry();
        var orientation = host.getOrientation();
        return port.transform(orientation.worldDirection(port.face()), point -> geometry.worldPointAt(host.position(), orientation, point));
    }
}
