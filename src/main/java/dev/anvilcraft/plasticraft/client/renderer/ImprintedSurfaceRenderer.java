package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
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
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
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
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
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
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static dev.anvilcraft.plasticraft.client.renderer.ImprintCorners.coordinate;

/** 将已贴图案烘焙进区块网格，手持物品的预览使用同一组像素坐标。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class ImprintedSurfaceRenderer {
    // 简易溜槽等模型略大于原版选框。绘制正面时越过这层微小偏差，命中和碰撞仍使用原平面。
    private static final double SURFACE_BIAS = 1d / 512;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final double WALLPAPER_COVER_BIAS = 1d / 8192;
    private static final Identifier PIXEL = Identifier.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID, "block/imprint_pixel");
    private static final ContextKey<PlasticRenderGeometry> PREVIEW = new ContextKey<>(
        Identifier.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID, "imprint_preview"));
    private static @Nullable Preview cached;
    private static final ImprintAim AIM = new ImprintAim();
    private static final EntityStickerAim ENTITY_AIM = new EntityStickerAim();

    private ImprintedSurfaceRenderer() {
    }

    public static void clearEntityAim() {
        ENTITY_AIM.clear();
        AIM.clear();
        cached = null;
    }

    @SubscribeEvent
    public static void addGeometry(AddSectionGeometryEvent event) {
        BlockPos origin = event.getSectionOrigin();
        ImprintedSurfaces data = ImprintedSurfaces.get(event.getLevel(), origin);
        if (data == null) {
            return;
        }
        var tiles = data.section(origin.getY());
        if (tiles.isEmpty()) {
            return;
        }
        var minecraft = Minecraft.getInstance();
        var atlas = minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        var models = minecraft.getModelManager().getBlockStateModelSet();
        var ink = atlas.getSprite(PIXEL);
        var level = event.getLevel();
        var nearby = neighboringTiles(origin, tiles, edge -> ImprintedSurfaces.get(level, edge));
        event.addRenderer(context -> renderSection(origin, tiles, nearby, ink, atlas::getSprite, models,
            context.getRegion(), context::getOrCreateChunkBuffer));
    }

    static void renderSection(BlockPos origin, List<ImprintTile> tiles, Map<BlockPos, List<ImprintTile>> nearby, TextureAtlasSprite ink,
                              Function<Identifier, TextureAtlasSprite> materialSprites, BlockStateModelSet models,
                              BlockAndTintGetter region, Function<ChunkSectionLayer, SectionBufferBuilder> getBuffer) {
        var section = new ImprintCorners.Section(nearby);
        var occlusion = new ImprintOcclusion();
        Map<BlockPos, Host> hosts = new HashMap<>();
        Map<ChunkSectionLayer, SectionBufferBuilder> layers = new EnumMap<>(ChunkSectionLayer.class);
        Function<ChunkSectionLayer, SectionBufferBuilder> buffers = layer -> layers.computeIfAbsent(layer, getBuffer);
        Map<Identifier, TextureAtlasSprite> materials = new HashMap<>();
        float[] shades = new float[DIRECTIONS.length];
        int[] tints = new int[DIRECTIONS.length];
        for (var side : DIRECTIONS) {
            shades[side.ordinal()] = region.cardinalLighting().byFace(side);
            tints[side.ordinal()] = ARGB.scaleRGB(-1, shades[side.ordinal()]);
        }
        for (var tile : tiles) {
            var host = hosts.computeIfAbsent(tile.pos(), pos -> {
                var state = region.getBlockState(pos);
                boolean opaque = opaqueState(state) && occlusion.opaque(models, region, pos, state);
                return new Host(Vec3.atLowerCornerOf(pos.subtract(origin)), lights(region, pos), opaque);
            });
            var material = materials.computeIfAbsent(tile.material().sprite(tile.color()), materialSprites);
            boolean hideBack = hidesBack(tile, host.opaque);
            renderTile(tile, host.offset, ink, material, section, buffers, host.lights, tints, shades[tile.face().ordinal()], hideBack);
        }
    }

    static Map<BlockPos, List<ImprintTile>> neighboringTiles(BlockPos origin, List<ImprintTile> tiles,
                                                            Function<BlockPos, @Nullable ImprintedSurfaces> lookup) {
        Map<BlockPos, List<ImprintTile>> neighbors = new HashMap<>();
        for (var tile : tiles) {
            neighbors.computeIfAbsent(tile.pos(), ignored -> new ArrayList<>()).add(tile);
        }
        Set<BlockPos> sections = new HashSet<>();
        for (var pos : neighbors.keySet()) {
            int x = pos.getX() - origin.getX();
            int y = pos.getY() - origin.getY();
            int z = pos.getZ() - origin.getZ();
            for (int dx = x == 0 ? -1 : 0; dx <= (x == 15 ? 1 : 0); dx++) {
                for (int dy = y == 0 ? -1 : 0; dy <= (y == 15 ? 1 : 0); dy++) {
                    for (int dz = z == 0 ? -1 : 0; dz <= (z == 15 ? 1 : 0); dz++) {
                        if (dx != 0 || dy != 0 || dz != 0) {
                            sections.add(origin.offset(dx * 16, dy * 16, dz * 16));
                        }
                    }
                }
            }
        }
        for (var edge : sections) {
            var neighbor = lookup.apply(edge);
            if (neighbor == null) {
                continue;
            }
            for (var tile : neighbor.section(edge.getY())) {
                var pos = tile.pos();
                if (inBorder(pos.getX() - origin.getX()) && inBorder(pos.getY() - origin.getY()) && inBorder(pos.getZ() - origin.getZ())) {
                    neighbors.computeIfAbsent(pos, ignored -> new ArrayList<>()).add(tile);
                }
            }
        }
        return neighbors;
    }

    private static boolean inBorder(int coordinate) {
        return coordinate >= -1 && coordinate <= 16;
    }

    static boolean opaqueState(BlockState state) {
        return state.isSolidRender() && state.getRenderShape() == RenderShape.MODEL && !state.hasOffsetFunction();
    }

    static boolean hidesBack(ImprintTile tile, boolean opaqueHost) {
        return opaqueHost && !tile.wallpaper() && tile.depth() == 1;
    }

    private record Host(Vec3 offset, int[] lights, boolean opaque) {
    }

    private static int[] lights(BlockAndTintGetter region, BlockPos pos) {
        int center = LightCoordsUtil.getLightCoords(region, pos);
        int[] result = new int[DIRECTIONS.length];
        for (Direction side : DIRECTIONS) {
            result[side.ordinal()] = LightCoordsUtil.max(center, LightCoordsUtil.getLightCoords(region, pos.relative(side)));
        }
        return result;
    }

    static void renderTile(ImprintTile tile, Vec3 offset, TextureAtlasSprite ink, TextureAtlasSprite material,
                           ImprintCorners.Section section, Function<ChunkSectionLayer, SectionBufferBuilder> buffers,
                           int[] lights, int[] tints, float frontShade, boolean hideBack) {
        Direction front = tile.face();
        float u = ink.getU(0.5f);
        float v = ink.getV(0.5f);
        int light = lights[front.ordinal()];
        var corners = section.at(tile.pos());
        drawInk(tile, section.visibleWallpaper(tile), corners, offset, buffers, SURFACE_BIAS, frontShade, light, u, v);
        drawInk(tile, section.coveredWallpaper(tile), corners, offset, buffers,
            SURFACE_BIAS - WALLPAPER_COVER_BIAS, frontShade, light, u, v);
        for (var edge : section.rim(tile)) {
            var buffer = buffers.apply(inkLayer(edge.color()));
            int tint = ARGB.scaleRGB(edge.color(), frontShade);
            corners.emit(tile, edge, SURFACE_BIAS, face -> inkFace(buffer, front, face, offset, tint, u, v, light));
        }
        if (hideBack) {
            return;
        }
        var plastic = buffers.apply(tile.material().isTransparent() ? ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.SOLID);
        Direction back = front.getOpposite();
        double backDepth = tile.wallpaper() ? tile.backDepth() : tile.depth();
        for (var area : tile.coverageAreas()) {
            materialFace(plastic, material, back, corners(tile, area, backDepth), true, offset,
                tints[back.ordinal()], lights[back.ordinal()]);
        }
        if (tile.wallpaper()) {
            for (var edge : section.materialRim(tile)) {
                Direction side = edge.side().direction(front);
                materialFace(plastic, material, side, edge.wall(tile, tile.depth(), backDepth), false,
                    offset, tints[side.ordinal()], lights[side.ordinal()]);
            }
        }
    }

    private static void drawInk(ImprintTile tile, List<ImprintTile.Area> areas, ImprintCorners corners, Vec3 offset,
                                Function<ChunkSectionLayer, SectionBufferBuilder> buffers, double bias, float shade,
                                int light, float u, float v) {
        for (var area : areas) {
            var buffer = buffers.apply(inkLayer(area.color()));
            int tint = ARGB.scaleRGB(area.color(), shade);
            corners.front(tile, corners(tile, area, tile.depth() + bias), bias,
                patch -> inkFace(buffer, tile.face(), patch, offset, tint, u, v, light));
        }
    }

    private static ChunkSectionLayer inkLayer(int color) {
        return color >>> 24 == 255 ? ChunkSectionLayer.SOLID : ChunkSectionLayer.TRANSLUCENT;
    }

    private static void inkFace(
        SectionBufferBuilder buffer, Direction face, Vec3[] corners, Vec3 offset, int tint, float u, float v, int light
    ) {
        long uv = UVPair.pack(u, v);
        var quad = new BakedQuad(point(corners[0]), point(corners[1]), point(corners[2]), point(corners[3]),
            uv, uv, uv, uv, face, null);
        buffer.addFluidQuad((float) offset.x, (float) offset.y, (float) offset.z, quad, tint, 255, light);
    }

    private static Vector3f point(Vec3 local) {
        // 区块缓冲区单独量化方块位置，面内坐标保留倒角和壁纸叠层的精度。
        return new Vector3f(coordinate(local.x, 0), coordinate(local.y, 0), coordinate(local.z, 0));
    }

    private static Vec3[] corners(ImprintTile tile, ImprintTile.Area area, double depth) {
        return new Vec3[]{tile.point(area.x(), area.y(), depth), tile.point(area.x(), area.endY(), depth),
            tile.point(area.endX(), area.endY(), depth), tile.point(area.endX(), area.y(), depth)};
    }

    private static void materialFace(
        SectionBufferBuilder buffer, TextureAtlasSprite sprite, Direction face, Vec3[] corners, boolean reverse,
        Vec3 offset, int tint, int light
    ) {
        Vec3 a = corners[reverse ? 3 : 0];
        Vec3 b = corners[reverse ? 2 : 1];
        Vec3 c = corners[reverse ? 1 : 2];
        Vec3 d = corners[reverse ? 0 : 3];
        var quad = new BakedQuad(point(a), point(b), point(c), point(d),
            materialUv(sprite, face, a), materialUv(sprite, face, b),
            materialUv(sprite, face, c), materialUv(sprite, face, d), face, null);
        buffer.addFluidQuad((float) offset.x, (float) offset.y, (float) offset.z, quad, tint, 255, light);
    }

    private static long materialUv(TextureAtlasSprite sprite, Direction face, Vec3 p) {
        var layout = UniversalPlasticShape.TEXTURE_LAYOUT;
        var region = UniversalPlasticShape.uv(face);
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
        return UVPair.pack(sprite.getU(atlasU), sprite.getV(atlasV));
    }

    private static @Nullable UseOnContext aim(Minecraft minecraft) {
        var player = minecraft.player;
        if (player == null || player.isSpectator() || minecraft.gui.screen() != null || !minecraft.isWindowActive()) {
            clearEntityAim();
            return null;
        }
        InteractionHand hand = player.getMainHandItem().getItem() instanceof ImprintedSheetItem
            ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var stack = player.getItemInHand(hand);
        var pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        if (!(stack.getItem() instanceof ImprintedSheetItem) || pattern == null) {
            clearEntityAim();
            return null;
        }
        if (stack.getItem() instanceof ImprintedSheetItem sheet && !sheet.wallpaper()) {
            var contact = ENTITY_AIM.resolve(minecraft, hand);
            if (contact != null || EntityStickerAim.plasticHit(minecraft)) {
                AIM.clear();
                return null;
            }
        } else {
            ENTITY_AIM.clear();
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
        if (ENTITY_AIM.use(minecraft, event)) {
            return;
        }
        var context = aim(minecraft);
        var player = minecraft.player;
        if (context == null || context.getHand() != event.getHand() || player == null || minecraft.gameMode == null) {
            return;
        }
        final boolean swing = event.shouldSwingHand();
        event.setCanceled(true);
        event.setSwingHand(false);
        if (!canReachTarget(player, context)) {
            return;
        }
        var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside());
        // 复用原版方块交互包，服务器仍以当前手持物、距离及世界形状决定是否放置。
        var result = minecraft.gameMode.useItemOn(player, context.getHand(), hit);
        if (swing && result instanceof InteractionResult.Success success
            && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
            player.swing(context.getHand(), SwingAnimation.DEFAULT, false);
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
        if (!minecraft.gui.hud.isHidden() && EntityStickerAim.plasticHit(minecraft)) {
            var preview = ENTITY_AIM.preview(minecraft, event.getCamera().position());
            if (preview != null) {
                event.getRenderState().setRenderData(PREVIEW, preview);
                cached = null;
                return;
            }
        }
        var context = aim(minecraft);
        if (context == null || minecraft.gui.hud.isHidden() || minecraft.player == null) {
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
        VertexConsumer lines = geometry.getBuffer(RenderTypes.linesTranslucentNoDepthWrite());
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
