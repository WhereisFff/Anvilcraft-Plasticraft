package dev.anvilcraft.plasticraft.molding.type;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 创造物品栏和成型舱共用的单人椅，靠背留有提手和透气槽。 */
public final class MoldingSeat {
    private MoldingSeat() {
    }

    public static EditableMoldingModel defaultModel() {
        return new EditableMoldingModel(EditableMoldingModel.CURRENT_FORMAT_VERSION, "单人椅",
            MoldingProductTypes.SEAT_ID, List.of(
                part("左前腿", 17, 8, 28, 19, 15, 30),
                part("右前腿", 29, 8, 28, 31, 15, 30),
                part("左后腿", 17, 8, 17, 19, 15, 19),
                part("右后腿", 29, 8, 17, 31, 15, 19),
                part("坐板", 17, 15, 17, 31, 17, 30),
                part("前缘", 18, 15, 30, 30, 17, 31),
                part("左背柱", 17, 17, 17, 19, 29, 19),
                part("右背柱", 29, 17, 17, 31, 29, 19),
                part("腰托", 19, 19, 17, 29, 21, 19),
                part("左背条", 20, 21, 17, 22, 26, 19),
                part("中背条", 23, 21, 17, 25, 26, 19),
                part("右背条", 26, 21, 17, 28, 26, 19),
                part("背板", 19, 26, 17, 29, 27, 19),
                part("提手", 18, 29, 17, 30, 31, 19)
            ), List.of());
    }

    private static MoldingElement part(String name, int x, int y, int z, int endX, int endY, int endZ) {
        MoldingVec3 from = new MoldingVec3(x, y, z);
        MoldingVec3 to = new MoldingVec3(endX, endY, endZ);
        UUID id = UUID.nameUUIDFromBytes(("plasticraft:seat/" + name).getBytes(StandardCharsets.UTF_8));
        return new MoldingElement(id, name, Optional.empty(), from, to,
            new MoldingTransform(MoldingVec3.ZERO, MoldingVec3.ZERO, MoldingVec3.ONE, from.add(to).scale(0.5)),
            true, false);
    }
}
