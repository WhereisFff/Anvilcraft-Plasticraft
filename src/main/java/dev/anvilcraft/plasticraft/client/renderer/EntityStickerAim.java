package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.compat.sable.InteractionSpace;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Patch;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import dev.anvilcraft.plasticraft.molding.imprint.EntityStickerTarget;
import dev.anvilcraft.plasticraft.molding.imprint.EntityStickerTarget.Contact;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement;
import dev.anvilcraft.plasticraft.network.EntityStickerPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 冻结位置和释放后的偏移都属于当前宿主的局部平面。 */
final class EntityStickerAim {
    private @Nullable Contact last;
    private @Nullable Point center;
    private double offsetRight;
    private double offsetDown;
    private boolean frozen;
    private int slot;
    private @Nullable InteractionHand hand;
    private ItemStack held = ItemStack.EMPTY;
    private @Nullable Preview cached;

    private record Preview(Point center, ImprintPattern pattern, long tick, List<Patch> patches) {
    }

    void clear() {
        last = null;
        center = null;
        cached = null;
        hand = null;
        held = ItemStack.EMPTY;
        frozen = false;
        offsetRight = 0;
        offsetDown = 0;
    }

    static boolean plasticHit(Minecraft minecraft) {
        return minecraft.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof AbstractPlasticEntity
            || minecraft.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK
            && minecraft.level != null && minecraft.level.getBlockEntity(block.getBlockPos()) instanceof BondedEntityBlockEntity bonded
            && bonded.isInitialized() && bonded.isPlastic();
    }

    @Nullable Contact resolve(Minecraft minecraft, InteractionHand selected) {
        var player = minecraft.player;
        if (player == null || player.isSpectator() || minecraft.screen != null || !minecraft.isWindowActive() || !plasticHit(minecraft)) {
            clear();
            return null;
        }
        ItemStack stack = player.getItemInHand(selected);
        float partial = minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        var ray = ((StickerSelection) player).plasticraft$stickerRay();
        var eye = InteractionSpace.eye(player, partial);
        var look = player.getViewVector(partial);
        var contact = ray != null && ray.selection() == minecraft.hitResult && ray.partial() == partial
            && ray.tick() == player.level().getGameTime() && ray.eye().equals(eye) && ray.look().equals(look)
            ? ray.contact() : EntityStickerTarget.pick(player, eye, look, partial).contact();
        if (contact == null) {
            clear();
            return null;
        }
        int currentSlot = player.getInventory().selected;
        if (last == null || !last.target().equals(contact.target()) || !last.plane().matches(contact.plane())
            || selected != hand || slot != currentSlot || !ItemStack.isSameItemSameComponents(held, stack)) {
            frozen = false;
            cached = null;
            offsetRight = 0;
            offsetDown = 0;
            center = null;
            held = stack.copyWithCount(1);
            hand = selected;
            slot = currentSlot;
        }
        var pattern = ImprintPlacement.pattern(player, stack);
        if (pattern != null) {
            Point point = contact.hit().point();
            boolean alt = Screen.hasAltDown();
            if (center == null || !alt) {
                if (frozen && center != null) {
                    offsetRight = center.u() - point.u();
                    offsetDown = center.v() - point.v();
                }
                center = EntityStickerTarget.center(point, pattern, offsetRight, offsetDown, !Screen.hasControlDown());
            }
            frozen = alt;
        }
        last = contact;
        return contact;
    }

    boolean use(Minecraft minecraft, InputEvent.InteractionKeyMappingTriggered event) {
        var player = minecraft.player;
        if (player == null) {
            return false;
        }
        var selected = event.getHand();
        if (selected == InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty()
            && (EntityStickerTarget.isSticker(player.getOffhandItem()) || player.getOffhandItem().is(ItemTags.AXES))) {
            selected = InteractionHand.OFF_HAND;
        }
        var stack = player.getItemInHand(selected);
        boolean axe = stack.is(ItemTags.AXES);
        // 原版先尝试主手，普通物品的事件不能清除副手已经固定的贴放中心。
        if (!axe && !EntityStickerTarget.isSticker(stack)) {
            return false;
        }
        var contact = resolve(minecraft, selected);
        if (contact == null || axe && contact.sticker() == null) {
            return false;
        }
        final boolean swing = event.shouldSwingHand();
        event.setCanceled(true);
        event.setSwingHand(false);
        var target = contact.target();
        var pattern = ImprintPlacement.pattern(player, stack);
        if (!axe && (pattern == null || center == null || !target.canPlace(player, contact, stack, center))) {
            return true;
        }
        Point aimed = contact.hit().point();
        double right = axe || center == null ? 0 : center.u() - aimed.u();
        double down = axe || center == null ? 0 : center.v() - aimed.v();
        var block = target.bonded();
        PacketDistributor.sendToServer(new EntityStickerPacket(target.entity().getId(), block == null ? null : block.getBlockPos(),
            selected, contact.plane(), right, down, !frozen && !Screen.hasControlDown(), axe));
        if (swing) {
            player.swing(selected);
        }
        return true;
    }

    boolean preview(Minecraft minecraft, Vec3 camera, PoseStack pose, MultiBufferSource buffers) {
        var player = minecraft.player;
        if (player == null) {
            return false;
        }
        var selected = player.getMainHandItem().getItem() instanceof ImprintedSheetItem || player.getMainHandItem().is(ItemTags.AXES)
            ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var stack = player.getItemInHand(selected);
        if (!EntityStickerTarget.isSticker(stack)) {
            clear();
            return false;
        }
        var contact = resolve(minecraft, selected);
        var pattern = ImprintPlacement.pattern(player, stack);
        if (contact == null || center == null || pattern == null) {
            return false;
        }
        pose.pushPose();
        Vec3 origin = contact.pose().position();
        pose.mulPose(InteractionSpace.at(player.level(), origin, contact.partialTick()).model(origin, camera));
        pose.mulPose(contact.pose().matrix());
        long tick = player.level().getGameTime();
        if (cached == null || cached.tick != tick || cached.pattern != pattern || !cached.center.equals(center)) {
            cached = new Preview(center, pattern, tick, contact.target().plan(player, contact, stack, center));
        }
        ImprintGhost.entity(pose.last(), buffers.getBuffer(RenderType.debugQuads()), contact.plane(), center, pattern, cached.patches);
        pose.popPose();
        return true;
    }
}
