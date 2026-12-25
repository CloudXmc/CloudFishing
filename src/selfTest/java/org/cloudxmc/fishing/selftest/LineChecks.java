package org.cloudxmc.fishing.selftest;

import org.cloudxmc.fishing.model.GameState;
import org.cloudxmc.fishing.text.LineHud;
import java.util.List;
import java.util.Random;

/** 兼测原有 2 tick 及当前 1 tick 刷新。每轮进入绿区后延迟 2 或 4 tick 再点，并主动错过一次。 */
final class LineChecks {
    static void run() {
        MotionChecks.run();
        for (boolean slow : List.of(false, true)) {
            simulate(slow, 2, new double[]{1, 1.1, 1.2, 1.35, 1.5});
            simulate(slow, 1, new double[]{1.17, 1.27, 1.36, 1.45, 1.56});
        }
    }

    private static void simulate(boolean slow, int step, double[] levels) {
        for (String rod : List.of("iso","lure","fly","pole","surf")) {
            if (slow && (rod.equals("pole") || rod.equals("surf"))) continue;
            for (int tier = 0; tier < levels.length; tier++) {
                double level = levels[tier];
                String rarity = org.cloudxmc.fishing.config.FishingSettings.RARITIES.get(tier);
                int wins=0, sum=0;
                for (long seed=0;seed<100;seed++) {
                    GameState g = new GameState(rod,level,seed,rarity);
                    Random delay = new Random(seed);
                    int delayFrames = (slow ? 4 : 2) / step;
                    boolean[] history = new boolean[delayFrames];
                    boolean held = false;
                    int hits=0;
                    if (!g.line().tracking()) g.click();
                    while(g.age()<620 && !g.landing() && !g.broken()) {
                        int evt=g.encounter().kind();
                        if(evt==2) g.click();
                        int index = g.age() / step % delayFrames;
                        if(evt<0 && !g.line().tracking() && !g.targetUsed() && history[index]) {
                            int n=g.progress();
                            g.click();
                            if(g.progress()>n)hits++;
                        }
                        history[index]=evt<0 && g.inTarget() && !g.targetUsed();
                        boolean input=held && evt!=1;
                        if(delay.nextDouble()>.12)held=g.cursor()>g.target();
                        if(seed==0) LineHud.render(g);
                        g.tick(step,input,evt==0,evt==3,evt==4);
                    }
                    if (g.landing()&&!g.broken()) {
                        if(rod.equals("iso")&&hits!=4)throw new AssertionError("gem count");
                        wins++;sum+=g.age();
                    }
                }
                System.out.printf("step=%d %dt %s %.2f wins %d/100 mean %.1fs%n",step,slow ? 4 : 2,rod,level,wins,sum/20.0/Math.max(1,wins));
                if(wins<(slow ? 70 : 90))throw new AssertionError("reaction margin "+rod+" "+level);
            }
        }
    }
}
