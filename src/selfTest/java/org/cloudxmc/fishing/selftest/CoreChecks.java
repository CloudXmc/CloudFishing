package org.cloudxmc.fishing.selftest;

import org.bukkit.configuration.file.YamlConfiguration;
import org.cloudxmc.fishing.config.FishingSettings;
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
        return FishingSettings.parse(files);
    }
    public static void main(String[] args){
        var cfg=config();check(cfg.rods().size()==25,"25 rods");check(cfg.baits().size()==12,"12 baits");
        check(cfg.pools().size()==40,"40 overworld biome pools");check(cfg.pools().values().stream().allMatch(pool->pool.size()==25),"25 fish per biome");check(cfg.pools().values().stream().mapToInt(List::size).sum()==1000,"1000 fish");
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
        check(FishingMath.value(Double.NaN,5,8)==0,"reject NaN value");check(FishingMath.value(1,5,10)==16,"value quality");
        // 用控制器模拟合规输入，所有默认难度/五种竿都应在40秒内可完成。
        for(String type:FishingSettings.TYPES)for(double difficulty:cfg.difficulties().values())for(long seed=0;seed<100;seed++){
            var game=new GameState(type,difficulty,seed);
            while(game.age()<cfg.gameSeconds()*20&&!game.landing()&&!game.broken()){
                if(game.encounter().kind()==2)game.click();
                else if(type.equals("lure")&&game.pull())game.click();
                if((type.equals("iso")||type.equals("fly"))&&game.inTarget()&&!game.targetUsed())game.click();
                boolean pull=game.encounter().kind()!=1&&!game.surge()&&game.tension()<45;
                // 抬头窗口只在机会中输入；避免进度满的同tick直接收鱼。
                game.tick(1,pull,game.encounter().kind()==0,game.encounter().kind()==3,game.encounter().kind()==4);
            }
            check(game.landing()&&!game.broken(),"winnable "+type+" "+difficulty+" age="+game.age());
            game.tick(cfg.period(),false,true);check(game.won(),"head raise lands fish");
        }
        var overload=new GameState("pole",1.5);for(int i=0;i<300&&!overload.broken();i++)overload.tick(2,true,false);check(overload.broken(),"ignoring tension breaks line");
        var spam=new GameState("lure",1.5);for(int i=0;i<20;i++){spam.click();spam.tick(2,false,false);}check(spam.broken(),"lure spam breaks line");
        check(cfg.sounds().size()==20,"20 configured audio cues");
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
            check(price.minimum()>=10&&price.maximum()<=(rarity.equals("legendary")?100000:10000),"hard price limits "+rarity);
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
        var sameTick=new GameState("lure",1,4);sameTick.click();int before=sameTick.progress();for(int i=0;i<100;i++)sameTick.click();check(before==sameTick.progress(),"same tick packet spam cannot add progress");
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
