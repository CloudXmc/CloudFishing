package org.cloudxmc.fishing.model;

import org.cloudxmc.fishing.config.FishingSettings;

/** 单条估价硬限价；品质50%、重量35%、长度15%，高分鱼增值更明显。 */
public final class FishValuation {
    private FishValuation(){}
    public static double unit(String rarity,int stars,double kg,double cm,FishingSettings settings){
        var price=settings.prices().get(rarity);var size=settings.sizes().get(rarity);
        if(price==null||size==null||stars<1||stars>5||!Double.isFinite(kg)||!Double.isFinite(cm)||kg<=0||cm<=0)return 0;
        double score=(stars-1)/4.0*.5+ratio(kg,size.minKg(),size.maxKg())*.35+ratio(cm,size.minCm(),size.maxCm())*.15;
        double value=price.minimum()+(price.maximum()-price.minimum())*Math.pow(Math.clamp(score,0,1),1.6);
        return Math.round(Math.clamp(value,10,rarity.equals("legendary")?100000:10000)*100)/100.0;
    }
    private static double ratio(double value,double min,double max){return max==min?1:Math.clamp((value-min)/(max-min),0,1);}
}
