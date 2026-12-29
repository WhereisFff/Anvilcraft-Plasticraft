package dev.anvilcraft.plasticraft.client.molding.scene;

import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;

/** 建模器打印场景只读取客户端已同步的组件、门与三轴显示状态。 */
public record PrintingViewportScene(
    BlockState chamberState,
    BlockState componentState,
    Vector3d controllerOrigin,
    MoldingVec3 headPosition,
    float doorProgress,
    int packedLight,
    MeltLayers componentLayers,
    int componentCapacity
) {
    public PrintingViewportScene {
        controllerOrigin = new Vector3d(controllerOrigin);
        doorProgress = Math.clamp(doorProgress, 0.0F, 1.0F);
    }

    @Override
    public Vector3d controllerOrigin() {
        return new Vector3d(this.controllerOrigin);
    }
}
