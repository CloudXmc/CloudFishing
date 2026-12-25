package org.cloudxmc.fishing.gui;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.cloudxmc.fishing.config.CareerRules.Reward;
import org.cloudxmc.fishing.manager.CareerLedger;
import org.cloudxmc.fishing.manager.CareerRanking;
import org.cloudxmc.fishing.text.FishMeasurements;
import org.cloudxmc.fishing.text.Messages;
import net.kyori.adventure.text.format.TextDecoration;
import static org.bukkit.Material.*;

final class CareerRenderer {
    private final Messages messages;
    static final List<String> MODES = List.of("species","catches","weight");
    CareerRenderer(Messages messages) { this.messages=messages; }

    ItemStack icon(Material type,String key,Map<String,?> values,boolean glow,String... lore) {
        var item = new ItemStack(type);
        var meta = item.getItemMeta();
        meta.displayName(messages.component(key,values).decoration(TextDecoration.ITALIC,false));
        meta.lore(Arrays.stream(lore).map(line -> messages.component(line,values)
                .decoration(TextDecoration.ITALIC,false)).toList());
        meta.setEnchantmentGlintOverride(glow);
        item.setItemMeta(meta);
        return item;
    }

    ItemStack reward(Reward reward,CareerLedger.Profile profile) {
        var state = profile.states().get(reward.key());
        var material = switch (state) {
            case READY -> GOLD_INGOT;
            case PAID -> LIME_DYE;
            case PENDING -> CLOCK;
            case LOCKED -> GRAY_DYE;
        };
        var values = Map.of("count",profile.species(),"target",reward.target(),"coins",reward.coins());
        return icon(material,reward.species()?"career.species":"career.first-"+reward.tier(),values,
                state==CareerLedger.State.READY,"career.money","career."+state.name().toLowerCase(Locale.ROOT));
    }

    void board(ItemStack[] items,List<List<CareerRanking.Entry>> boards,int mode) {
        for (int i=0;i<3;i++) items[2+2*i]=icon(List.of(BOOK,FISHING_ROD,ANVIL).get(i),
                "rank."+MODES.get(i),Map.of(),i==mode,"rank.tip");
        var rows=boards.get(mode);
        if (rows.isEmpty()) items[22]=icon(PAPER,"rank.none",Map.of(),false);
        for (int i=0;i<rows.size();i++) {
            var e=rows.get(i);
            var values=Map.of("rank",i+1,"name",e.name(),"species",e.species(),"catches",e.total(),
                    "weight",FishMeasurements.weight(e.kg()));
            var type=switch(i) {case 0 -> GOLD_INGOT; case 1 -> IRON_INGOT; case 2 -> COPPER_INGOT; default -> PAPER;};
            items[20+i/5*9+i%5]=icon(type,"rank.row",values,false,"rank.value-"+MODES.get(mode));
        }
    }
}
