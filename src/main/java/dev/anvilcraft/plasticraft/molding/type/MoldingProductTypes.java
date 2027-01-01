package dev.anvilcraft.plasticraft.molding.type;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingAnvilShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingCauldronShapeAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingCauldronShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingFunctionalAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.bake.MoldingNegativeCavityAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingTrayShapeAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingTrayShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingVolumeMask;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** 当前版本注册的制品类型。顺序同时是类型叠加层的稳定显示顺序。 */
public final class MoldingProductTypes {
    public static final Identifier NORMAL_ID = AnvilcraftPlasticraft.of("normal");
    public static final Identifier CRATE_ID = AnvilcraftPlasticraft.of("crate");
    public static final Identifier RESIN_CRATE_ID = AnvilcraftPlasticraft.of("hardened_resin_crate");
    public static final Identifier TANK_ID = AnvilcraftPlasticraft.of("tank");
    public static final Identifier CHUTE_ID = AnvilcraftPlasticraft.of("chute");
    public static final Identifier ANVIL_ID = AnvilcraftPlasticraft.of("anvil");
    public static final Identifier CAULDRON_ID = AnvilcraftPlasticraft.of("cauldron");
    public static final Identifier LARGE_CAULDRON_ID = AnvilcraftPlasticraft.of("large_cauldron");
    public static final Identifier TRAY_ID = AnvilcraftPlasticraft.of("tray");
    public static final Identifier SEAT_ID = AnvilcraftPlasticraft.of("seat");
    public static final Identifier BOTTLE_CAP_ID = AnvilcraftPlasticraft.of("bottle_cap");
    public static final Identifier WALLPAPER_ID = AnvilcraftPlasticraft.of("wallpaper");
    public static final Identifier STICKER_ID = AnvilcraftPlasticraft.of("sticker");
    private static final Map<Identifier, MoldingProductType> TYPES = createTypes();

    private MoldingProductTypes() {
    }

    public static List<MoldingProductType> values() {
        synchronized (TYPES) {
            return List.copyOf(TYPES.values());
        }
    }

    public static Optional<MoldingProductType> get(Identifier id) {
        synchronized (TYPES) {
            return Optional.ofNullable(TYPES.get(id));
        }
    }

    public static boolean isRegistered(Identifier id) {
        synchronized (TYPES) {
            return TYPES.containsKey(id);
        }
    }

    public static boolean isCrate(Identifier id) {
        return storageKind(id) == MoldingProductType.StorageKind.ITEMS;
    }

    public static boolean supportsTerminal(Identifier id) {
        return isCrate(id) && !RESIN_CRATE_ID.equals(id);
    }

    /** 仅指储罐本身；炼药锅同样存流体，需要「能存流体」语义时用 {@link #holdsFluids}。 */
    public static boolean isTank(Identifier id) {
        return TANK_ID.equals(id);
    }

    public static boolean isCauldron(Identifier id) {
        return CAULDRON_ID.equals(id) || LARGE_CAULDRON_ID.equals(id);
    }

    public static boolean isLargeCauldron(Identifier id) {
        return LARGE_CAULDRON_ID.equals(id);
    }

    public static boolean holdsFluids(Identifier id) {
        return storageKind(id) == MoldingProductType.StorageKind.FLUIDS;
    }

    public static boolean isChute(Identifier id) {
        return CHUTE_ID.equals(id);
    }

    public static boolean isAnvil(Identifier id) {
        return ANVIL_ID.equals(id);
    }

    public static boolean isTray(Identifier id) {
        return storageKind(id) == MoldingProductType.StorageKind.TRAY;
    }

    public static boolean isImprint(Identifier id) {
        return WALLPAPER_ID.equals(id) || STICKER_ID.equals(id);
    }

    public static boolean selectable(Identifier id) {
        synchronized (TYPES) {
            return Optional.ofNullable(TYPES.get(id)).map(MoldingProductType::selectable).orElse(false);
        }
    }

    public static MoldingProductType.StorageKind storageKind(Identifier id) {
        synchronized (TYPES) {
            return Optional.ofNullable(TYPES.get(id))
                .map(MoldingProductType::storageKind)
                .orElse(MoldingProductType.StorageKind.NONE);
        }
    }

