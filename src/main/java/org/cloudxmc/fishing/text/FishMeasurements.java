package org.cloudxmc.fishing.text;

import java.math.BigDecimal;

/** 内部kg/cm不变，只改变展示单位；先按1g/1mm精度量化，避免0.999999边界误差。 */
public final class FishMeasurements {
    private FishMeasurements(){}
    public static String weight(double kg){
        long grams=scaled(kg,1000);return grams>=1000?decimal(grams,3)+"kg":grams+"g";
    }
    public static String length(double cm){
        long mm=scaled(cm,10);
        if(mm>=1000)return decimal(mm,3)+"m";
        if(mm>=10)return decimal(mm,1)+"cm";
        return mm+"mm";
    }
    private static long scaled(double value,int scale){if(!Double.isFinite(value)||value<=0)throw new IllegalArgumentException("measurement");return Math.max(1,Math.round(value*scale));}
    private static String decimal(long value,int places){return BigDecimal.valueOf(value,places).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();}
}
