package org.cloudxmc.fishing.model;

import java.util.SplittableRandom;

/** 途中机会：短时的抬头、松手、抽竿；独立随机流避免按钮输入推算后续节奏。 */
public final class EncounterState {
    private final SplittableRandom random;private int age,next,start,duration,kind=-1,revision;
    private boolean clicked,success;private int successes,misses;
    public EncounterState(long seed){random=new SplittableRandom(seed^0x62EE19AD4B7F031DL);next=random.nextInt(70,111);}
    /** 返回1成功、-1错过、0无结算；基础操作在窗口期暂停，避免相反输入要求。 */
    public int tick(boolean sneak,boolean raised){return tick(sneak,raised,false,false);}
    public int tick(boolean sneak,boolean raised,boolean backward,boolean struggled){
        age++;if(kind<0&&age>=next){kind=random.nextInt(5);start=age;duration=kind==4?40:random.nextInt(38,61);clicked=false;success=false;revision++;}
        if(kind<0)return 0;
        boolean hit=age-start>=6&&switch(kind){case 0->raised;case 1->!sneak;case 2->clicked;case 3->backward;case 4->struggled;default->false;};
        if(hit){success=true;successes++;finish();return 1;}
        if(age-start>=duration){success=false;misses++;finish();return -1;}
        return 0;
    }
    private void finish(){kind=-1;next=age+random.nextInt(120,181);revision++;}
    public void click(){if(kind==2)clicked=true;}
    public boolean active(){return kind>=0;}
    public int kind(){return kind;}
    public int remaining(){return active()?Math.clamp((int)Math.ceil((duration-(age-start))*20.0/duration),0,20):0;}
    public int revision(){return revision;}
    public boolean success(){return success;}
    public int successes(){return successes;}
    public int misses(){return misses;}
}
