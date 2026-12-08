package org.cloudxmc.fishing.model;

import java.util.SplittableRandom;

/** 服务端独立随机节奏；数值只在玩家Entity线程推进，不接受客户端进度或结果。 */
public final class GameState {
    private final String type;private final double difficulty;private final SplittableRandom random;
    private int age,lastClick=-1000,cycleAge,cycleLength,lureGap,calmTicks,mistakes;
    private double progress,tension,target,half,force,cursor;
    private boolean raised,windowUsed;
    private final EncounterState encounter;
    public GameState(String type,double difficulty){this(type,difficulty,java.util.concurrent.ThreadLocalRandom.current().nextLong());}
    public GameState(String type,double difficulty,long seed){
        if(!java.util.Set.of("lure","pole","iso","surf","fly").contains(type)||!Double.isFinite(difficulty)||difficulty<.5||difficulty>3)throw new IllegalArgumentException("game");
        this.type=type;this.difficulty=difficulty;this.random=new SplittableRandom(seed);encounter=new EncounterState(seed);nextCycle();
    }
    private void nextCycle(){
        cycleAge=0;cycleLength=random.nextInt(type.equals("fly")?34:46,type.equals("fly")?55:81);
        target=random.nextDouble(.25,.75);half=(type.equals("fly")?.14:.18)/difficulty;
        force=random.nextDouble(.8,1.25);lureGap=random.nextInt(20,37);calmTicks=random.nextInt(48,89);
        if(type.equals("surf")||type.equals("pole"))cycleLength=calmTicks+random.nextInt(24,43);
        windowUsed=false;updateCursor();
    }
    private void updateCursor(){double phase=cycleAge/(double)cycleLength;cursor=phase<.5?phase*2:2-phase*2;}
    public void tick(int ticks,boolean sneak,boolean headRaised){
        tick(ticks,sneak,headRaised,false,false);
    }
    public void tick(int ticks,boolean sneak,boolean headRaised,boolean backward,boolean struggled){
        for(int i=0;i<ticks;i++){
            age++;if(progress>=100){if(headRaised)raised=true;continue;}
            boolean wasEncounter=encounter.active();int outcome=encounter.tick(sneak,headRaised,backward,struggled);
            if(outcome>0){progress+=7/difficulty;tension=Math.max(0,tension-10);}
            else if(outcome<0){tension+=5*difficulty;mistakes++;}
            if(wasEncounter||encounter.active())continue;
            if(++cycleAge>=cycleLength)nextCycle();updateCursor();
            if(type.equals("pole")||type.equals("surf")){
                boolean fighting=surge();
                if(sneak){progress+=(fighting?.03:.78)/difficulty;tension+=(fighting?1.8:.5)*difficulty*force;}
                else{tension=Math.max(0,tension-(fighting?1.2:.9));progress=Math.max(0,progress-.025);}
            }else if(type.equals("lure")){
                int gap=age-lastClick;
                if(gap>=10&&gap<lureGap)progress+=.32/difficulty;
                tension=Math.max(0,tension-.13);
            }else tension=Math.max(0,tension-.08);
            if(progress>=100&&headRaised)raised=true;
        }
    }
    public void click(){
        if(landing()||broken())return;
        if(encounter.active()){encounter.click();return;}
        int gap=age-lastClick;
        // 同tick和高频数据包不能叠加进度；持续乱点仍增加张力。
        if(gap<4){if(gap>0){tension+=5*difficulty;mistakes++;lastClick=age;}return;}
        if(type.equals("lure")){
            if(lastClick<0||gap>=lureGap&&gap<=lureGap+14){progress+=10/difficulty;tension+=3;}
            else{tension+=12*difficulty;mistakes++;}
        }else if(type.equals("iso")||type.equals("fly")){
            if(inTarget()&&!windowUsed){progress+=(type.equals("iso")?32:24)/difficulty;windowUsed=true;}
            else{tension+=12*difficulty;progress=Math.max(0,progress-3);mistakes++;}
        }
        lastClick=age;
    }
    public double cursor(){return cursor;}
    public double target(){return target;}
    public double halfWidth(){return half;}
    public boolean inTarget(){return Math.abs(cursor-target)<=half;}
    public boolean targetUsed(){return windowUsed;}
    public boolean won(){return progress>=100&&raised;}
    public boolean broken(){return tension>=100;}
    public boolean landing(){return progress>=100;}
    public boolean surge(){return (type.equals("surf")||type.equals("pole"))&&cycleAge>=calmTicks;}
    public boolean pull(){return lastClick<0||age-lastClick>=lureGap;}
    public int progress(){return Math.min(100,(int)Math.floor(progress));}
    public int tension(){return Math.min(100,(int)Math.floor(tension));}
    public int age(){return age;}
    public int mistakes(){return mistakes;}
    public String type(){return type;}
    public EncounterState encounter(){return encounter;}
}
