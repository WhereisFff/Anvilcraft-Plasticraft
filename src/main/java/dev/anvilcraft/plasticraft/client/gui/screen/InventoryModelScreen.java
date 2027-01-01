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
import dev.dubhe.anvilcraft.constant.Constant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 支架和溜槽用同一个实体变换投影连线端点，缩放浮窗后仍指向模型上的原位置。 */
abstract class InventoryModelScreen extends Screen {
    private static final ResourceLocation BACKGROUND = AnvilcraftPlasticraft.of("textures/gui/background/inventory_tray.png");
    static final int WIDTH = 164;
    static final int HEIGHT = 158;
    private static final ScreenRectangle VIEW = new ScreenRectangle(7, 18, 150, 132);
    final UniversalPlasticEntity product;
    private final Matrix4f projection;
    private final Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).rotateX(-1.05f).rotateY(-0.42f);
    private final Vector3f translation;
    private final float scale;
    private List<FloatingScreens.Panel> panels = List.of();

    InventoryModelScreen(ItemStack stack, MoldedPlasticData data, PlasticEntityOrientation orientation) {
        super(stack.getHoverName());
        this.product = new UniversalPlasticEntity(PlasticraftEntities.UNIVERSAL_PLASTIC.get(),
            Objects.requireNonNull(Minecraft.getInstance().level),
            Vec3.ZERO, Block.byItem(stack.getItem()).defaultBlockState(), stack.copy(), orientation);
        PoseStack pose = new PoseStack();
        pose.mulPose(this.rotation);
        PlasticEntityRenderTransforms.apply(pose, this.product, 1f);
        this.projection = pose.last().pose();
        AABB bounds = data.surfaceBounds();
        for (var entry : data.contents().trayComponents()) {
            bounds = bounds.minmax(this.componentBounds(data, entry));
        }
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (int i = 0; i < 8; i++) {
            var point = new Vector3f((float) ((i & 1) == 0 ? bounds.minX : bounds.maxX),
                (float) ((i & 2) == 0 ? bounds.minY : bounds.maxY), (float) ((i & 4) == 0 ? bounds.minZ : bounds.maxZ));
            this.projection.transformPosition(point);
            min.min(point);
            max.max(point);
        }
        this.scale = Math.min((VIEW.width() - 12) / (max.x - min.x), (VIEW.height() - 12) / (max.y - min.y));
        this.translation = new Vector3f(min).add(max).mul(-0.5f);
    }

    final ScreenRectangle project(Vec3 center) {
        var point = this.projection.transformPosition(center.toVector3f()).add(this.translation).mul(this.scale);
        return new ScreenRectangle(VIEW.left() + VIEW.width() / 2 + Math.round(point.x) - 7,
            VIEW.top() + VIEW.height() / 2 + Math.round(point.y) - 7, 14, 14);
    }

    final void setPanels(List<FloatingScreens.Panel> next, int bottom) {
        for (var panel : this.panels) {
            FloatingScreens.close(panel.screen());
        }
        var placed = new ArrayList<FloatingScreens.Panel>();
        for (var panel : next) {
            var area = freePoint(panel.area(), placed, bottom);
            placed.add(new FloatingScreens.Panel(panel.screen(), panel.width(), panel.height(), area, panel.cell()));
        }
        this.panels = placed;
        FloatingScreens.arrangePanels(this, placed);
    }

    // 投影重叠时挪到最近的空位，已展开窗口的连接点也不会拦截相邻方点的点击。
    private static ScreenRectangle freePoint(ScreenRectangle area, List<FloatingScreens.Panel> placed, int bottom) {
        int best = Integer.MAX_VALUE;
        int left = 0;
        int top = 0;
        for (int y = VIEW.top(); y <= bottom - 14; y++) {
            for (int x = VIEW.left(); x <= VIEW.right() - 14; x++) {
                int dx = area.left() - x;
                int dy = area.top() - y;
                int distance = dx * dx + dy * dy;
                if (distance >= best) {
                    continue;
                }
                boolean free = true;
                for (var other : placed) {
                    if (Math.abs(other.area().left() - x) < 14 && Math.abs(other.area().top() - y) < 14) {
                        free = false;
                        break;
                    }
                }
                if (free) {
                    best = distance;
                    left = x;
                    top = y;
                    if (best == 0) {
                        return area;
                    }
                }
            }
        }
        return new ScreenRectangle(left, top, 14, 14);
    }

    final AABB componentBounds(MoldedPlasticData data, MoldedTrayComponentPlacement entry) {
        var shape = MoldedTrayComponentGeometry.localInteractionShape(data, entry.cell(), entry.component().state(),
            this.product.level(), BlockPos.ZERO);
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
        var renderer = this.minecraft.getEntityRenderDispatcher().getRenderer(this.product);
        var pose = graphics.pose();
        graphics.enableScissor(VIEW.left(), VIEW.top(), VIEW.right(), VIEW.bottom());
        pose.pushPose();
        try {
            pose.translate(VIEW.left() + VIEW.width() / 2f, VIEW.top() + VIEW.height() / 2f, 100);
            pose.scale(this.scale, this.scale, -this.scale);
            pose.translate(this.translation.x, this.translation.y, this.translation.z);
            pose.mulPose(this.rotation);
            Lighting.setupForEntityInInventory();
            RenderSystem.runAsFancy(() -> renderer.render(this.product, 0, 1, pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT));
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
                float near = (float) Math.clamp((20 - Math.hypot(mouseX - x, mouseY - y)) / 15, 0, 1);
                float glow = near * near * (3 - 2 * near);
                graphics.pose().pushPose();
                graphics.pose().translate(x, y, 250);
                graphics.pose().scale(1 + glow / 3, 1 + glow / 3, 1);
                graphics.fill(-3, -3, 3, 3, FastColor.ARGB32.lerp(glow, 0xFF404040, 0xFF364BAD));
                graphics.fill(-2, -2, 2, 2, FastColor.ARGB32.lerp(glow, 0xFFDDDDDD, 0xFFFFFFFF));
                graphics.pose().popPose();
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
}
