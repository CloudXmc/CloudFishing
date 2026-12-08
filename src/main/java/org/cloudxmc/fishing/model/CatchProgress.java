package org.cloudxmc.fishing.model;

import java.util.List;

/** 成功领取才累计；档位使用已公告最高值去重，失败/取消不经过此处。 */
public record CatchProgress(long count,int announced) {
    public CatchProgress{if(count<0||announced<0)throw new IllegalArgumentException("catch progress");}
    public record Advance(CatchProgress progress,boolean first,int milestone){}
    public Advance next(List<Integer> thresholds){
        long next=Math.addExact(count,1);int milestone=0;
        for(int threshold:thresholds)if(threshold>announced&&next>=threshold)milestone=Math.max(milestone,threshold);
        return new Advance(new CatchProgress(next,Math.max(announced,milestone)),count==0,milestone);
    }
}