    public static int unitsPerCapacity(Identifier id) {
        synchronized (TYPES) {
            return Optional.ofNullable(TYPES.get(id)).map(MoldingProductType::unitsPerCapacity).orElse(0);
        }
    }

    public static int capacityFor(Identifier id, int cavityVolume) {
        synchronized (TYPES) {
            return Optional.ofNullable(TYPES.get(id)).map(type -> type.capacityFor(cavityVolume)).orElse(0);
        }
    }

    public static boolean validateCapacity(Identifier id, int capacity, MoldingVolumeMask cavityMask) {
        MoldingProductType type;
        synchronized (TYPES) {
            type = TYPES.get(id);
        }
        return type == null ? capacity == 0 : type.validateCapacity(capacity, cavityMask);
    }

    public static MoldingTypeValidation validate(Identifier id, MoldingFunctionalAnalysis analysis) {
        MoldingProductType type;
        synchronized (TYPES) {
            type = TYPES.get(id);
        }
        return type == null
            ? MoldingTypeValidation.invalid("unknown_type")
            : type.validate(analysis);
    }

    public static MoldingTypeValidation validate(
        Identifier id,
        EditableMoldingModel model,
        BakedMoldingModel baked
    ) {
        MoldingProductType type;
        synchronized (TYPES) {
            type = TYPES.get(id);
        }
        return type == null
            ? MoldingTypeValidation.invalid("unknown_type")
            : usesNegativeCavitySemantics(id)
                ? type.validate(functionalAnalysis(id, model, baked))
                : type.validate(model, baked);
    }

    public static MoldingFunctionalAnalysis functionalAnalysis(
        Identifier id,
        EditableMoldingModel model,
        BakedMoldingModel baked
    ) {
        if (CRATE_ID.equals(id) || TANK_ID.equals(id)) {
            return MoldingNegativeCavityAnalyzer.analyzeSealed(model, baked);
        }
        if (isCauldron(id)) return MoldingNegativeCavityAnalyzer.analyzeCauldron(model, baked);
        return baked.functionalAnalysis();
    }

    /** 成品与切割器共用功能分析选出的内腔，开顶容器采用与容量一致的掩码。 */
    public static MoldingVolumeMask cavityMask(Identifier id, MoldingFunctionalAnalysis analysis) {
        return analysis.cauldronShape().valid() && isCauldron(id) ? analysis.cauldronShape().cavityMask() : analysis.cavityMask();
    }

    static boolean usesNegativeCavitySemantics(Identifier id) {
        return CRATE_ID.equals(id) || TANK_ID.equals(id) || isCauldron(id);
    }

    public static boolean requiresPrinting(Identifier id) {
        synchronized (TYPES) {
            return Optional.ofNullable(TYPES.get(id))
                .map(MoldingProductType::requiresPrinting)
                .orElse(false);
        }
    }

