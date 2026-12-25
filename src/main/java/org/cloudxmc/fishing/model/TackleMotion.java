package org.cloudxmc.fishing.model;

import org.joml.Vector3f;

/** 每次抛投独占的钓组轨迹。全部坐标相对同一展示锚点，不持有玩家或鱼钩。 */
public final class TackleMotion {
    private final float drop;
    private Vector3f last, previous, launch, retrieveFrom;
    private final Vector3f tail = new Vector3f();
    private boolean winding, airborne, hanging = true;
    private float landingY;

    public TackleMotion(float drop) { this.drop = drop; }

    public void retrieve() {
        if (winding) return;
        winding = true;
        retrieveFrom = last;
        // 收竿发生在空中时先带入有限的出手速度。已经落水的漂只取当前位置。
        if (airborne && previous!=null) {
            tail.set(last).sub(previous);
            if (tail.lengthSquared()>2.25f) tail.normalize(1.5f);
            tail.y = Math.max(tail.y, Math.min(0,(landingY-last.y)/1.32f));
        } else tail.zero();
    }

    /** 侧拍中钓组先落后于竿尖，换向后才被拉走。每刻按上帧惯性和重力预测，再约束短线长度。 */
    private Vector3f pendulum(Vector3f tip) {
        if (last == null) return new Vector3f(tip).sub(0,drop,0);
        Vector3f relative = new Vector3f(last).sub(tip);
        if (previous != null) relative.fma(.84f, new Vector3f(last).sub(previous));
        relative.y -= .0245f; // 9.8 格/秒²，20 刻/秒
        if (relative.lengthSquared() < 1e-8f) relative.set(0,-1,0);
        return relative.normalize(drop).add(tip);
    }

    /** 取消前未放线时沿用短线惯性，最后几刻与手持模型的静止垂钩对齐。 */
    private Vector3f idle(Vector3f tip, float wound) {
        Vector3f point = pendulum(tip);
        if (!winding) return point;
        float t = CastStroke.ease((wound - .21f) / .79f);
        Vector3f down = new Vector3f(tip).sub(0,drop,0);
        if (t >= 1) return down;
        Vector3f dir = point.lerp(down,t).sub(tip);
        return dir.lengthSquared() < 1e-8f ? down : dir.normalize(drop).add(tip);
    }

    /** 收至近岸再抬离水面，最后留出吊挂距离。线结回到末环正下方，不穿进竿身。 */
    private Vector3f reel(Vector3f tip, float wound) {
        float t = Math.clamp(wound,0f,1f);
        if (t == 0) return new Vector3f(retrieveFrom);
        Vector3f end = new Vector3f(tip).sub(0,drop,0);
        if (t == 1) return end;
        // 水平靠近速度先快后慢，垂直位移稍晚，保留拉入时的线张力。
        float lift = t * t * (2 - t);
        Vector3f point = new Vector3f(retrieveFrom).lerp(end,t);
        point.y = retrieveFrom.y + (end.y - retrieveFrom.y) * lift;
        // 让空中运动在最初几刻连续减速，余速在接近掌心前归零。
        if (airborne) {
            float residual = 1-t;
            float coast = (float)Math.sqrt(t);
            point.fma(1.32f*residual*residual*(1-1/(1+15*coast)),tail);
        }
        return point;
    }

    /** 只在第一次放线时记录发射点和余速，之后转头或后退不会挪动空中的漂。 */
    private Vector3f cast(Vector3f tip, Vector3f target, float payout) {
        if (launch == null) {
            launch = last == null ? new Vector3f(tip).sub(0,drop,0) : new Vector3f(last);
            if (previous != null) {
                tail.set(last).sub(previous);
                if (tail.lengthSquared() > 1) tail.normalize();
            }
        }
        Vector3f bobber = LineProjection.travel(launch,target,payout,false);
        float residual = 1 - payout;
        return bobber.fma(3 * payout * residual * residual,tail);
    }

    public Vector3f sample(Vector3f tip, Vector3f target, RodMotion motion) {
        Vector3f point;
        if (winding && launch != null) {
            point = reel(tip,motion.wound());
            hanging = hanging || motion.wound() >= .94f;
        } else if (!winding && target != null && motion.payout() > 0) {
            float paid = motion.payout();
            point = cast(tip,target,paid);
            airborne = paid < 1;
            landingY = target.y;
            hanging = false;
        } else {
            point = idle(tip,motion.wound());
        }
        previous = last;
        last = point;
        return point;
    }

    public boolean hanging() { return hanging; }
}
