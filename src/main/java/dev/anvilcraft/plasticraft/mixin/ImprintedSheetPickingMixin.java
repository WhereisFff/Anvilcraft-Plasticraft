package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.client.renderer.StickerSelection;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.molding.imprint.EntityStickerTarget;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class ImprintedSheetPickingMixin implements StickerSelection {
    @Unique
    private @Nullable Ray plasticraft$ray;

    @Override
    public @Nullable Ray plasticraft$stickerRay() {
        return plasticraft$ray;
    }

    @Override
    public void plasticraft$setStickerRay(@Nullable Ray ray) {
        plasticraft$ray = ray;
    }

    @ModifyReturnValue(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At("RETURN"))
    private static HitResult plasticraft$pickSheet(HitResult original, Entity camera, double blockReach, double entityReach,
                                                 float partialTick) {
        if (!(camera instanceof LocalPlayer player)) {
            return original;
        }
        boolean axe = player.getMainHandItem().is(ItemTags.AXES) || player.getOffhandItem().is(ItemTags.AXES);
        if (!axe && !EntityStickerTarget.isSticker(player.getMainHandItem()) && !EntityStickerTarget.isSticker(player.getOffhandItem())) {
            ((StickerSelection) player).plasticraft$setStickerRay(null);
            return original;
        }
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 look = player.getViewVector(partialTick);
        var pick = EntityStickerTarget.pick(player, eye, look, partialTick);
        boolean plastic = original instanceof EntityHitResult hit && hit.getEntity() instanceof AbstractPlasticEntity
            || original instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK
            && player.level().getBlockEntity(block.getBlockPos()) instanceof BondedEntityBlockEntity bonded && bonded.isPlastic();
        HitResult selected = original;
        if (plastic || pick.contact() != null && (original.getType() == HitResult.Type.MISS
            || eye.distanceToSqr(pick.selection().getLocation()) <= eye.distanceToSqr(original.getLocation()) + 1e-8)) {
            selected = pick.selection();
        }
        selected = axe ? ImprintedSurfaces.pickForAxe(player.level(), eye, look, blockReach, selected) : selected;
        ((StickerSelection) player).plasticraft$setStickerRay(new Ray(selected, eye, look, player.level().getGameTime(),
            partialTick, selected == pick.selection() ? pick.contact() : null));
        return selected;
    }
}
