package dev.anvilcraft.plasticraft.client.renderer;

/** 按游戏刻和帧内时间积分角速度。中途松手或重新按下时保留珠子的位置和转速。 */
final class GranuleRoll {
    // 特殊物品模型只接收物品栈。仅在当前手的提交期间提供动作，避免同色的两只手共享转速。
    static final ScopedValue<Frame> HAND = ScopedValue.newInstance();
    private static final float RAMP_TICKS = 4f;
    private static final float PERIOD = 16f;
    private float lastTime;
    private float speed;
    private float turns;

    GranuleRoll(float time) {
        this.lastTime = time;
    }

    Frame sample(float time, boolean rolling) {
        float elapsed = Math.max(0, time - this.lastTime);
        this.lastTime = Math.max(this.lastTime, time);
        float target = rolling ? 1f : 0f;
        float ramp = Math.min(elapsed, Math.abs(target - this.speed) * RAMP_TICKS);
        float next = this.speed + Math.copySign(ramp / RAMP_TICKS, target - this.speed);
        float distance = ramp * (this.speed + next) * 0.5f + (elapsed - ramp) * target;
        this.turns = (this.turns + distance / PERIOD) % 1f;
        this.speed = next;
        return new Frame((float) (this.turns * Math.TAU), next * next * (3f - 2f * next));
    }

    record Frame(float angle, float amount) {
        static final Frame STILL = new Frame(0, 0);

        float across() {
            return this.amount * (float) Math.sin(this.angle);
        }

        float along() {
            return this.amount * (float) Math.cos(this.angle);
        }
    }
}
