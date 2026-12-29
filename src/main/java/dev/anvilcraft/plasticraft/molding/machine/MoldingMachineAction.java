package dev.anvilcraft.plasticraft.molding.machine;

/** 成型舱 GUI 发往服务端的稳定机器动作 ID。 */
public enum MoldingMachineAction {
    TOGGLE_LOCK(0),
    SET_MODE(1),
    SET_CLAY_LIMIT(2),
    INTERACT_STAGING_FLUID(3),
    // 保留协议 ID，成型方式现由顶部是否安装打印组件自动判定。
    SET_FORMING_MODE(4),
    ADD_PIGMENT(5),
    SET_RESOURCE_FILTER(6),
    SET_RESOURCE_LIMIT(7),
    SET_RESOURCE_FILTER_2(8),
    SET_RESOURCE_LIMIT_2(9),
    TOGGLE_MELT_LIMIT(10);

    private final int protocolId;

    MoldingMachineAction(int protocolId) {
        this.protocolId = protocolId;
    }

    public int protocolId() {
        return this.protocolId;
    }

    public static MoldingMachineAction fromProtocolId(int id) {
        for (MoldingMachineAction action : values()) {
            if (action.protocolId == id) return action;
        }
        throw new IllegalArgumentException("Unknown molding machine action: " + id);
    }
}
