package org.cloudxmc.fishing.model;

import org.cloudxmc.fishing.config.FishingSettings.Fish;
import java.util.List;

public final class FishingMath {
    private FishingMath(){}

    /** 每次有效咬钩只判定一次。第二个随机数独立决定所选池内的鱼种。 */
    public static Fish bite(List<Fish> local, double hiddenPercent, double tierDraw, double fishDraw) {
        return choose(tierDraw < hiddenPercent / 100.0
                ? org.cloudxmc.fishing.config.FishingSettings.HIDDEN : local, fishDraw);
    }
    public static double chance(double bait,double bonus,double maximum){return Math.max(0,Math.min(maximum,bait+bonus));}
    public static Fish choose(List<Fish> fish,double random){long sum=fish.stream().mapToLong(Fish::weight).sum();double draw=Math.min(Math.nextDown(1.0),Math.max(0,random))*sum;
        for(Fish f:fish){draw-=f.weight();if(draw<0)return f;}return fish.getLast();}
    public static double value(double kg,int stars,double base){if(!Double.isFinite(kg)||kg<=0||kg>10000||stars<1||stars>5)return 0;
        return Math.round(Math.min(100000000,kg*base*(.6+stars*.2))*100)/100.0;}
    public static int consume(int remaining){if(remaining<1||remaining>100)throw new IllegalArgumentException("uses");return remaining-1;}
}
