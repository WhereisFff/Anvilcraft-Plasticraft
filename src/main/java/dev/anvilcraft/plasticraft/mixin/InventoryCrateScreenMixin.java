package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.anvilcraft.lib.v2.ui.flexible.ButtonRenderer;
import dev.anvilcraft.lib.v2.ui.flexible.FlyoutRenderer;
import dev.anvilcraft.lib.v2.ui.flexible.PointerDirection;
import dev.anvilcraft.lib.v2.ui.flexible.Renderer;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.gui.screen.InventoryCrateScreen;
import dev.dubhe.anvilcraft.client.gui.screen.StorageScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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
    @Final
    private Player player;
    @Shadow
    private ItemStack carried;

    @ModifyConstant(
        method = {
            "extractStorageContents", "getItemAreaData", "getStorageSlot(DD)Ljava/lang/Integer;", "getFluidSlotAt", "getVisibleSlots"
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

    @ModifyConstant(method = "mouseScrolled", constant = @Constant(intValue = 108))
    private int plasticraft$gridBottom(int original) {
        return (Object) this instanceof InventoryCrateScreen ? 18 * InventoryCrateScreen.ROWS : original;
    }

    @WrapOperation(
        method = "extractRenderState",
        at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;"
            + "blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V")
    )
    private void plasticraft$drawBackground(
        GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v,
        int width, int height, int textureWidth, int textureHeight, Operation<Void> original
    ) {
        if ((Object) this instanceof InventoryCrateScreen crate) {
            crate.drawPanel(graphics, texture, this.flipped);
        } else {
            original.call(graphics, pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight);
        }
    }

    @WrapOperation(
        method = "extractFlyout",
        at = @At(value = "INVOKE", target = "Ldev/anvilcraft/lib/v2/ui/flexible/FlyoutRenderer$Scope;"
            + "pos(II)Ldev/anvilcraft/lib/v2/ui/flexible/Renderer$Scope;")
    )
    private Renderer<ButtonRenderer.Scope>.Scope plasticraft$fitCraftingNotice(
        FlyoutRenderer.Scope scope, int x, int y, Operation<Renderer<ButtonRenderer.Scope>.Scope> original,
        @Local(argsOnly = true) GuiGraphicsExtractor graphics, @Local Vector2i size
    ) {
        if (!((Object) this instanceof InventoryCrateScreen) || this.flyoutAtClick) {
            return original.call(scope, x, y);
        }
        var overlay = FloatingScreens.overlay(graphics);
        var button = graphics.pose().transformPosition(this.flipped ? 180 : 286, 195, new Vector2f());
        var below = graphics.pose().transformPosition(this.flipped ? 190 : 296, y, new Vector2f());
        int left = Math.clamp(Math.round(below.x) - size.x, 2, Math.max(2, overlay.guiWidth() - size.x - 2));
        boolean above = below.y + size.y + 2 > overlay.guiHeight();
        int top = above ? Math.round(button.y) - size.y - 5 : Math.round(below.y);
        top = Math.clamp(top, 2, Math.max(2, overlay.guiHeight() - size.y - 2));
        scope.graphics(overlay);
        scope.pointer(above ? PointerDirection.DOWN : PointerDirection.UP, (button.x - left - 5) / Math.max(size.x - 10, 1));
        return original.call(scope, left, top);
    }

    @Inject(method = "extractPlayerInventory", at = @At("HEAD"), cancellable = true)
    private void plasticraft$skipInventory(CallbackInfo callback) {
        if ((Object) this instanceof InventoryCrateScreen) {
            callback.cancel();
        }
    }

    @Inject(method = "getInventorySlot(DD)I", at = @At("HEAD"), cancellable = true)
    private void plasticraft$skipInventoryInput(CallbackInfoReturnable<Integer> callback) {
        if ((Object) this instanceof InventoryCrateScreen) {
            callback.setReturnValue(-1);
        }
    }

    @ModifyArg(
        method = "init",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/client/gui/component/category/CategoryList;"
            + "<init>(IILdev/dubhe/anvilcraft/saved/setting/PlayerSetting;"
            + "Lnet/minecraft/client/gui/components/Button$OnPress;Lnet/minecraft/client/gui/components/Button$OnPress;)V"),
        index = 4
    )
    private Button.OnPress plasticraft$categoryEditor(Button.OnPress original) {
        return (Object) this instanceof InventoryCrateScreen crate ? crate::openCategories : original;
    }

    @ModifyExpressionValue(
        method = {"keyPressed", "getStorageSlot()Ljava/lang/Integer;"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;getScaledXPos(Lcom/mojang/blaze3d/platform/Window;)D")
    )
    private double plasticraft$mouseX(double x) {
        return FloatingScreens.localX((Screen) (Object) this, x);
    }

    @ModifyExpressionValue(
        method = {"keyPressed", "getStorageSlot()Ljava/lang/Integer;"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;getScaledYPos(Lcom/mojang/blaze3d/platform/Window;)D")
    )
    private double plasticraft$mouseY(double y) {
        return FloatingScreens.localY((Screen) (Object) this, y);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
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
        method = "removed",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/client/rpc/StorageClientStub;"
            + "returnCarriedToInventory(Lnet/minecraft/core/BlockPos;)V")
    )
    private void plasticraft$keepCursor(BlockPos source, Operation<Void> original) {
        if (!((Object) this instanceof InventoryCrateScreen)) {
            original.call(source);
        }
    }
}
