package org.cloudxmc.fishing.model;

import java.util.SplittableRandom;

/** 服务端推进搏鱼与张力。每次抛竿独立持有状态，途中事件暂停基础操作。 */
public final class GameState {
    private final String type;
    private final LineMotion line;
    private final EncounterState encounter;
    private final double difficulty;
    private int age, mistakes, lastClick = -1000;
    private double progress, tension;
    private boolean raised;

    public GameState(String type, double difficulty) {
        this(type, difficulty, java.util.concurrent.ThreadLocalRandom.current().nextLong());
    }

    public GameState(String type, double difficulty, long seed) {
        this(type, difficulty, seed, "common");
    }

    public GameState(String type, double difficulty, long seed, String rarity) {
        if (!java.util.Set.of("lure","pole","iso","surf","fly").contains(type)
                || !Double.isFinite(difficulty) || difficulty < .5 || difficulty > 3) {
            throw new IllegalArgumentException("game");
        }
        this.type = type;
        this.difficulty = Math.clamp(difficulty, .8, 1.6);
        line = new LineMotion(type, difficulty, new SplittableRandom(seed), SwimPattern.of(rarity));
        encounter = new EncounterState(seed);
    }

    public void tick(int ticks, boolean sneak, boolean headRaised) {
        tick(ticks, sneak, headRaised, false, false);
    }

    public void tick(int ticks, boolean sneak, boolean headRaised, boolean backward, boolean struggled) {
        for (int i = 0; i < ticks && !broken(); i++) {
            age++;
            if (landing()) {
                if (headRaised) raised = true;
                continue;
            }
            boolean interrupted = encounter.active();
            int outcome = encounter.tick(sneak, headRaised, backward, struggled);
            if (outcome > 0) {
                // 矶钓四次有效命中，每颗宝石对应一竿。途中操作用于卸力。
                if (!type.equals("iso")) progress += 4 / difficulty;
                tension = Math.max(0, tension - 12);
            } else if (outcome < 0) {
                tension += 5 * difficulty;
                mistakes++;
            }
            if (interrupted || encounter.active()) continue;
            line.advance(sneak);
            if (line.tracking()) {
                if (line.inside()) {
                    progress += .65 / (1 + .65 * (difficulty - 1));
                    tension = Math.max(0, tension - .44);
                } else {
                    progress = Math.max(0, progress - .15);
                    tension += .43 * difficulty;
                }
            }
            if (landing() && headRaised) raised = true;
        }
    }

    public void click() {
        if (landing() || broken()) return;
        if (encounter.active()) {
            encounter.click();
            return;
        }
        if (line.tracking() || line.used() || age - lastClick < 4) return;
        lastClick = age;
        // 无论命中还是失手，本轮均锁定。未出手可以等回程。
        line.lock();
        if (line.inside()) {
            progress += switch (type) {
                case "iso" -> 25;
                case "fly" -> 21;
                default -> 17;
            };
            tension = Math.max(0, tension - 8);
        } else {
            tension += 16 + (difficulty - 1) * 10;
            mistakes++;
        }
    }

    public LineMotion line() { return line; }
    public double cursor() { return line.fish() / (double) LineMotion.LENGTH; }
    public double target() { return line.center() / (double) LineMotion.LENGTH; }
    public double halfWidth() { return line.radius() / (double) LineMotion.LENGTH; }
    public boolean inTarget() { return line.inside(); }
    public boolean targetUsed() { return line.used(); }
    public boolean won() { return landing() && raised; }
    public boolean broken() { return tension >= 100; }
    public boolean landing() { return progress >= 100; }
    public boolean surge() { return line.surge(); }
    public boolean pull() { return !line.used() && line.inside(); }
    public int progress() { return Math.min(100, (int) progress); }
    public int tension() { return Math.min(100, (int) tension); }
    public int age() { return age; }
    public int mistakes() { return mistakes; }
    public String type() { return type; }
    public EncounterState encounter() { return encounter; }
}