    /** 供未来模块追加策略类型，内置 ID 的顺序和含义保持不变。 */
    public static void register(MoldingProductType type) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(type.id(), "type.id");
        Objects.requireNonNull(type.translationKey(), "type.translationKey");
        Objects.requireNonNull(type.productNameSuffixKey(), "type.productNameSuffixKey");
        synchronized (TYPES) {
            if (TYPES.putIfAbsent(type.id(), type) != null) {
                throw new IllegalStateException("Duplicate molding product type " + type.id());
            }
        }
    }

    private static Map<Identifier, MoldingProductType> createTypes() {
        Map<Identifier, MoldingProductType> types = new LinkedHashMap<>();
        register(types, new SimpleType(
            NORMAL_ID,
            MoldingProductType.StorageKind.NONE,
            0,
            "item.anvilcraftplasticraft.molded_product_suffix.block"
        ));
        register(types, new SimpleType(
            CRATE_ID,
            MoldingProductType.StorageKind.ITEMS,
            1,
            typeTranslationKey(CRATE_ID)
        ));
        register(types, new SimpleType(
            TANK_ID,
            MoldingProductType.StorageKind.FLUIDS,
            171,
            typeTranslationKey(TANK_ID)
        ));
        register(types, new MoldingChute());
        register(types, new ResinCrateType());
        register(types, new AnvilType());
        register(types, new CauldronType());
        register(types, new LargeCauldronType());
        register(types, new TrayType());
        register(types, new SimpleType(SEAT_ID, MoldingProductType.StorageKind.NONE, 0, typeTranslationKey(SEAT_ID)));
        register(types, new MoldingBottleCap());
        register(types, new ImprintType(WALLPAPER_ID));
        register(types, new ImprintType(STICKER_ID));
        return types;
    }

    private static String typeTranslationKey(Identifier id) {
        return "screen.anvilcraftplasticraft.molding.type." + id.getPath();
    }

    private static void register(Map<Identifier, MoldingProductType> types, MoldingProductType type) {
        if (types.putIfAbsent(type.id(), type) != null) {
            throw new IllegalStateException("Duplicate molding product type " + type.id());
        }
    }

    private record ImprintType(Identifier id) implements MoldingProductType {
        @Override
        public String translationKey() {
            return typeTranslationKey(this.id);
        }

        @Override
        public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
            return MoldingTypeValidation.invalid("requires_imprinting");
        }
    }

    private record SimpleType(
        Identifier id,
        MoldingProductType.StorageKind storageKind,
        int unitsPerCapacity,
        String productNameSuffixKey
    ) implements MoldingProductType {
        @Override
        public String translationKey() {
            return typeTranslationKey(this.id);
        }

        @Override
        public MoldingProductType.StorageKind storageKind() {
            return this.storageKind;
        }

        @Override
        public int capacityFor(int cavityVolume) {
            return CRATE_ID.equals(this.id)
                ? Math.multiplyExact(cavityVolume, 2)
                : MoldingProductType.super.capacityFor(cavityVolume);
        }

        @Override
        public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
            if (this.unitsPerCapacity == 0) return MoldingTypeValidation.valid(0);
            if (analysis.cavityVolume() < this.unitsPerCapacity) {
                return MoldingTypeValidation.invalid("cavity_too_small");
            }
            if (analysis.internalDecoration()) {
                return MoldingTypeValidation.invalid("cavity_not_empty");
            }
            if ((long) analysis.cavityVolume() * 2L
                    < (long) analysis.cavityVolume() + analysis.shellVolume()) {
                return MoldingTypeValidation.invalid("cavity_ratio_too_small");
            }
            return MoldingTypeValidation.valid(this.capacityFor(analysis.cavityVolume()));
        }
    }

    // 只有工作台合成的树脂箱使用固定容量，成型舱不得从蓝图选入这个类型。
    private record ResinCrateType() implements MoldingProductType {
        @Override
        public Identifier id() {
            return RESIN_CRATE_ID;
        }

        @Override
        public String translationKey() {
            return typeTranslationKey(CRATE_ID);
        }

        @Override
        public boolean selectable() {
            return false;
        }

        @Override
        public StorageKind storageKind() {
            return StorageKind.ITEMS;
        }

        @Override
        public int capacityFor(int cavityVolume) {
            return 2048;
        }

        @Override
        public boolean validateCapacity(int capacity, MoldingVolumeMask cavityMask) {
            return capacity == this.capacityFor(cavityMask.volume());
        }

        @Override
        public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
            return MoldingTypeValidation.invalid("unknown_type");
        }
    }

    private record AnvilType() implements MoldingProductType {
        @Override
        public MoldingTypeValidation validate(EditableMoldingModel model, BakedMoldingModel baked) {
            MoldingFunctionalAnalysis analysis = baked.functionalAnalysis();
            if (!isAnvil(model.requestedType())) {
                analysis = analysis.withAnvilShape(MoldingAnvilShapeAnalyzer.analyze(model, baked.volumeMask()));
            }
            return this.validate(analysis);
        }

        @Override
        public Identifier id() {
            return ANVIL_ID;
        }

        @Override
        public String translationKey() {
            return typeTranslationKey(ANVIL_ID);
        }

        @Override
        public String productNameSuffixKey() {
            return this.translationKey();
        }

        @Override
        public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
            return analysis.anvilShape().valid()
                ? MoldingTypeValidation.valid(0)
                : MoldingTypeValidation.invalid(analysis.anvilShape().reason());
        }
    }

    private record TrayType() implements MoldingProductType {
        @Override
        public Identifier id() {
            return TRAY_ID;
        }

        @Override
        public String translationKey() {
            return typeTranslationKey(TRAY_ID);
        }

        @Override
        public String productNameSuffixKey() {
            return this.translationKey();
        }

        @Override
        public StorageKind storageKind() {
            return StorageKind.TRAY;
        }

        @Override
        public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
            return analysis.trayShape().valid()
                ? MoldingTypeValidation.valid(0)
                : MoldingTypeValidation.invalid(analysis.trayShape().reason());
        }

        @Override
        public MoldingTypeValidation validate(EditableMoldingModel model, BakedMoldingModel baked) {
            MoldingTrayShapeAnalysis shape = MoldingTrayShapeAnalyzer.analyze(
                baked.volumeMask(),
                MoldingModelBaker.createExactSurfaceMesh(model)
            );
            return shape.valid()
                ? MoldingTypeValidation.valid(0)
                : MoldingTypeValidation.invalid(shape.reason());
        }
    }

    // 炼药锅：开顶内腔容量 = max(1, floor(v/1728))，两种形态均存流体，以 FLUIDS 注册
    private record CauldronType() implements MoldingProductType {
        @Override
        public Identifier id() {
            return CAULDRON_ID;
        }

        @Override
        public String translationKey() {
            return typeTranslationKey(CAULDRON_ID);
        }

        @Override
        public StorageKind storageKind() {
            return StorageKind.FLUIDS;
        }

        /** 原版炼药锅内腔 1728 px³ = 1 B，容量取最小 1 B 的整 B 向下取整。 */
        @Override
        public int unitsPerCapacity() {
            return MoldingCauldronShapeAnalyzer.UNITS_PER_BUCKET;
        }

        @Override
        public int capacityFor(int cavityVolume) {
            return Math.max(1, cavityVolume / MoldingCauldronShapeAnalyzer.UNITS_PER_BUCKET);
        }

        @Override
        public boolean validateCapacity(int capacity, MoldingVolumeMask cavityMask) {
            return capacity == capacityFor(cavityMask.volume());
        }

        @Override
        public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
            MoldingCauldronShapeAnalysis shape = analysis.cauldronShape();
            return shape.valid()
                ? MoldingTypeValidation.valid(capacityFor(shape.cavityVolume()))
                : MoldingTypeValidation.invalid(shape.reason());
        }
    }

    /** 大型塑料炼药锅由普通锅自动升级，实际存储与加工限额跟随本体配置。 */
    private record LargeCauldronType() implements MoldingProductType {
        /** 制造数据使用确定的容量标记，配置变化不会改变模型校验；实际容量由 PlasticCauldronLayout 读取。 */
        private static final int MODEL_CAPACITY = 8 * 64;

        @Override
        public Identifier id() {
            return LARGE_CAULDRON_ID;
        }

        @Override
        public String translationKey() {
            return typeTranslationKey(LARGE_CAULDRON_ID);
        }

        @Override
        public StorageKind storageKind() {
            return StorageKind.FLUIDS;
        }

        @Override
        public boolean selectable() {
            // 大型锅只能由普通炼药锅在开口超出阈值时自动升级，不在类型面板中显示
            return false;
        }

        @Override
        public int unitsPerCapacity() {
            return 0;
        }

        @Override
        public int capacityFor(int cavityVolume) {
            return MODEL_CAPACITY;
        }

        @Override
        public boolean validateCapacity(int capacity, MoldingVolumeMask cavityMask) {
            return capacity == MODEL_CAPACITY;
        }

        @Override
        public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
            MoldingCauldronShapeAnalysis shape = analysis.cauldronShape();
            if (!shape.valid()) return MoldingTypeValidation.invalid(shape.reason());
            return shape.large()
                ? MoldingTypeValidation.valid(MODEL_CAPACITY)
                : MoldingTypeValidation.invalid("cauldron_not_large");
        }
    }
}
