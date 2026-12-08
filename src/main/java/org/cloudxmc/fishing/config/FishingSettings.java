package org.cloudxmc.fishing.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.Material;
import java.util.*;

/** 重载完整校验后发布的不可变配置；游戏会话持有自己的快照。 */
public record FishingSettings(boolean enabled,int maximum,int castSeconds,int gameSeconds,int period,double distance,
        double maximumChance,Map<String,Double> bonuses,Map<String,Rod> rods,List<Bait> baits,
        Map<String,List<Fish>> pools,Map<String,Double> difficulties,String fallback,Map<String,String> text,
        int segments,String filled,String empty,boolean fontHud,boolean audio,Map<String,AudioCue> sounds,Map<String,PriceRange> prices,
        Map<String,Size> sizes,Map<String,MenuItem> menu,int starsMin,int starsMax,int minimumCatchSeconds,int waitMinSeconds,int waitMaxSeconds,List<Integer> catchMilestones,List<WearRoll> wearRolls,boolean forwardDrag,boolean cameraLock) {
    public record Rod(String id,String type,String tier){}
    public record Bait(String id,String name,double chance){}
    public record Fish(String id,String rarity,int weight){}
    public record Size(double minKg,double maxKg,double minCm,double maxCm){}
    public record MenuItem(Material material,String name,List<String> lore){public MenuItem{lore=List.copyOf(lore);}}
    public record AudioCue(String key,float volume,float pitch){}
    public record PriceRange(double minimum,double maximum){}
    public record WearRoll(int loss,double weight){}
    public FishingSettings{bonuses=Map.copyOf(bonuses);rods=Map.copyOf(rods);baits=List.copyOf(baits);pools=Map.copyOf(pools);difficulties=Map.copyOf(difficulties);text=Map.copyOf(text);sounds=Map.copyOf(sounds);prices=Map.copyOf(prices);sizes=Map.copyOf(sizes);menu=Map.copyOf(menu);catchMilestones=List.copyOf(catchMilestones);wearRolls=List.copyOf(wearRolls);}
    public static final List<String> TYPES=List.of("lure","pole","iso","surf","fly");
    public static final List<String> TIERS=List.of("platinum","gold","diamond","alloy","crystal");
    public static final List<String> RARITIES=List.of("common","advanced","rare","mythic","legendary");
    public static final List<String> AUDIO_ACTIONS=List.of("cast","water_entry","wait","bite","reel","twitch","release","run","strain","timing_hit","timing_miss","progress","landing","line_break","escape","retrieve","catch_success","rare_catch","wheel_fast","line_creak");
    public static FishingSettings parse(Map<String,YamlConfiguration> files){
        var c=files.get("config.yml");var m=files.get("messages.yml");var r=files.get("rods.yml");var p=files.get("pools.yml");var g=files.get("gui.yml");
        Map<String,String> text=new HashMap<>();for(String key:m.getKeys(true))if(m.isString(key))text.put(key,m.getString(key));
        Map<String,Rod> rods=new HashMap<>();var root=r.getConfigurationSection("rods");if(root==null)throw new IllegalArgumentException("rods");
        for(String id:root.getKeys(false)){id(id);String type=root.getString(id+".type"),tier=root.getString(id+".tier");if(!TYPES.contains(type)||!TIERS.contains(tier))throw new IllegalArgumentException(id);rods.put(id,new Rod(id,type,tier));}
        Map<String,Double> bonuses=new HashMap<>();for(String tier:TIERS)bonuses.put(tier,range(c.getDouble("success.tier-bonus-percent."+tier),0,100,"bonus"));
        List<Bait> baits=new ArrayList<>();var b=c.getConfigurationSection("baits");if(b==null)throw new IllegalArgumentException("baits");
        for(String key:b.getKeys(false)){String item=b.getString(key+".item-id");id(item);baits.add(new Bait(item,b.getString(key+".display-name",key),range(b.getDouble(key+".success-percent"),0,100,"bait")));}
        Map<String,List<Fish>> pools=new HashMap<>();var pool=p.getConfigurationSection("biomes");if(pool==null)throw new IllegalArgumentException("biomes");
        for(String biome:pool.getKeys(false)){id(biome);List<Fish> fish=new ArrayList<>();Set<String> seen=new HashSet<>();
            for(var entry:pool.getMapList(biome+".fish")){String item=String.valueOf(entry.get("item-id")),rarity=String.valueOf(entry.get("rarity"));id(item);
                if(!RARITIES.contains(rarity)||!seen.add(item))throw new IllegalArgumentException(item);
                Object n=entry.get("weight");if(!(n instanceof Number number))throw new IllegalArgumentException("weight");int weight=(int)range(number.doubleValue(),1,1000000,"weight");fish.add(new Fish(item,rarity,weight));}
            if(fish.isEmpty()||fish.size()>28)throw new IllegalArgumentException("pool size");pools.put(biome,List.copyOf(fish));}
        String fallback=c.getString("fallback-biome","");if(!fallback.isEmpty()&&!pools.containsKey(fallback))throw new IllegalArgumentException("fallback");
        Map<String,Double> diff=new HashMap<>();Map<String,PriceRange> prices=new HashMap<>();Map<String,Size> sizes=new HashMap<>();
        for(String rarity:RARITIES){diff.put(rarity,range(c.getDouble("difficulty."+rarity,1),.5,3,"difficulty"));
            double cap=rarity.equals("legendary")?100000:10000;
            double minPrice=range(c.getDouble("valuation.price-ranges."+rarity+".minimum",10),10,cap,"minimum price");
            prices.put(rarity,new PriceRange(minPrice,range(c.getDouble("valuation.price-ranges."+rarity+".maximum",cap),minPrice,cap,"maximum price")));
            String path="fish-size."+rarity+".";double minKg=range(c.getDouble(path+"minimum-kg",.2),.001,10000,"kg"),maxKg=range(c.getDouble(path+"maximum-kg",5),minKg,10000,"kg");
            double minCm=range(c.getDouble(path+"minimum-cm",5),.1,10000,"cm"),maxCm=range(c.getDouble(path+"maximum-cm",50),minCm,10000,"cm");sizes.put(rarity,new Size(minKg,maxKg,minCm,maxCm));}
        Map<String,MenuItem> menu=new HashMap<>();for(String key:List.of("border","estimate","estimating","sell","close","empty","confirm","back")){
            Material material=Material.matchMaterial(g.getString(key+".material","PAPER"));if(material==null)throw new IllegalArgumentException("GUI "+key);
            menu.put(key,new MenuItem(material,g.getString(key+".name",""),g.getStringList(key+".lore")));}
        text.put("gui-title",g.getString("title","鱼获估价回收"));text.put("confirm-title",g.getString("confirm-title","确认回收"));
        int lo=(int)range(c.getInt("fish-quality.minimum-stars",1),1,5,"stars"),hi=(int)range(c.getInt("fish-quality.maximum-stars",5),lo,5,"stars");
        Map<String,AudioCue> sounds=new HashMap<>();
        for(String action:AUDIO_ACTIONS){
            String path="audio.sounds."+action+".",key=c.getString(path+"key","cloudx_fishing:"+action);id(key);
            sounds.put(action,new AudioCue(key,(float)range(c.getDouble(path+"volume",.5),0,2,"volume"),(float)range(c.getDouble(path+"pitch",1),.5,2,"pitch")));
        }
        int minimumCatch=(int)range(c.getInt("timing.minimum-catch-seconds",10),10,60,"minimum catch");
        int waitMin=(int)range(c.getInt("timing.wait-minimum-seconds",4),1,40,"wait min"),waitMax=(int)range(c.getInt("timing.wait-maximum-seconds",28),waitMin,50,"wait max");
        List<Integer> milestones=c.getIntegerList("announcements.catch-count-milestones").stream().distinct().sorted().toList();
        if(milestones.size()>64||milestones.stream().anyMatch(v->v<1||v>1000000000))throw new IllegalArgumentException("catch milestones");
        var wearSection=c.getConfigurationSection("rod-durability.loss-weights");if(wearSection==null)throw new IllegalArgumentException("wear weights");
        List<WearRoll> wear=new ArrayList<>();
        for(String loss:wearSection.getKeys(false))wear.add(new WearRoll((int)range(Integer.parseInt(loss),0,10,"wear loss"),range(wearSection.getDouble(loss),0,1000000,"wear weight")));
        wear.sort(Comparator.comparingInt(WearRoll::loss));
        if(wear.isEmpty()||wear.stream().noneMatch(v->v.loss()>0&&v.weight()>0))throw new IllegalArgumentException("wear must include positive loss");
        return new FishingSettings(c.getBoolean("system.enabled",true),(int)range(c.getInt("system.maximum-sessions",256),1,1024,"sessions"),
            (int)range(c.getInt("system.cast-timeout-seconds",60),minimumCatch,60,"timeout"),(int)range(c.getInt("system.game-timeout-seconds",40),10,60,"game-timeout"),
            (int)range(c.getInt("system.tick-period",2),1,10,"period"),range(c.getDouble("system.maximum-distance",32),4,64,"distance"),
            range(c.getDouble("success.maximum-percent",100),0,100,"chance"),bonuses,rods,baits,pools,diff,fallback,text,
            (int)range(c.getInt("actionbar.segments",16),8,32,"segments"),symbol(c.getString("actionbar.filled","■")),symbol(c.getString("actionbar.empty","□")),
            c.getBoolean("actionbar.font-hud",true),c.getBoolean("audio.enabled",true),sounds,prices,sizes,menu,lo,hi,minimumCatch,waitMin,waitMax,milestones,wear,c.getBoolean("interaction.forward-drag",true),c.getBoolean("interaction.camera-lock",true));
    }
    private static String symbol(String s){if(s==null||s.isBlank()||s.length()>4)throw new IllegalArgumentException("bar");return s;}
    private static void id(String id){if(id==null||!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("id "+id);}
    private static double range(double v,double min,double max,String name){if(!Double.isFinite(v)||v<min||v>max)throw new IllegalArgumentException(name);return v;}
}
