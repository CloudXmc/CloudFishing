package org.cloudxmc.fishing.model;

import java.util.List;
import org.cloudxmc.fishing.config.FishingSettings.WearRoll;

/** 扣损随机数只在有效抛竿提交时抽取；0点也消耗饵料，绝不出现负耐久。 */
public final class RodWear {
    private RodWear(){}
    public static int choose(List<WearRoll> rolls,double random){
        double total=rolls.stream().mapToDouble(WearRoll::weight).sum();double draw=Math.clamp(random,0,Math.nextDown(1.0))*total;
        for(var roll:rolls){draw-=roll.weight();if(draw<0)return roll.loss();}return rolls.getLast().loss();
    }
    public static int apply(int remaining,int loss){if(remaining<1||remaining>100||loss<0||loss>100)throw new IllegalArgumentException("wear");return Math.max(0,remaining-loss);}
}
