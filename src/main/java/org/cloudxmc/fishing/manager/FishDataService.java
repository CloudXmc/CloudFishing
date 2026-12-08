package org.cloudxmc.fishing.manager;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import java.nio.file.*;
import java.security.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** 重量/长度/星级只签发一次；Lore仅展示，回收验证签名而不信任文案。 */
public final class FishDataService {
    private final NamespacedKey record,signature;private final byte[] secret;private final Messages messages;
    public FishDataService(Plugin plugin,Messages messages)throws Exception{
        this.messages=messages;record=new NamespacedKey(plugin,"fish_record");signature=new NamespacedKey(plugin,"fish_signature");
        var path=plugin.getDataFolder().toPath().resolve("fish-signing.key");Files.createDirectories(path.getParent());
        if(!Files.exists(path)){var bytes=new byte[32];new SecureRandom().nextBytes(bytes);Files.write(path,bytes,StandardOpenOption.CREATE_NEW);}
        secret=Files.readAllBytes(path);if(secret.length!=32)throw new IllegalArgumentException("fish-signing.key");
    }
    public record Data(String id,String rarity,int stars,double kg,double cm,String serial){}
    public Data create(String id,String rarity,FishingSettings cfg,java.util.random.RandomGenerator random){
        var size=cfg.sizes().get(rarity);int stars=random.nextInt(cfg.starsMin(),cfg.starsMax()+1);
        double ratio=(stars-1+random.nextDouble())/5;
        double kg=Math.round((size.minKg()+(size.maxKg()-size.minKg())*ratio)*1000)/1000.0;
        double cm=Math.round((size.minCm()+(size.maxCm()-size.minCm())*ratio)*10)/10.0;
        return new Data(id,rarity,stars,kg,cm,UUID.randomUUID().toString());
    }
    public void apply(ItemStack item,Data data){
        String saved=String.join("|",data.id(),data.rarity(),String.valueOf(data.stars()),String.valueOf(data.kg()),String.valueOf(data.cm()),data.serial());
        var meta=item.getItemMeta();var pdc=meta.getPersistentDataContainer();pdc.set(record,PersistentDataType.STRING,saved);pdc.set(signature,PersistentDataType.STRING,sign(saved));
        meta.lore(List.of(messages.component("fish-lore.stars",Map.of("stars","⭑".repeat(data.stars()))),
                messages.component("fish-lore.size",Map.of("weight",number(data.kg()),"length",number(data.cm()),
                    "weight_display",org.cloudxmc.fishing.text.FishMeasurements.weight(data.kg()),"length_display",org.cloudxmc.fishing.text.FishMeasurements.length(data.cm())))));
        item.setItemMeta(meta);
    }
    public Optional<Data> read(ItemStack item,CraftEngineAccess ce){
        if(item==null||item.getType().isAir()||!item.hasItemMeta())return Optional.empty();var pdc=item.getItemMeta().getPersistentDataContainer();
        String saved=pdc.get(record,PersistentDataType.STRING),sig=pdc.get(signature,PersistentDataType.STRING);
        if(saved==null||sig==null||!MessageDigest.isEqual(sign(saved).getBytes(StandardCharsets.UTF_8),sig.getBytes(StandardCharsets.UTF_8)))return Optional.empty();
        try{var a=saved.split("\\|",-1);if(a.length!=6||!a[0].equals(ce.id(item))||!FishingSettings.RARITIES.contains(a[1]))return Optional.empty();
            int stars=Integer.parseInt(a[2]);double kg=Double.parseDouble(a[3]),cm=Double.parseDouble(a[4]);UUID.fromString(a[5]);
            if(stars<1||stars>5||!Double.isFinite(kg)||!Double.isFinite(cm)||kg<.001||kg>10000||cm<.1||cm>10000)return Optional.empty();
            return Optional.of(new Data(a[0],a[1],stars,kg,cm,a[5]));
        }catch(RuntimeException e){return Optional.empty();}
    }
    private String sign(String value){try{var mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(secret,"HmacSHA256"));return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    public static String number(double n){return java.math.BigDecimal.valueOf(n).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();}
}
