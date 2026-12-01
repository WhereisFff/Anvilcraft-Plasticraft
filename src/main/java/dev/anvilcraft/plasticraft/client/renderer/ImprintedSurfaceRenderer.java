package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.lib.v2.cube.client.CubeSelection;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.UniversalPlasticShape;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 将已贴图案烘焙进区块网格，手持物品的预览使用同一组像素坐标。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class ImprintedSurfaceRenderer {
    // 简易溜槽等模型略大于原版选框。绘制正面时越过这层微小偏差，命中和碰撞仍使用原平面。
    private static final double SURFACE_BIAS = 1d / 512;
    private static final Identifier PIXEL = AnvilcraftPlasticraft.of("block/imprint_pixel");
    private static final ContextKey<PlasticRenderGeometry> PREVIEW = new ContextKey<>(AnvilcraftPlasticraft.of("imprint_preview"));
    private static @Nullable Preview cached;
    private static final ImprintAim AIM = new ImprintAim();

    private ImprintedSurfaceRenderer() {
    }

    @SubscribeEvent
    public static void addGeometry(AddSectionGeometryEvent event) {
        BlockPos origin = event.getSectionOrigin();
        ImprintedSurfaces data = ImprintedSurfaces.get(event.getLevel(), origin);
        if (data == null) {
            return;
        }
        var tiles = data.section(origin.getY()).stream().filter(tile -> !tile.areas().isEmpty()).toList();
        if (tiles.isEmpty()) {
            return;
        }
        var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        var ink = atlas.getSprite(PIXEL);
        var nearby = neighboringTiles(event.getLevel(), tiles);
        var sheets = tiles.stream().map(tile -> new Sheet(tile, atlas.getSprite(tile.material().sprite(tile.color())))).toList();
        event.addRenderer(context -> {
            var section = new ImprintCorners.Section(nearby);
            for (Sheet sheet : sheets) {
                var offset = Vec3.atLowerCornerOf(sheet.tile.pos().subtract(origin));
                renderTile(context, sheet.tile, offset, ink, sheet.material, section);
            }
        });
    }

    private static Map<BlockPos, List<ImprintTile>> neighboringTiles(Level level, List<ImprintTile> tiles) {
        Map<BlockPos, List<ImprintTile>> neighbors = new HashMap<>();
        for (BlockPos center : tiles.stream().map(ImprintTile::pos).distinct().toList()) {
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
                neighbors.computeIfAbsent(pos.immutable(), p -> {
                    ImprintedSurfaces data = ImprintedSurfaces.get(level, p);
                    return data == null ? List.of() : data.tilesAt(p).stream().filter(t -> t.depth() <= 1 && !t.areas().isEmpty()).toList();
                });
            }
        }
        return neighbors;
    }

    private record Sheet(ImprintTile tile, TextureAtlasSprite material) {
    }

    static void renderTile(AddSectionGeometryEvent.SectionRenderingContext context, ImprintTile tile, Vec3 offset,
                           TextureAtlasSprite ink, TextureAtlasSprite material, ImprintCorners.Section section) {
        var region = context.getRegion();
        int centerLight = LevelRenderer.getLightCoords(region, tile.pos());
        int[] lights = new int[6];
        int[] tints = new int[6];
        for (Direction direction : Direction.values()) {
            lights[direction.ordinal()] = LightCoordsUtil.max(centerLight,
                LevelRenderer.getLightCoords(region, tile.pos().relative(direction)));
            tints[direction.ordinal()] = ARGB.scaleRGB(-1, region.cardinalLighting().byFace(direction));
        }
        Direction front = tile.face();
        Direction back = front.getOpposite();
        double frontDepth = tile.depth() + SURFACE_BIAS;
        double backDepth = tile.wallpaper() ? tile.backDepth() : tile.depth();
        var materialLayer = tile.material().isTransparent() ? ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.SOLID;
        var plastic = context.getOrCreateChunkBuffer(materialLayer);
        float frontShade = region.cardinalLighting().byFace(front);
        float u = ink.getU(0.5f);
        float v = ink.getV(0.5f);
        var edges = section.rim(tile);
        var corners = section.at(tile.pos());
        for (var area : tile.areas()) {
            var layer = (area.color() >>> 24) == 255 ? ChunkSectionLayer.SOLID : ChunkSectionLayer.TRANSLUCENT;
            var paint = context.getOrCreateChunkBuffer(layer);
            Vec3[] face = corners(tile, area, frontDepth);
            int tint = ARGB.scaleRGB(area.color(), frontShade);
            corners.front(tile, face, SURFACE_BIAS, patch -> inkFace(paint, patch, offset, tint, u, v, lights[front.ordinal()]));
            materialFace(plastic, material, back, corners(tile, area, backDepth),
                true, offset, tints[back.ordinal()], lights[back.ordinal()]);
        }
        for (var edge : edges) {
            var layer = (edge.color() >>> 24) == 255 ? ChunkSectionLayer.SOLID : ChunkSectionLayer.TRANSLUCENT;
            var buffer = context.getOrCreateChunkBuffer(layer);
            int tint = ARGB.scaleRGB(edge.color(), frontShade);
            corners.emit(tile, edge, SURFACE_BIAS, face -> inkFace(buffer, face, offset, tint, u, v, lights[front.ordinal()]));
            if (tile.wallpaper()) {
                Direction normal = edge.side().direction(front);
                materialFace(plastic, material, normal, edge.wall(tile, tile.depth(), backDepth), false,
                    offset, tints[normal.ordinal()], lights[normal.ordinal()]);
            }
        }
    }

    private static void inkFace(VertexConsumer buffer, Vec3[] corners, Vec3 offset, int tint, float u, float v, int light) {
        for (Vec3 p : corners) {
            vertex(buffer, p, offset, tint, u, v, light);
        }
    }

    private static Vec3[] corners(ImprintTile tile, ImprintTile.Area area, double depth) {
        return new Vec3[]{tile.point(area.x(), area.y(), depth), tile.point(area.x(), area.endY(), depth),
            tile.point(area.endX(), area.endY(), depth), tile.point(area.endX(), area.y(), depth)};
    }

    private static void materialFace(VertexConsumer buffer, TextureAtlasSprite sprite, Direction face, Vec3[] corners, boolean reverse,
                                     Vec3 offset, int tint, int light) {
        var layout = UniversalPlasticShape.TEXTURE_LAYOUT;
        var region = UniversalPlasticShape.uv(face);
        for (int i = 0; i < corners.length; i++) {
            Vec3 p = corners[reverse ? corners.length - 1 - i : i];
            double u = switch (face) {
                case NORTH -> 1 - p.x;
                case EAST -> 1 - p.z;
                case WEST -> p.z;
                default -> p.x;
            };
            double v = switch (face) {
                case UP -> p.z;
                case DOWN -> 1 - p.z;
                default -> 1 - p.y;
            };
            float atlasU = (float) ((region.x() + Math.clamp(u, 0, 1) * region.width()) / layout.atlasWidth());
            float atlasV = (float) ((region.y() + Math.clamp(v, 0, 1) * region.height()) / layout.atlasHeight());
            vertex(buffer, p, offset, tint, sprite.getU(atlasU), sprite.getV(atlasV), light);
        }
    }

    private static void vertex(VertexConsumer buffer, Vec3 p, Vec3 offset, int tint, float u, float v, int light) {
        buffer.addVertex((float) (p.x + offset.x), (float) (p.y + offset.y), (float) (p.z + offset.z))
            .setColor(tint).setUv(u, v).setLight(light);
    }

    private static @Nullable UseOnContext aim(Minecraft minecraft) {
        var player = minecraft.player;
        if (player == null || player.isSpectator() || minecraft.screen != null || !minecraft.isWindowActive()) {
            AIM.clear();
            return null;
        }
        InteractionHand hand = player.getMainHandItem().getItem() instanceof ImprintedSheetItem
            ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var stack = player.getItemInHand(hand);
        var pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        if (!(stack.getItem() instanceof ImprintedSheetItem) || pattern == null) {
            AIM.clear();
            return null;
        }
        BlockHitResult pointed = minecraft.hitResult instanceof BlockHitResult block
            && block.getType() == HitResult.Type.BLOCK && !block.isWorldBorderHit()
            ? block : null;
        AIM.select(player.level(), hand, player.getInventory().getSelectedSlot(), stack);
        BlockHitResult hit = AIM.resolve(pointed, pattern, minecraft.hasAltDown(), minecraft.hasControlDown(),
            player.getEyePosition(), player.getLookAngle(), player.blockInteractionRange());
        return hit == null ? null : new UseOnContext(player, hand, hit);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        aim(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        if (event.getKey() == InputConstants.KEY_LALT || event.getKey() == InputConstants.KEY_RALT
            || event.getKey() == InputConstants.KEY_LCONTROL || event.getKey() == InputConstants.KEY_RCONTROL) {
            aim(Minecraft.getInstance());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void useAimedPosition(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem()) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        var context = aim(minecraft);
        var player = minecraft.player;
        if (context == null || context.getHand() != event.getHand() || player == null || minecraft.gameMode == null) {
            return;
        }
        boolean swing = event.shouldSwingHand();
        event.setCanceled(true);
        event.setSwingHand(false);
        if (!canReachTarget(player, context)) {
            return;
        }
        var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside());
        // 复用原版方块交互包，服务器仍以当前手持物、距离及世界形状决定是否放置。
        var result = minecraft.gameMode.useItemOn(player, context.getHand(), hit);
        if (swing && result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.CLIENT) {
            player.swing(context.getHand());
        }
    }

    private static boolean canReachTarget(Player player, UseOnContext context) {
        double reach = player.blockInteractionRange();
        Vec3 eye = player.getEyePosition();
        Vec3 target = context.getClickLocation();
        double distance = eye.distanceTo(target);
        if (distance > reach || !(player.level() instanceof ClientLevel level) || !level.hasChunkAt(context.getClickedPos())) {
            return false;
        }
        Vec3 end = target.add(target.subtract(eye).normalize().scale(0.0001));
        var ray = new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player);
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        return BlockGetter.traverseBlocks(eye, end, level, (world, pos) -> {
            var obstacle = clipTarget(world, pos, ray, partialTick);
            if (obstacle != null && eye.distanceTo(obstacle.getLocation()) + 0.0001 < distance) {
                return Boolean.FALSE;
            }
            return null;
        }, world -> Boolean.TRUE);
    }

    private static @Nullable BlockHitResult clipTarget(ClientLevel level, BlockPos pos, ClipContext ray, float partialTick) {
        var state = level.getBlockState(pos);
        var model = CubeSelection.target(level, pos, state, partialTick);
        if (model == null) {
            return level.clipWithInteractionOverride(ray.getFrom(), ray.getTo(), pos, ray.getBlockShape(state, level, pos), state);
        }
        var closest = model.clip(pos, ray.getFrom(), ray.getTo());
        var surfaces = ImprintedSurfaces.get(level, pos);
        if (surfaces != null) {
            for (var tile : surfaces.tilesAt(pos)) {
                if (!tile.wallpaper()) {
                    continue;
                }
                var hit = tile.selectionShape().clip(ray.getFrom(), ray.getTo(), pos);
                if (hit != null && (closest == null
                    || ray.getFrom().distanceToSqr(hit.getLocation()) < ray.getFrom().distanceToSqr(closest.getLocation()))) {
                    closest = hit;
                }
            }
        }
        return closest;
    }

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        var minecraft = Minecraft.getInstance();
        var context = aim(minecraft);
        if (context == null || minecraft.options.hideGui || minecraft.player == null) {
            cached = null;
            return;
        }
        var stack = context.getItemInHand();
        var pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        if (pattern == null || !(stack.getItem() instanceof ImprintedSheetItem item)) {
            return;
        }
        var frame = ImprintPlacement.frame(context, pattern);
        ClientLevel level = event.getLevel();
        long tick = level.getGameTime();
        if (cached == null || cached.level != level || cached.tick != tick || cached.pattern != pattern || cached.item != item
            || !cached.frame.equals(frame)) {
            cached = new Preview(level, tick, frame, pattern, item,
                canReachTarget(minecraft.player, context) && ImprintPlacement.canPlace(context));
        }
        int color = cached.valid ? 0xFF85EBAB : 0xFFEC5951;
        var geometry = new PlasticRenderGeometry();
        VertexConsumer lines = geometry.getBuffer(RenderTypes.lines());
        Vec3 offset = Vec3.atLowerCornerOf(frame.pos()).subtract(event.getCamera().position());
        double endX = frame.x() + pattern.width();
        double endY = frame.y() + pattern.height();
        double depth = frame.depth() + SURFACE_BIAS;
        Vec3 a = ImprintTile.point(frame.face(), frame.x(), frame.y(), depth).add(offset);
        Vec3 b = ImprintTile.point(frame.face(), frame.x(), endY, depth).add(offset);
        Vec3 c = ImprintTile.point(frame.face(), endX, endY, depth).add(offset);
        Vec3 d = ImprintTile.point(frame.face(), endX, frame.y(), depth).add(offset);
        line(lines, a, b, color);
        line(lines, b, c, color);
        line(lines, c, d, color);
        line(lines, d, a, color);
        event.getRenderState().setRenderData(PREVIEW, geometry);
    }

    private static void line(VertexConsumer lines, Vec3 a, Vec3 b, int color) {
        Vec3 normal = b.subtract(a).normalize();
        lines.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(color)
            .setNormal((float) normal.x, (float) normal.y, (float) normal.z).setLineWidth(2);
        lines.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(color)
            .setNormal((float) normal.x, (float) normal.y, (float) normal.z).setLineWidth(2);
    }

    @SubscribeEvent
    public static void submit(SubmitCustomGeometryEvent event) {
        var state = event.getLevelRenderState();
        var preview = state.getRenderData(PREVIEW);
        if (preview != null) {
            preview.submit(event.getPoseStack(), event.getSubmitNodeCollector(), state.cameraRenderState);
        }
    }

    private record Preview(ClientLevel level, long tick, ImprintPlacement.Frame frame, ImprintPattern pattern,
                           ImprintedSheetItem item, boolean valid) {
    }
}
