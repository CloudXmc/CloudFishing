package org.cloudxmc.fishing.selftest;

import org.bukkit.configuration.file.YamlConfiguration;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.config.SaleRetention;
import org.cloudxmc.fishing.model.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 验证真实配置和可复现玩家操作，不依赖伪Bukkit背包实现。 */
public final class CoreChecks {
    private static int assertions;
    private static void check(boolean condition,String label){assertions++;if(!condition)throw new AssertionError(label);}
    private static FishingSettings config(){
        var files=new HashMap<String,YamlConfiguration>();
        for(String name:List.of("config.yml","messages.yml","rods.yml","pools.yml","gui.yml"))files.put(name,YamlConfiguration.loadConfiguration(new InputStreamReader(Objects.requireNonNull(CoreChecks.class.getResourceAsStream("/"+name)),StandardCharsets.UTF_8)));
        var policy = files.get("config.yml");
        check(SaleRetention.parse(policy).equals(SaleRetention.defaults()), "cleanup defaults");
        check(SaleRetention.parse(new YamlConfiguration()).equals(SaleRetention.defaults()), "pre-38 fallback");
        for (var invalid : Map.of("interval-minutes",List.of(0,1441,"30",1.5),
                "keep-days",List.of(0,366,"7"), "batch-size",List.of(9,10001,"500"),
                "enabled",List.of(1,"false")).entrySet()) {
            for (Object value : invalid.getValue()) {
                var bad = new YamlConfiguration();
                bad.set("valuation.cleanup."+invalid.getKey(),value);
                try { SaleRetention.parse(bad); throw new AssertionError("cleanup value " + value); }
                catch (IllegalArgumentException expected) {
                    check(expected.getMessage().endsWith(invalid.getKey()), "invalid retention rejected");
                }
            }
        }
        var custom = new YamlConfiguration();
        custom.set("valuation.cleanup.enabled",false);
        custom.set("valuation.cleanup.interval-minutes",1);
        custom.set("valuation.cleanup.keep-days",365);
        custom.set("valuation.cleanup.batch-size",10000);
        check(SaleRetention.parse(custom).equals(new SaleRetention(false,1,365,10000)), "disabled policy");
        var parsed = FishingSettings.parse(files);
        String path = "audio.sounds.menu_click";
        policy.set(path, null);
        check(FishingSettings.parse(files).sounds().get("menu_click").equals(parsed.sounds().get("menu_click")),
                "pre-39 button sound default");
        policy.set(path + ".volume", 0);
        policy.set(path + ".pitch", 2);
        var muted = FishingSettings.parse(files);
        check(muted.sounds().get("menu_click").volume() == 0 && muted.sounds().get("menu_click").pitch() == 2,
                "button mute and pitch override");
        check(muted.sounds().get("tutorial_music").equals(parsed.sounds().get("tutorial_music")),
                "independent tutorial music");
        return parsed;
    }
    public static void main(String[] args){
        ProjectionChecks.run();
        CastAimChecks.run();
        for (long start : new long[]{0,79,3999,23999,24000,82949910437L}) {
            int gate = TutorialPlayback.stamp(start,0) + TutorialPlayback.STAMPS;
            check(TutorialPlayback.controlPage(start+500,gate)==3,"guided practice waits");
            check(TutorialPlayback.controlPage(start+1550,gate)==3,"practice cannot skip itself");
            check(TutorialPlayback.controlPage(start+690,gate-TutorialPlayback.STAMPS)==4,"other pages play");
            for (int tick=0; tick < TutorialPractice.LIMIT; tick++) {
                int elapsed = Math.floorMod(start+tick-TutorialPractice.stamp(start),4000);
                check(tick == elapsed && TutorialPractice.position(elapsed) >= 4 && TutorialPractice.position(elapsed) <= 72, "practice clock");
                if (TutorialPractice.inside(tick)) {
                    check(TutorialPractice.judge(tick,0,0)==TutorialPractice.Feedback.HIT,"first hit");
                    check(TutorialPractice.judge(tick,0,1)==TutorialPractice.Feedback.FINISHED,"second hit");
                }
            }
        }
        check(TutorialPractice.judge(10,10000,0)==TutorialPractice.Feedback.EARLY,"cannot click early");
        check(TutorialPractice.judge(32,10000,0)==TutorialPractice.Feedback.LATE,"lag tolerance bounded");
        check(TutorialPractice.judge(26,0,0)==TutorialPractice.Feedback.HIT,"edge grace");
        for (long now : new long[]{0, 1, 23999, 24000, 24001, 82949910437L}) {
            for (int page=0;page<10;page++) {
                int mark=TutorialPlayback.stamp(now,page);
                check(TutorialPlayback.page(now,mark)==page,"start page");
                check(TutorialPlayback.page(now+140,mark)==page,"reading interval");
                check(TutorialPlayback.page(now+160,mark)==Math.min(9,page+1),"auto next");
                check(TutorialPlayback.page(now+2000,mark)==9,"stop at end");
            }
        }
        var cfg=config();check(cfg.rods().size()==25,"25 rods");check(cfg.baits().size()==12,"12 baits");
        check(cfg.baits().stream().map(FishingSettings.Bait::id).distinct().count()==12,"12 unique bait ids");
        check(cfg.text().get("no-bait").contains("副手"),"offhand prompt");
        check(cfg.text().get("tutorial.action-0").contains("副手"),"tutorial hand placement");
        check(cfg.text().get("item-style.offhand").contains("副手"),"bait use");
        check(cfg.text().get("item-style.consume").contains("钓获成功"),"bait spend");
        for (var bait : cfg.baits()) {
            String key = "item-style.bait." + bait.id().substring(bait.id().indexOf(':') + 1);
            check(cfg.text().containsKey(key) && !cfg.text().get(key).contains("罐"), "bait lore " + bait.id());
        }
        check(cfg.pools().size()==40,"40 overworld biome pools");check(cfg.pools().values().stream().allMatch(pool->pool.size()==25),"25 fish per biome");check(cfg.pools().values().stream().mapToInt(List::size).sum()==1000,"1000 fish");
        check(cfg.menu().keySet().containsAll(List.of("select-all","clear","previous","next")), "sale actions");
        check(cfg.menu().get("empty").lore().toString().contains("右键选同种"),"individually issued only");
        check(cfg.menu().get("border").material().name().equals("WHITE_STAINED_GLASS_PANE"),"white border");
        check(cfg.menu().get("border").name().equals("§e✧ 闪闪发光的边框 ✧"),"exact original name");
        check(cfg.menu().get("border").lore().equals(List.of("§7嘿嘿嘿～","§7戳我干嘛呀小坏蛋～")),"exact original lore");
        check(FishingMath.chance(85,20,100)==100,"chance cap");check(FishingMath.chance(45,0,100)==45,"bait base");
        int uses=100;for(int i=0;i<100;i++)uses=FishingMath.consume(uses);check(uses==0,"100 casts exact");
        try{FishingMath.consume(uses);throw new AssertionError("101st use");}catch(IllegalArgumentException expected){assertions++;}
        var weighted=List.of(new FishingSettings.Fish("a:a","common",2),new FishingSettings.Fish("a:b","rare",3));
        check(FishingMath.choose(weighted,0).id().equals("a:a"),"weighted low boundary");
        check(FishingMath.choose(weighted,.4).id().equals("a:b"),"weighted split boundary");
        check(FishingMath.choose(weighted,1).id().equals("a:b"),"weighted high boundary");
        check(cfg.hiddenPercent()==.1,"one hidden bite per thousand on average");
        var atlas = new AtlasIndex(cfg,Map.of());
        check(atlas.all.size()==1004 && atlas.all.get(1000).number()==1001 && atlas.select(null,"hidden",AtlasIndex.Filter.ALL).size()==4,"stable atlas");
        check(cfg.prices().get("hidden").equals(new FishingSettings.PriceRange(100000,500000)),"hidden coins");
        for(var pool:cfg.pools().values()){
            check(FishingMath.bite(pool,.1,.001,0)==pool.getFirst(),"boundary belongs to normal pool");
            check(FishingMath.bite(pool,0,0,0)==pool.getFirst(),"disabled");
            for(int i=0;i<4;i++){
                check(FishingMath.bite(pool,.1,Math.nextDown(.001),i*.25)==FishingSettings.HIDDEN.get(i),"equal hidden shares");
            }
        }
        check(FishingMath.value(Double.NaN,5,8)==0,"reject NaN value");check(FishingMath.value(1,5,10)==16,"value quality");
        // 用控制器模拟合规输入，所有默认难度/五种竿都应在40秒内可完成。
        for(String type:FishingSettings.TYPES)for(String rarity:FishingSettings.RARITIES)for(long seed=0;seed<100;seed++){
            var game=new GameState(type,cfg.difficulties().get(rarity),seed,rarity);
            while(game.age()<cfg.gameSeconds()*20&&!game.landing()&&!game.broken()){
                if(game.encounter().kind()==2)game.click();
                else if(type.equals("lure")&&game.pull())game.click();
                if((type.equals("iso")||type.equals("fly"))&&game.inTarget()&&!game.targetUsed())game.click();
                boolean pull=game.encounter().kind()!=1 && game.cursor()>game.target();
                // 抬头窗口只在机会中输入；避免进度满的同tick直接收鱼。
                game.tick(1,pull,game.encounter().kind()==0,game.encounter().kind()==3,game.encounter().kind()==4);
            }
            check(game.landing()&&!game.broken(),"winnable "+type+" "+rarity+" age="+game.age());
            game.tick(cfg.period(),false,true);check(game.won(),"head raise lands fish");
        }
        var overload=new GameState("pole",1.5);for(int i=0;i<300&&!overload.broken();i++)overload.tick(2,true,false);check(overload.broken(),"ignoring tension breaks line");
        for (String type : List.of("lure","iso","fly")) {
            var miss = new GameState(type, 1.5, 1);
            miss.click();
            int strain = miss.tension();
            for (int i=0; i<15; i++) { miss.tick(2,false,false); miss.click(); }
            check(miss.targetUsed() && strain>0 && miss.tension()==strain && miss.progress()==0,"single attempt on miss");
        }
        for (String rod : FishingSettings.TYPES) {
            var easy = new GameState(rod,1,45);
            var hard = new GameState(rod,1.5,45);
            check(easy.halfWidth()>hard.halfWidth(),"rarity changes window");
        }
        LineChecks.run();
        org.cloudxmc.fishing.text.PromptChecks.run(cfg);
        var cues = new org.cloudxmc.fishing.text.CueHud(
            new org.cloudxmc.fishing.text.Messages(new org.cloudxmc.fishing.config.ConfigurationManager(null)), cfg.text());
        var frames = new HashSet<net.kyori.adventure.text.Component>();
        for (int tick = 0; tick < 32; tick += 2) frames.add(cues.waiting(tick));
        check(frames.size() == 8 && cues.waiting(0).equals(cues.waiting(32)), "waiting loop");
        for (int kind = 0; kind < 5; kind++) {
            for (int step = 0; step <= 20; step++) {
                check(frames.add(cues.event(kind, step)), "unique action and timer");
            }
        }
        check(cfg.sounds().size()==25,"25 configured audio cues");
        var button = cfg.sounds().get("menu_click");
        check(button.key().equals("minecraft:ui.button.click")
                && button.volume() == .32f && button.pitch() == 1.15f, "menu click");
        var song = cfg.sounds().get("tutorial_music");
        check(song.key().equals("cloudx_fishing_tutorial:starlit_cove")
                && song.volume() > 0 && song.pitch() == 1f, "tutorial music");
        check(TutorialPlayback.TICKS_PER_PAGE * TutorialPlayback.PAGES == 1600, "80 second score");
        for (String kind : FishingSettings.TYPES) {
            RodMotion m = new RodMotion(kind);
            int locks = 0;
            for (int age=1; age<=50; age++) {
                String cue=m.advance(age,0,0,false,false,false,false,false);
                if ("rod_lock".equals(cue)) locks++;
                if (m.payout() == 0 || m.payout() == 1 || kind.equals("pole"))
                    check(m.wheel()==0, "waiting reel stationary");
            }
            check(locks==0 && m.tip()==0, "constant length, no extension lock");
            for (int age=51;age<=60;age++) m.advance(age,25,0,false,true,false,false,false);
            check((m.wheel()==0)==kind.equals("pole"),"only equipped reels turn");
            int angle=m.wheel();
            for(int age=61;age<=80;age++) m.advance(age,25,92,true,true,true,false,false);
            check(angle==m.wheel(),"interruption stops winding");
            for(int age=81;age<=90;age++) m.advance(age,25,92,true,true,false,false,false);
            check(m.tip()==5 && m.wheel()==(kind.equals("pole")?0:Math.floorMod(angle-10,12)),"drag flex and reverse");
        }
        Set<String> patterns=new HashSet<>();
        for(long seed=0;seed<100;seed++){
            var game=new GameState("iso",1,seed);StringBuilder trace=new StringBuilder();
            for(int i=0;i<60;i++){game.tick(2,false,false);trace.append(game.target()).append('/').append(game.cursor()).append(';');}
            patterns.add(trace.toString());
        }
        check(patterns.size()==100,"100 casts have different trajectories");
        for(String rarity:FishingSettings.RARITIES){var size=cfg.sizes().get(rarity);var price=cfg.prices().get(rarity);
            check(FishValuation.unit(rarity,1,size.minKg(),size.minCm(),cfg)==price.minimum(),"lowest size price "+rarity);
            check(FishValuation.unit(rarity,5,size.maxKg(),size.maxCm(),cfg)==price.maximum(),"highest size price "+rarity);
            check(price.minimum()>=10&&price.maximum()<=(rarity.equals("hidden")?500000:rarity.equals("legendary")?100000:10000),"hard price limits "+rarity);
        }
        check(cfg.minimumCatchSeconds()==10&&cfg.castSeconds()==60,"10-60 second whole session range");
        var configuration=new org.cloudxmc.fishing.config.ConfigurationManager(null);configuration.publish(cfg);var messages=new org.cloudxmc.fishing.text.Messages(configuration);
        String firstText=net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(messages.component("milestones.first-catch",Map.of("player","xWtree","fish","鲫鱼","stars","⭑","weight","1","length","10","rod","钻石路亚竿")));
        check(firstText.contains("首次钓获"),"first milestone complete text");
        check(firstText.contains("xWtree 使用钻石路亚竿"),"real rod shown in milestone");
        check(cfg.catchMilestones().equals(List.of(100,500,1000,2000,3000,4000,5000)),"requested milestone thresholds");
        for(int threshold:cfg.catchMilestones()){
            var reached=new CatchProgress(threshold-1,0).next(cfg.catchMilestones());check(reached.milestone()==threshold,"milestone "+threshold);
            check(reached.progress().next(cfg.catchMilestones()).milestone()==0,"milestone only once "+threshold);
        }
        check(new CatchProgress(0,0).next(cfg.catchMilestones()).first(),"first successful catch");
        check(!new CatchProgress(1,0).next(cfg.catchMilestones()).first(),"not first twice");
        check(cfg.sizes().get("legendary").maxCm()==10000,"100 metre maximum");
        check(org.cloudxmc.fishing.text.FishMeasurements.length(10000).equals("100m"),"100m display");
        check(org.cloudxmc.fishing.text.FishMeasurements.length(100).equals("1m"),"metre boundary");
        check(org.cloudxmc.fishing.text.FishMeasurements.length(99.9).equals("99.9cm"),"below metre");
        check(org.cloudxmc.fishing.text.FishMeasurements.length(.5).equals("5mm"),"millimetre display");
        check(org.cloudxmc.fishing.text.FishMeasurements.length(1).equals("1cm"),"centimetre boundary");
        check(org.cloudxmc.fishing.text.FishMeasurements.weight(1).equals("1kg"),"kilogram boundary");
        check(org.cloudxmc.fishing.text.FishMeasurements.weight(.999).equals("999g"),"below kilogram");
        check(org.cloudxmc.fishing.text.FishMeasurements.weight(.001).equals("1g"),"gram precision");
        check(org.cloudxmc.fishing.text.FishMeasurements.weight(1.25).equals("1.25kg"),"fractional kg");
        check(org.cloudxmc.fishing.text.FishMeasurements.weight(1.176).equals("1.18kg"),"weight at most two decimal places");
        check(org.cloudxmc.fishing.text.FishMeasurements.length(117.6).equals("1.18m"),"length at most two decimal places");
        check(org.cloudxmc.fishing.manager.FishDataService.number(1.176).equals("1.18"),"legacy placeholders round to two decimals");
        Set<Integer> encounterKinds=new HashSet<>();
        for(int seed=0;seed<100;seed++){
            var encounter=new EncounterState(seed);for(int tick=0;tick<800;tick++){
                encounterKinds.add(encounter.kind());if(encounter.kind()==2)encounter.click();
                encounter.tick(false,encounter.kind()==0,encounter.kind()==3,encounter.kind()==4);
            }check(encounter.successes()>0&&encounter.misses()==0,"encounters can be answered "+seed);
        }
        check(encounterKinds.containsAll(List.of(0,1,2,3,4)),"all five encounter types");
        check(RodWear.choose(cfg.wearRolls(),0)==0,"wear zero boundary");
        check(RodWear.choose(cfg.wearRolls(),.25)==1,"wear first boundary");
        check(RodWear.choose(cfg.wearRolls(),.75)==2,"wear second boundary");
        check(RodWear.choose(cfg.wearRolls(),1)==2,"wear upper boundary");
        check(RodWear.apply(1,2)==0,"wear clamps at zero");check(RodWear.apply(100,0)==100,"zero wear preserves durability");
        var sameTick=new GameState("lure",1,4);while(!sameTick.inTarget() && sameTick.age()<30) sameTick.tick(2,false,false);
        sameTick.click();int before=sameTick.progress();check(before>0,"initial hit accepted");for(int i=0;i<100;i++)sameTick.click();check(before==sameTick.progress(),"same tick packet spam cannot add progress");
        var throttle=new ClickThrottle();var inputPlayer=UUID.randomUUID();long base=1_000_000_000L;
        check(throttle.acquire(inputPlayer,base,200_000_000L),"first click accepted");
        int accepted=0;for(int i=0;i<100;i++)if(throttle.acquire(inputPlayer,base+100_000_000L,200_000_000L))accepted++;
        check(accepted==0,"100 rapid clicks all rejected");
        check(throttle.acquire(inputPlayer,base+200_000_000L,200_000_000L),"rejected packets do not extend cooldown");
        throttle.forget(inputPlayer);check(throttle.acquire(inputPlayer,base+200_000_000L,200_000_000L),"quit cleanup");
        throttle.clear();for(int i=0;i<4096;i++)check(throttle.acquire(new UUID(0,i),base,200_000_000L),"bounded throttle entry");
        check(!throttle.acquire(new UUID(1,1),base,200_000_000L),"hard capacity rejects excess UUID");
        check(throttle.acquire(new UUID(1,1),base+30_000_000_000L,200_000_000L),"idle expiry frees capacity");
        throttle.clear();check(throttle.acquire(new UUID(1,1),base,200_000_000L),"reload cleanup");
        System.out.println("CLOUDFISHING_CORE_CHECKS PASS assertions="+assertions);
    }
}
