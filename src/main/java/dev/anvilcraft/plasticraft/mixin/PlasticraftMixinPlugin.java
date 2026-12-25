package dev.anvilcraft.plasticraft.mixin;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Sable 重写了放置和射线检测方法，每个目标只应用一套注入。 */
public final class PlasticraftMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return switch (mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1)) {
            case "BlockGetterMixin", "EntityObstructionMixin" -> !hasSable();
            case "SableBlockGetterMixin", "SableObstructionMixin" -> hasSable();
            case "PigeonNozzleMixin" -> LoadingModList.get().getModFileById("anvilcraft_pigeon_plus") != null;
            default -> true;
        };
    }

    private static boolean hasSable() {
        return LoadingModList.get().getModFileById("sable") != null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
