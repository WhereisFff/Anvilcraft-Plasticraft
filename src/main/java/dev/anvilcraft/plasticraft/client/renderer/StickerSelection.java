package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.molding.imprint.EntityStickerTarget.Contact;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** 本地玩家保留本次准星射线，预览与按键可以复用同一宿主命中。 */
public interface StickerSelection {
    @Nullable Ray plasticraft$stickerRay();

    void plasticraft$setStickerRay(@Nullable Ray ray);

    record Ray(HitResult selection, Vec3 eye, Vec3 look, long tick, float partial, @Nullable Contact contact) {
    }
}
