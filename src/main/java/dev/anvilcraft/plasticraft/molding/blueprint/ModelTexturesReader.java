package dev.anvilcraft.plasticraft.molding.blueprint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.anvilcraft.plasticraft.molding.model.CubeFaces;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 在导入线程解析实际引用的图片和帧表。服务器收到的模型只含像素和 UV，不含本机文件路径。 */
final class ModelTexturesReader {
    private static final String[] FACES = {"west", "east", "down", "up", "north", "south"};
    // 将原版左上角起算的 UV 转成烘焙器六个面的首顶点。
    private static final int[] CORNERS = {1, 2, 1, 0, 2, 1};
    private static final String PNG = "data:image/png;base64,";
    private final JsonObject root;
    private final @Nullable Path folder;
    private final @Nullable ResourceManager resources;
    private static final Reference MISSING = new Reference(-1, 16, 16);
    private final Map<String, Reference> references = new HashMap<>();
    private final Map<String, Integer> textureIds = new HashMap<>();
    private final int uvWidth;
    private final int uvHeight;
    private final List<MoldingTextures.Image> images = new ArrayList<>();
    private final List<int[]> pixels = new ArrayList<>();
    private int remaining = MoldingTextures.MAX_PIXELS;

    ModelTexturesReader(JsonObject root, @Nullable Path folder, @Nullable ResourceManager resources) {
        this.root = root;
        this.folder = folder;
        this.resources = resources;
        var resolution = object(root, "resolution");
        this.uvWidth = number(resolution, "width", 16);
        this.uvHeight = number(resolution, "height", 16);
        if (root.has("textures") && root.get("textures").isJsonArray()) {
            JsonArray entries = root.getAsJsonArray("textures");
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).isJsonObject()) {
                    var texture = entries.get(i).getAsJsonObject();
                    this.textureIds.put(Integer.toString(i), i);
                    this.textureIds.putIfAbsent(string(texture, "id", ""), i);
                    this.textureIds.putIfAbsent(string(texture, "uuid", ""), i);
                }
            }
        }
    }

    MoldingTextures textures() {
        return MoldingTextures.create(this.images, this.pixels);
    }

    CubeFaces faces(JsonObject element, boolean blockbench) throws BlueprintException {
        if (!this.root.has("textures") && !element.has("faces")) {
            return CubeFaces.EMPTY;
        }
        JsonObject faces = object(element, "faces");
        boolean projectBox = flag(this.root, "box_uv", flag(object(this.root, "meta"), "box_uv",
            faces.size() == 0 && element.has("uv_offset")));
        boolean box = blockbench && flag(element, "box_uv", projectBox);
        boolean inherited = !blockbench && !this.root.has("elements");
        if (faces.size() == 0 && !box && !inherited) {
            return CubeFaces.EMPTY;
        }
        List<FaceUv> result = new ArrayList<>(6);
        for (int i = 0; i < FACES.length; i++) {
            JsonObject face = object(faces, FACES[i]);
            if (face.has("texture") && face.get("texture").isJsonNull() || !inherited && !box && !faces.has(FACES[i])) {
                result.add(FaceUv.HIDDEN);
                continue;
            }
            String ref = string(face, "texture", inherited ? this.parentFace(i) : box ? "0" : "");
            Reference image = this.resolve(ref, blockbench);
            if (image.index < 0) {
                result.add(FaceUv.PLAIN);
                continue;
            }
            float[] uv;
            if (box) {
                uv = boxUv(element, i);
            } else if (face.has("uv")) {
                uv = numbers(face.getAsJsonArray("uv"), 4);
            } else if (inherited) {
                uv = new float[]{0, 0, 16, 16};
            } else {
                uv = defaultUv(element, i);
            }
            int rotation = number(face, "rotation", 0);
            if (rotation % 90 != 0) {
                throw new BlueprintException("invalid_model", "Unsupported face rotation");
            }
            result.add(new FaceUv(image.index, uv[0] / image.width, uv[1] / image.height, uv[2] / image.width, uv[3] / image.height,
                Math.floorMod(CORNERS[i] + rotation / 90, 4)));
        }
        return new CubeFaces(result);
    }

    private String parentFace(int face) {
        String parent = string(this.root, "parent", "");
        if (parent.endsWith("cube_all")) {
            return "#all";
        }
        if (parent.endsWith("cube_column")) {
            return face == 2 || face == 3 ? "#end" : "#side";
        }
        if (parent.endsWith("cube_bottom_top")) {
            return face == 3 ? "#top" : face == 2 ? "#bottom" : "#side";
        }
        if (parent.endsWith("orientable")) {
            return face == 4 ? "#front" : face == 2 || face == 3 ? "#top" : "#side";
        }
        return "#" + FACES[face];
    }

    private record Reference(int index, int width, int height) {
    }

    private Reference resolve(String ref, boolean blockbench) throws BlueprintException {
        if (ref.isBlank()) {
            return MISSING;
        }
        Reference known = this.references.get(ref);
        if (known != null) {
            return known;
        }
        if (blockbench) {
            Integer index = this.textureIds.get(ref);
            if (index == null) {
                return MISSING;
            }
            String key = index.toString();
            Reference image = this.references.get(key);
            if (image == null) {
                image = this.load(key, this.root.getAsJsonArray("textures").get(index).getAsJsonObject(), true);
                this.references.put(key, image);
            }
            this.references.put(ref, image);
            return image;
        }
        JsonObject names = object(this.root, "textures");
        var aliases = new ArrayList<String>();
        while (ref.startsWith("#") && !this.references.containsKey(ref)) {
            aliases.add(ref);
            // 循环引用与缺图都保留默认塑料表面。
            this.references.put(ref, MISSING);
            ref = string(names, ref.substring(1), "");
        }
        Reference image = ref.isBlank() ? MISSING : this.references.get(ref);
        if (image == null) {
            image = this.load(ref, new JsonObject(), false);
            this.references.put(ref, image);
        }
        for (String alias : aliases) {
            this.references.put(alias, image);
        }
        return image;
    }

    private Reference load(String ref, JsonObject source, boolean blockbench) throws BlueprintException {
        try {
            byte[] png = null;
            byte[] metadata = null;
            String data = string(source, "source", "");
            if (data.startsWith(PNG)) {
                png = Base64.getDecoder().decode(data.substring(PNG.length()));
            } else {
                String name = blockbench ? string(source, "relative_path", "") : ref;
                if (name.isBlank()) {
                    name = string(source, "name", "");
                }
                if (name.isBlank()) {
                    return MISSING;
                }
                ResourceLocation file = blockbench ? null : ResourceLocation.tryParse(name);
                String path = file == null ? name : file.getPath();
                if (!path.endsWith(".png")) {
                    path += ".png";
                }
                var local = this.localImage(path, file);
                if (local != null) {
                    png = read(local);
                    Path animation = local.resolveSibling(local.getFileName() + ".mcmeta");
                    if (Files.isRegularFile(animation, LinkOption.NOFOLLOW_LINKS)) {
                        metadata = read(animation);
                    }
                } else if (file != null && this.resources != null) {
                    var id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), "textures/" + path);
                    var resource = this.resources.getResource(id);
                    if (resource.isPresent()) {
                        try (var input = resource.get().open()) {
                            png = read(input);
                        }
                        var animation = this.resources.getResource(id.withSuffix(".mcmeta"));
                        if (animation.isPresent()) {
                            try (var input = animation.get().open()) {
                                metadata = read(input);
                            }
                        }
                    }
                }
            }
            if (png == null) {
                return MISSING;
            }
            JsonObject animation = null;
            if (metadata != null) {
                var config = JsonParser.parseString(new String(metadata, StandardCharsets.UTF_8)).getAsJsonObject();
                if (config.has("animation") && config.get("animation").isJsonObject()) {
                    animation = config.getAsJsonObject("animation");
                }
            }
            int index = this.addImage(png, source, animation, blockbench);
            int width = blockbench ? number(source, "uv_width", this.uvWidth) : 16;
            int height = blockbench ? number(source, "uv_height", this.uvHeight) : 16;
            if (width <= 0 || height <= 0) {
                throw new IOException("Invalid UV resolution");
            }
            return new Reference(index, width, height);
        } catch (IOException | RuntimeException exception) {
            throw new BlueprintException("invalid_model", "Invalid model texture " + ref + ": " + exception.getMessage(), exception);
        }
    }

    private @Nullable Path localImage(String path, @Nullable ResourceLocation file) throws IOException {
        if (this.folder == null || path.isBlank()) {
            return null;
        }
        Path root = this.folder;
        Path relative = Path.of(path);
        if (relative.isAbsolute() || relative.getFileName() == null) {
            return null;
        }
        List<Path> paths = new ArrayList<>();
        if (file != null) {
            paths.add(root.resolve("assets").resolve(file.getNamespace()).resolve("textures").resolve(relative));
            paths.add(root.resolve("textures").resolve(relative));
        }
        paths.add(root.resolve(relative));
        paths.add(root.resolve(relative.getFileName()));
        for (Path candidate : paths) {
            // 模型提供的外部路径不能越过玩家选定的导入目录，链接指向的文件也要检查。
            if (candidate.normalize().startsWith(root) && Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS)
                && candidate.toRealPath().startsWith(root)) {
                return candidate;
            }
        }
        return null;
    }

    private static byte[] read(Path path) throws IOException {
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            return read(input);
        }
    }

    private static byte[] read(InputStream stream) throws IOException {
        byte[] bytes = stream.readNBytes(MoldingBlueprintImporter.MAX_SOURCE_BYTES + 1);
        if (bytes.length > MoldingBlueprintImporter.MAX_SOURCE_BYTES) {
            throw new IOException("Texture exceeds the import size limit");
        }
        return bytes;
    }

    private int addImage(byte[] png, JsonObject source, @Nullable JsonObject animation, boolean blockbench) throws IOException {
        if (this.images.size() >= MoldingTextures.MAX_IMAGES) {
            throw new IOException("Too many model textures");
        }
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
            var reader = ImageIO.getImageReadersByFormatName("PNG").next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > this.remaining) {
                    throw new IOException("Model texture pixel budget exceeded");
                }
                int frameWidth = width;
                int frameHeight = height;
                if (animation != null) {
                    int size = Math.min(width, height);
                    frameWidth = number(animation, "width", animation.has("height") ? width : size);
                    frameHeight = number(animation, "height", animation.has("width") ? height : size);
                } else if (blockbench) {
                    int uvWidth = number(source, "uv_width", this.uvWidth);
                    int uvHeight = number(source, "uv_height", this.uvHeight);
                    int size = uvWidth <= 0 ? 0 : (int) ((long) width * uvHeight / uvWidth);
                    if (size > 0 && height > size && height % size == 0) {
                        frameHeight = size;
                    }
                }
                if (frameWidth <= 0 || frameHeight <= 0 || width % frameWidth != 0 || height % frameHeight != 0) {
                    throw new IOException("Invalid model frame dimensions");
                }
                int columns = width / frameWidth;
                int count = columns * (height / frameHeight);
                if (count > MoldingTextures.MAX_FRAMES) {
                    throw new IOException("Too many model animation frames");
                }
                var sequence = frames(source, animation, count);
                boolean interpolate = animation == null ? flag(source, "frame_interpolate", false) : flag(animation, "interpolate", false);
                var image = new MoldingTextures.Image(frameWidth, frameHeight, count, interpolate, sequence);
                var bitmap = reader.read(0);
                int[] colors = new int[width * height];
                for (int i = 0; i < count; i++) {
                    bitmap.getRGB(i % columns * frameWidth, i / columns * frameHeight, frameWidth, frameHeight,
                        colors, i * frameWidth * frameHeight, frameWidth);
                }
                this.remaining -= colors.length;
                this.images.add(image);
                this.pixels.add(colors);
                return this.images.size() - 1;
            } finally {
                reader.dispose();
            }
        }
    }

    private static List<MoldingTextures.Frame> frames(JsonObject source, @Nullable JsonObject animation, int count) {
        int time = animation == null ? number(source, "frame_time", 1) : number(animation, "frametime", 1);
        var result = new ArrayList<MoldingTextures.Frame>();
        if (animation != null && animation.has("frames")) {
            for (JsonElement code : animation.getAsJsonArray("frames")) {
                if (result.size() >= MoldingTextures.MAX_FRAMES) {
                    throw new IllegalArgumentException("Too many animation steps");
                }
                if (code.isJsonObject()) {
                    var frame = code.getAsJsonObject();
                    result.add(new MoldingTextures.Frame(number(frame, "index", -1), number(frame, "time", time)));
                } else {
                    result.add(new MoldingTextures.Frame(code.getAsInt(), time));
                }
            }
        }
        String type = string(source, "frame_order_type", "loop");
        String order = string(source, "frame_order", "").trim();
        if (animation == null && type.equals("custom") && !order.isEmpty()) {
            for (String entry : order.split("\\s+", MoldingTextures.MAX_FRAMES + 1)) {
                String[] parts = entry.split(":", 2);
                result.add(new MoldingTextures.Frame(Integer.parseInt(parts[0]), parts.length == 1 ? time : Integer.parseInt(parts[1])));
            }
        }
        if (result.isEmpty()) {
            for (int i = 0; i < count; i++) {
                result.add(new MoldingTextures.Frame(type.equals("backwards") ? count - i - 1 : i, time));
            }
            if (type.equals("back_and_forth")) {
                for (int i = count - 2; i > 0; i--) {
                    result.add(new MoldingTextures.Frame(i, time));
                }
            }
        }
        return result;
    }

    private static float[] boxUv(JsonObject element, int face) {
        float[] from = numbers(element.getAsJsonArray("from"), 3);
        float[] to = numbers(element.getAsJsonArray("to"), 3);
        float[] offset = element.has("uv_offset") ? numbers(element.getAsJsonArray("uv_offset"), 2) : new float[2];
        float x = Math.abs(to[0] - from[0]);
        float y = Math.abs(to[1] - from[1]);
        float z = Math.abs(to[2] - from[2]);
        float u = offset[0];
        float v = offset[1];
        boolean mirror = flag(element, "mirror_uv", false);
        float[] uv = switch (mirror && face < 2 ? 1 - face : face) {
            case 0 -> new float[]{u + z + x, v + z, u + z + x + z, v + z + y};
            case 1 -> new float[]{u, v + z, u + z, v + z + y};
            case 2 -> new float[]{u + z + x + x, v, u + z + x, v + z};
            case 3 -> new float[]{u + z + x, v + z, u + z, v};
            case 4 -> new float[]{u + z, v + z, u + z + x, v + z + y};
            default -> new float[]{u + z + x + z, v + z, u + z + x + z + x, v + z + y};
        };
        return mirror ? new float[]{uv[2], uv[1], uv[0], uv[3]} : uv;
    }

    private static float[] defaultUv(JsonObject element, int face) {
        float[] from = numbers(element.getAsJsonArray("from"), 3);
        float[] to = numbers(element.getAsJsonArray("to"), 3);
        return switch (face) {
            case 0 -> new float[]{from[2], 16 - to[1], to[2], 16 - from[1]};
            case 1 -> new float[]{16 - to[2], 16 - to[1], 16 - from[2], 16 - from[1]};
            case 2 -> new float[]{from[0], 16 - to[2], to[0], 16 - from[2]};
            case 3 -> new float[]{from[0], from[2], to[0], to[2]};
            case 4 -> new float[]{16 - to[0], 16 - to[1], 16 - from[0], 16 - from[1]};
            default -> new float[]{from[0], 16 - to[1], to[0], 16 - from[1]};
        };
    }

    private static float[] numbers(JsonArray values, int length) {
        if (values.size() != length) {
            throw new IllegalArgumentException("Invalid UV dimensions");
        }
        float[] result = new float[length];
        for (int i = 0; i < length; i++) {
            result[i] = values.get(i).getAsFloat();
        }
        return result;
    }

    private static JsonObject object(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonObject() ? obj.getAsJsonObject(key) : new JsonObject();
    }

    private static String string(JsonObject obj, String key, String fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : fallback;
    }

    private static int number(JsonObject obj, String key, int fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsInt() : fallback;
    }

    private static boolean flag(JsonObject obj, String key, boolean fallback) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsBoolean() : fallback;
    }
}
