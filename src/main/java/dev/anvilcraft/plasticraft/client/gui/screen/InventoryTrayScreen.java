package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.init.entity.PlasticraftEntities;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponentGeometry;
import dev.anvilcraft.plasticraft.molding.product.MoldedTrayComponentPlacement;
import dev.anvilcraft.plasticraft.network.InventoryTrayEdit;
import dev.dubhe.anvilcraft.constant.Constant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** 多元件支架以实体渲染使用的同一变换投影各承载格，保证缩放后连线仍指向对应元件。 */
final class InventoryTrayScreen extends Screen {
    private static final ResourceLocation BACKGROUND = AnvilcraftPlasticraft.of("textures/gui/background/inventory_tray.png");
    private static final int WIDTH = 164;
    private static final int HEIGHT = 158;
    private static final ScreenRectangle VIEW = new ScreenRectangle(7, 18, 150, 132);
    private final long source;
    private final UniversalPlasticEntity tray;
    private final Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).rotateX(-1.05f).rotateY(-0.42f);
    private final Vector3f translation;
    private final float scale;
    private final List<FloatingScreens.Panel> panels;

    static boolean open(Screen parent, Supplier<@Nullable ScreenRectangle> anchor, long source, ItemStack stack, MoldedPlasticData data) {
        var targets = data.contents().trayComponents().stream().filter(entry -> InventoryTrayEdit.supports(entry.component())).toList();
        if (targets.isEmpty()) {
            return false;
        }
        if (targets.size() == 1) {
            var panel = TrayEditor.create(source, targets.getFirst(), true, ScreenRectangle.empty());
            return FloatingScreens.open(parent, panel.screen(), panel.width(), panel.height(), anchor);
        }
        var preview = new InventoryTrayScreen(source, stack, data, targets);
        if (!FloatingScreens.open(parent, preview, WIDTH, HEIGHT, anchor)) {
            return false;
        }
        FloatingScreens.surround(preview, preview.panels);
        return true;
    }

    private InventoryTrayScreen(long source, ItemStack stack, MoldedPlasticData data, List<MoldedTrayComponentPlacement> targets) {
        super(stack.getHoverName());
        this.source = source;
        var level = Objects.requireNonNull(Minecraft.getInstance().level);
        this.tray = new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(), level, Vec3.ZERO,
            Block.byItem(stack.getItem()).defaultBlockState(), stack.copy(), PlasticEntityOrientation.DEFAULT);
        PoseStack pose = new PoseStack();
        pose.mulPose(this.rotation);
        PlasticEntityRenderTransforms.apply(pose, this.tray, 1f);
        var matrix = pose.last().pose();
        AABB bounds = data.surfaceBounds();
        for (var entry : data.contents().trayComponents()) {
            bounds = bounds.minmax(this.componentBounds(data, entry));
        }
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (int i = 0; i < 8; i++) {
            var point = new Vector3f((float) ((i & 1) == 0 ? bounds.minX : bounds.maxX),
                (float) ((i & 2) == 0 ? bounds.minY : bounds.maxY), (float) ((i & 4) == 0 ? bounds.minZ : bounds.maxZ));
            matrix.transformPosition(point);
            min.min(point);
            max.max(point);
        }
        this.scale = Math.min((VIEW.width() - 12) / (max.x - min.x), (VIEW.height() - 12) / (max.y - min.y));
        this.translation = new Vector3f(min).add(max).mul(-0.5f);
        this.panels = targets.stream().map(entry -> {
            var point = this.componentBounds(data, entry).getCenter().toVector3f();
            matrix.transformPosition(point).add(this.translation).mul(this.scale);
            var area = new ScreenRectangle(VIEW.left() + VIEW.width() / 2 + Math.round(point.x) - 7,
                VIEW.top() + VIEW.height() / 2 + Math.round(point.y) - 7, 14, 14);
            return TrayEditor.create(this.source, entry, false, area);
        }).toList();
    }

    private AABB componentBounds(MoldedPlasticData data, MoldedTrayComponentPlacement entry) {
        var shape = MoldedTrayComponentGeometry.localInteractionShape(data, entry.cell(), entry.component().state(),
            this.tray.level(), BlockPos.ZERO);
        return shape.isEmpty() ? MoldedTrayComponentGeometry.localBounds(data, entry.cell()) : shape.bounds();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blit(BACKGROUND, 0, 0, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
        var title = this.font.substrByWidth(this.title, WIDTH - 16);
        graphics.drawString(this.font, title.getString(), (WIDTH - this.font.width(title)) / 2, Constant.SCREEN_TITLE_Y, 0xFF404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        var renderer = this.minecraft.getEntityRenderDispatcher().getRenderer(this.tray);
        var pose = graphics.pose();
        graphics.enableScissor(VIEW.left(), VIEW.top(), VIEW.right(), VIEW.bottom());
        pose.pushPose();
        try {
            pose.translate(VIEW.left() + VIEW.width() / 2f, VIEW.top() + VIEW.height() / 2f, 100);
            pose.scale(this.scale, this.scale, -this.scale);
            pose.translate(this.translation.x, this.translation.y, this.translation.z);
            pose.mulPose(this.rotation);
            Lighting.setupForEntityInInventory();
            RenderSystem.runAsFancy(() -> renderer.render(this.tray, 0, 1, pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT));
            graphics.flush();
        } finally {
            Lighting.setupFor3DItems();
            pose.popPose();
            graphics.disableScissor();
        }
        for (var panel : this.panels) {
            var area = panel.area();
            if (!FloatingScreens.contains(panel.screen())) {
                int x = area.left() + 7;
                int y = area.top() + 7;
                graphics.fill(x - 3, y - 3, x + 3, y + 3, 250, 0xFF404040);
                graphics.fill(x - 2, y - 2, x + 2, y + 2, 250, 0xFFAEAFD5);
                if (area.containsPoint(mouseX, mouseY)) {
                    graphics.renderTooltip(this.font, panel.screen().getTitle(), mouseX, mouseY);
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        for (var panel : this.panels) {
            if (panel.area().containsPoint((int) x, (int) y)) {
                FloatingScreens.openPanel(this, panel);
                return true;
            }
        }
        return false;
    }

    @Override
    public void removed() {
        InventoryWindows.release(this.source);
    }
}
