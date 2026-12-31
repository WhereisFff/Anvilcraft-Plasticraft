package dev.anvilcraft.plasticraft.molding.type;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 板凳的横枨连接两侧腿架，平脚垫让外撇的凳腿贴地。 */
public final class MoldingSeat {
    private MoldingSeat() {
    }

    public static EditableMoldingModel defaultModel() {
        return new EditableMoldingModel(EditableMoldingModel.CURRENT_FORMAT_VERSION, "板凳",
            MoldingProductTypes.SEAT_ID, List.of(
                part("后板", 16, 14, 18, 32, 17, 21),
                part("中板", 16, 14, 22, 32, 17, 26),
                part("前板", 16, 14, 27, 32, 17, 29),
                part("前沿", 17, 14, 29, 32, 17, 30),
                part("缺角", 16, 14, 29, 17, 16, 30),
                part("左托梁", 18, 13, 18, 22, 14, 30),
                part("右托梁", 26, 13, 18, 30, 14, 30),
                part("左前腿", 18, 8.5, 26.5, 21, 13.5, 29.5, -15),
                part("左后腿", 18, 8.5, 18.5, 21, 13.5, 21.5, -15),
                part("右前腿", 27, 8.5, 26.5, 30, 13.5, 29.5, 15),
                part("右后腿", 27, 8.5, 18.5, 30, 13.5, 21.5, 15),
                part("左前脚垫", 17, 8, 26, 21, 9, 30),
                part("左后脚垫", 17, 8, 18, 21, 9, 22),
                part("右前脚垫", 27, 8, 26, 31, 9, 30),
                part("右后脚垫", 27, 8, 18, 31, 9, 22),
                part("左侧枨", 18.5, 10, 21.5, 20.5, 12, 26.5),
                part("右侧枨", 27.5, 10, 21.5, 29.5, 12, 26.5),
                part("横枨", 20.5, 10, 23, 27.5, 12, 25)
            ), List.of());
    }

    private static MoldingElement part(String name, double x, double y, double z, double endX, double endY, double endZ) {
        return part(name, x, y, z, endX, endY, endZ, 0);
    }

    private static MoldingElement part(String name, double x, double y, double z, double endX, double endY, double endZ, int tilt) {
        MoldingVec3 from = new MoldingVec3(x, y, z);
        MoldingVec3 to = new MoldingVec3(endX, endY, endZ);
        UUID id = UUID.nameUUIDFromBytes(("plasticraft:seat/" + name).getBytes(StandardCharsets.UTF_8));
        return new MoldingElement(id, name, Optional.empty(), from, to,
            new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(0, 0, tilt), MoldingVec3.ONE, from.add(to).scale(0.5)),
            true, false);
    }
}
