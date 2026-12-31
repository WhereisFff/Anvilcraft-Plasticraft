package dev.anvilcraft.plasticraft.molding.type;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 支架的四角和中央安装座共用承载平面，斜撑嵌入边框。 */
public final class MoldingTray {
    private MoldingTray() {
    }

    public static EditableMoldingModel defaultModel() {
        return new EditableMoldingModel(EditableMoldingModel.CURRENT_FORMAT_VERSION, "支架",
            MoldingProductTypes.TRAY_ID, List.of(
                part("左后角", 16, 20, 16, 20, 23, 20),
                part("右后角", 28, 20, 16, 32, 23, 20),
                part("左前角", 16, 20, 28, 20, 23, 32),
                part("右前角", 28, 20, 28, 32, 23, 32),
                part("后框", 20, 20, 17, 28, 22, 19),
                part("前框", 20, 20, 29, 28, 22, 31),
                part("左框", 17, 20, 20, 19, 22, 28),
                part("右框", 29, 20, 20, 31, 22, 28),
                brace("左后斜撑", 20, 20, 45),
                brace("右后斜撑", 28, 20, -45),
                brace("左前斜撑", 20, 28, -45),
                brace("右前斜撑", 28, 28, 45),
                part("后座", 21, 20, 21, 27, 23, 23),
                part("前座", 21, 20, 25, 27, 23, 27),
                part("左座", 21, 20, 23, 23, 23, 25),
                part("右座", 25, 20, 23, 27, 23, 25)
            ), List.of());
    }

    private static MoldingElement brace(String name, int x, int z, int angle) {
        return part(name, x - 1, 21, z - 2, x + 1, 22, z + 2, angle);
    }

    private static MoldingElement part(String name, int x, int y, int z, int endX, int endY, int endZ) {
        return part(name, x, y, z, endX, endY, endZ, 0);
    }

    private static MoldingElement part(String name, int x, int y, int z, int endX, int endY, int endZ, int angle) {
        MoldingVec3 from = new MoldingVec3(x, y, z);
        MoldingVec3 to = new MoldingVec3(endX, endY, endZ);
        UUID id = UUID.nameUUIDFromBytes(("plasticraft:tray/" + name).getBytes(StandardCharsets.UTF_8));
        return new MoldingElement(id, name, Optional.empty(), from, to,
            new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(0, angle, 0), MoldingVec3.ONE, from.add(to).scale(0.5)),
            true, false);
    }
}
