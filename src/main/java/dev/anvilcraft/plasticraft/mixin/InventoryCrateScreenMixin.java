package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.lib.v2.ui.flexible.ButtonRenderer;
import dev.anvilcraft.lib.v2.ui.flexible.FlyoutRenderer;
import dev.anvilcraft.lib.v2.ui.flexible.PointerDirection;
import dev.anvilcraft.lib.v2.ui.flexible.Renderer;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.gui.screen.InventoryCrateScreen;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticCrateScreen;
import dev.dubhe.anvilcraft.client.gui.screen.StorageScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 本体把可见行数内联到了绘制、命中和分页请求中，三者必须使用相同的浮窗布局。 */
@Mixin(StorageScreen.class)
abstract class InventoryCrateScreenMixin {
    @Shadow
    private boolean flipped;
    @Shadow
    private boolean flyoutAtClick;
    @Shadow
    private boolean flyoutVisible;
    @Shadow
    @Final
    private Player player;
    @Shadow
    private ItemStack carried;
    @Unique
    private boolean plasticraft$contentsVisible;

    @WrapOperation(
        method = "render",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/client/gui/screen/StorageScreen;"
            + "renderStorageContents(Lnet/minecraft/client/gui/GuiGraphics;II)V")
    )
    private void plasticraft$revealItems(StorageScreen screen, GuiGraphics graphics, int x, int y, Operation<Void> original) {
        if (screen instanceof InventoryCrateScreen && !this.plasticraft$contentsVisible && !screen.getContents().isEmpty()) {
            this.plasticraft$contentsVisible = FloatingScreens.revealContents(screen, graphics,
                () -> original.call(screen, graphics, -10000, -10000));
        } else {
            original.call(screen, graphics, x, y);
        }
    }

    @ModifyConstant(
        method = {
            "renderStorageContents", "getItemAreaData", "getStorageSlot(DD)Ljava/lang/Integer;", "getFluidSlotAt", "getVisibleSlots"
        },
        constant = @Constant(intValue = 54)
    )
    private int plasticraft$visibleSlots(int original) {
        return (Object) this instanceof InventoryCrateScreen ? InventoryCrateScreen.ROWS * 9 : original;
    }

    @ModifyConstant(method = "getMaxScrollRow(Lit/unimi/dsi/fastutil/ints/IntList;)I", constant = @Constant(intValue = 6))
    private int plasticraft$rows(int original) {
        return (Object) this instanceof InventoryCrateScreen ? InventoryCrateScreen.ROWS : original;
    }

    @ModifyConstant(method = "init", constant = {@Constant(intValue = 139), @Constant(intValue = 161)})
    private int plasticraft$transferButtons(int original) {
        return (Object) this instanceof InventoryCrateScreen ? original + 12 : original;
    }

    @ModifyConstant(method = "mouseScrolled", constant = @Constant(intValue = 108))
    private int plasticraft$gridBottom(int original) {
        return (Object) this instanceof InventoryCrateScreen ? 18 * InventoryCrateScreen.ROWS : original;
    }

    @WrapOperation(
        method = "renderBackground",
        at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/gui/GuiGraphics;"
            + "blit(Lnet/minecraft/resources/ResourceLocation;IIFFIIII)V")
    )
    private void plasticraft$drawBackground(
        GuiGraphics graphics, ResourceLocation texture, int x, int y, float u, float v,
        int width, int height, int textureWidth, int textureHeight, Operation<Void> original,
        @Local(argsOnly = true, ordinal = 0) int mouseX, @Local(argsOnly = true, ordinal = 1) int mouseY
    ) {
        if ((Object) this instanceof PlasticCrateScreen crate) {
            crate.drawPanel(graphics, texture, this.flipped);
            if (crate instanceof InventoryCrateScreen inventory) {
                inventory.drawTerminal(graphics, this.flipped, mouseX, mouseY);
            }
        } else {
            original.call(graphics, texture, x, y, u, v, width, height, textureWidth, textureHeight);
        }
    }

    // 合成提示可能超出窗口范围，先解除当前窗口裁剪，再用原界面坐标绘制。
    @WrapOperation(
        method = "render",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/client/gui/screen/StorageScreen;"
            + "renderFlyout(Lnet/minecraft/client/gui/GuiGraphics;)V")
    )
    private void plasticraft$drawCraftingNotice(StorageScreen screen, GuiGraphics graphics, Operation<Void> original) {
        if (!(screen instanceof InventoryCrateScreen) || this.flyoutAtClick || !this.flyoutVisible) {
            original.call(screen, graphics);
            return;
        }
        var overlay = FloatingScreens.overlay(graphics);
        graphics.disableScissor();
        overlay.pose().pushPose();
        try {
            overlay.pose().translate(0, 0, 300);
            original.call(screen, graphics);
            overlay.flush();
        } finally {
            overlay.pose().popPose();
            graphics.enableScissor(0, 0, screen.width, screen.height);
        }
    }

    @WrapOperation(
        method = "renderFlyout",
        at = @At(value = "INVOKE", target = "Ldev/anvilcraft/lib/v2/ui/flexible/FlyoutRenderer$Scope;"
            + "pos(II)Ldev/anvilcraft/lib/v2/ui/flexible/Renderer$Scope;")
    )
    private Renderer<ButtonRenderer.Scope>.Scope plasticraft$fitCraftingNotice(
        FlyoutRenderer.Scope scope, int x, int y, Operation<Renderer<ButtonRenderer.Scope>.Scope> original,
        @Local(argsOnly = true) GuiGraphics graphics, @Local Vector2i size
    ) {
        if (!((Object) this instanceof InventoryCrateScreen) || this.flyoutAtClick) {
            return original.call(scope, x, y);
        }
        var overlay = FloatingScreens.overlay(graphics);
        var pose = graphics.pose().last().pose();
        var button = pose.transformPosition(this.flipped ? 180 : 286, 195, 0, new Vector3f());
        var below = pose.transformPosition(this.flipped ? 190 : 296, y, 0, new Vector3f());
        int left = Math.clamp(Math.round(below.x) - size.x, 2, Math.max(2, overlay.guiWidth() - size.x - 2));
        boolean above = below.y + size.y + 2 > overlay.guiHeight();
        int top = above ? Math.round(button.y) - size.y - 5 : Math.round(below.y);
        top = Math.clamp(top, 2, Math.max(2, overlay.guiHeight() - size.y - 2));
        scope.graphics(overlay);
        scope.pointer(above ? PointerDirection.DOWN : PointerDirection.UP, (button.x - left - 5) / Math.max(size.x - 10, 1));
        return original.call(scope, left, top);
    }

    @Inject(method = {"renderPlayerInventory", "renderCarriedItem"}, at = @At("HEAD"), cancellable = true)
    private void plasticraft$skipInventory(CallbackInfo callback) {
        if ((Object) this instanceof InventoryCrateScreen) {
            callback.cancel();
        }
    }

    @Inject(method = "getInventorySlot(DD)I", at = @At("HEAD"), cancellable = true)
    private void plasticraft$skipInventoryInput(CallbackInfoReturnable<Integer> callback) {
        if ((Object) this instanceof InventoryCrateScreen crate) {
            callback.setReturnValue(crate.inventorySlot());
        }
    }

    @Inject(method = {"getStorageSlot(DD)Ljava/lang/Integer;", "getFluidSlotAt"}, at = @At("HEAD"), cancellable = true)
    private void plasticraft$skipGridForInventory(CallbackInfoReturnable<Integer> callback) {
        if ((Object) this instanceof InventoryCrateScreen crate && (crate.inventorySlot() >= 0 || crate.swapping())) {
            callback.setReturnValue(null);
        }
    }

    @ModifyReturnValue(method = "findInventorySlotWith", at = @At("RETURN"))
    private int plasticraft$doubleClickSample(int original, ItemStack wanted) {
        if (!((Object) this instanceof InventoryCrateScreen crate) || original < 0 || crate.inventorySlot() < 0) {
            return original;
        }
        // 双击时客户端不一定已收到首次转移的清空通知，优先选取另一组同类物品作为样本。
        var inventory = this.player.getInventory();
        for (var slot : this.player.containerMenu.slots) {
            int index = slot.getSlotIndex();
            if (slot.container == inventory && index >= 0 && index < Inventory.INVENTORY_SIZE && index != crate.inventorySlot()
                && slot.isActive() && slot.mayPickup(this.player) && ItemStack.isSameItemSameComponents(wanted, slot.getItem())) {
                return index;
            }
        }
        return original;
    }

    // 本体也在最高优先级处理拖动，事件的订阅顺序不能让鼠标穿过浮窗操作被遮挡的槽位。
    @Inject(method = "quickMoveDrag", at = @At("HEAD"), cancellable = true)
    private void plasticraft$blockCoveredSlots(double x, double y, CallbackInfo callback) {
        if (FloatingScreens.blocked((Screen) (Object) this, x, y)) {
            callback.cancel();
        }
    }

    @ModifyArg(
        method = "init",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/client/gui/component/category/CategoryList;"
            + "<init>(IILdev/dubhe/anvilcraft/client/gui/component/category/CategoryList$ButtonInfo;"
            + "Ldev/dubhe/anvilcraft/saved/setting/PlayerSetting;"
            + "Lnet/minecraft/client/gui/components/Button$OnPress;Lnet/minecraft/client/gui/components/Button$OnPress;)V"),
        index = 5
    )
    private Button.OnPress plasticraft$categoryEditor(Button.OnPress original) {
        return (Object) this instanceof PlasticCrateScreen crate ? crate::openCategories : original;
    }

    // 仓储的异步回调在更新容量和物品顺序前会检查当前界面，浮窗只在仍然打开时接收结果。
    @ModifyExpressionValue(
        method = "*",
        at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;screen:Lnet/minecraft/client/gui/screens/Screen;")
    )
    private @Nullable Screen plasticraft$activeWindow(@Nullable Screen current) {
        return (Object) this instanceof InventoryCrateScreen crate && FloatingScreens.contains(crate) ? crate : current;
    }

    @ModifyReturnValue(method = "getMouseScaledX", at = @At("RETURN"))
    private double plasticraft$mouseX(double x) {
        return FloatingScreens.localMouseX((Screen) (Object) this, x);
    }

    @ModifyReturnValue(method = "getMouseScaledY", at = @At("RETURN"))
    private double plasticraft$mouseY(double y) {
        return FloatingScreens.localMouseY((Screen) (Object) this, y);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void plasticraft$readCursor(CallbackInfo callback) {
        if ((Object) this instanceof InventoryCrateScreen || FloatingScreens.isHost((Screen) (Object) this)) {
            this.carried = this.player.containerMenu.getCarried();
        }
    }

    @Inject(method = {"mouseClicked", "keyPressed"}, at = @At("HEAD"))
    private void plasticraft$readCursorBeforeInput(CallbackInfoReturnable<Boolean> callback) {
        if ((Object) this instanceof InventoryCrateScreen || FloatingScreens.isHost((Screen) (Object) this)) {
            this.carried = this.player.containerMenu.getCarried();
        }
    }

    @WrapOperation(
        method = "*",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/InventoryMenu;"
            + "setCarried(Lnet/minecraft/world/item/ItemStack;)V")
    )
    private void plasticraft$writeCursor(InventoryMenu menu, ItemStack stack, Operation<Void> original) {
        if ((Object) this instanceof InventoryCrateScreen) {
            if (FloatingScreens.contains((Screen) (Object) this)) {
                this.player.containerMenu.setCarried(stack);
            }
        } else {
            original.call(menu, stack);
        }
    }

    @WrapOperation(
        method = "*",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/InventoryMenu;getCarried()Lnet/minecraft/world/item/ItemStack;")
    )
    private ItemStack plasticraft$readMenuCursor(InventoryMenu menu, Operation<ItemStack> original) {
        return (Object) this instanceof InventoryCrateScreen ? this.player.containerMenu.getCarried() : original.call(menu);
    }

    @Inject(method = "returnCarriedToInventory", at = @At("HEAD"), cancellable = true)
    private void plasticraft$keepCursor(CallbackInfo callback) {
        if ((Object) this instanceof InventoryCrateScreen) {
            callback.cancel();
        }
    }
}
