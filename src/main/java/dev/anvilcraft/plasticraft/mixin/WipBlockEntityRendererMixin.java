package dev.anvilcraft.plasticraft.mixin;

import dev.dubhe.anvilcraft.client.renderer.blockentity.WipBlockEntityRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** 世界渲染、选框与配方预览通过本体的同一张表查找半成品模型。 */
@Mixin(WipBlockEntityRenderer.class)
public interface WipBlockEntityRendererMixin {
    @Accessor("MODEL_KEYS")
    static Map<Identifier, StandaloneModelKey<BlockStateModel>> plasticraft$modelKeys() {
        throw new AssertionError();
    }
}
