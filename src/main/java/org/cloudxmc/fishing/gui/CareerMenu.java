package org.cloudxmc.fishing.gui;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.cloudxmc.fishing.command.CommandAccess;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.config.CareerRules.Reward;
import org.cloudxmc.fishing.manager.*;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.text.FishingAudio;

/** 状态只挂在玩家当前箱子上。异步返回时重新检查窗口，避免关窗后刷新或重复领取。 */
public final class CareerMenu {
    private static final class Panel implements InventoryHolder {
        final FishingSettings cfg;
        final boolean ranking;
        Inventory inventory;
        int mode;
        boolean busy=true;
        List<List<CareerRanking.Entry>> boards;
        CareerLedger.Profile profile;
        final Map<Integer,Reward> entries=new HashMap<>();
        Panel(FishingSettings cfg,boolean ranking) {this.cfg=cfg; this.ranking=ranking;}
        public Inventory getInventory(){return inventory;}
    }
    private final CareerService service;
    private final TaskScheduler tasks;
    private final Messages messages;
    private final CommandAccess access;
    private final FishingHub hub;
    private final CareerRenderer renderer;

    public CareerMenu(CareerService service,TaskScheduler tasks,Messages messages,FishingHub hub) {
        this.service=service;
        this.tasks=tasks;
        this.messages=messages;
        this.hub=hub;
        access=new CommandAccess(messages);
        renderer=new CareerRenderer(messages);
    }

    public void open(Player p,boolean ranking) {
        if (!TaskScheduler.owns(p) || !p.isOnline() || !access.use(p)) return;
        var panel=new Panel(messages.settings(),ranking);
        panel.inventory=Bukkit.createInventory(panel,54,messages.component(ranking?"rank.title":"career.title",Map.of()));
        panel.inventory.setItem(22,renderer.icon(Material.CLOCK,"career.loading",Map.of(),false));
        if (p.openInventory(panel.inventory)==null || !current(p,panel)) return;
        if (ranking) service.ranks(p,boards -> {
            if (!current(p,panel)) return;
            if (boards==null) { fail(p); return; }
            panel.boards=boards;
            draw(panel);
        });
        else refresh(p,panel);
    }

    private void fail(Player p) {
        p.closeInventory();
        messages.send(p,"career.error");
    }
    private boolean current(Player p,Panel panel) {
        return p.isOnline() && p.getOpenInventory().getTopInventory().getHolder()==panel && messages.settings()==panel.cfg;
    }

    private void refresh(Player p,Panel panel) {
        service.rewards(p,panel.cfg,profile -> {
            if (!current(p,panel)) return;
            if (profile==null) { fail(p); return; }
            panel.profile=profile;
            draw(panel);
        });
    }

    private void draw(Panel panel) {
        var items=new ItemStack[54];
        items[49]=renderer.icon(Material.ARROW,"career.back",Map.of(),false);
        if (panel.ranking) renderer.board(items,panel.boards,panel.mode);
        else {
            int n=0,first=0;
            var rewards=panel.cfg.career().rewards();
            int total=(int)rewards.stream().filter(Reward::species).count();
            items[4]=renderer.icon(Material.BOOK,"career.total",Map.of("count",panel.profile.species()),false,"career.tip");
            for (Reward reward:rewards) {
                int slot;
                if (!reward.species()) slot=first<4 ? 37+2*first++ : 40;
                else if (total<=8) { slot=10+n/4*9+(n%4)*2; n++; }
                else {slot=10+n/7*9+n%7;n++;}
                panel.entries.put(slot,reward);
                items[slot]=renderer.reward(reward,panel.profile);
            }
        }
        panel.inventory.setContents(items);
        panel.busy=false;
    }

    public boolean owns(Inventory top) {return top.getHolder() instanceof Panel;}
    public void click(Player p,Inventory top,int slot) {
        if (!TaskScheduler.owns(p) || !(top.getHolder() instanceof Panel panel) || panel.busy) return;
        if (slot < 0 || slot >= top.getSize() || top.getItem(slot) == null) return;
        panel.busy=true;
        tasks.later(p,() -> {
            if (!current(p,panel) || !access.use(p)) return;
            FishingAudio.menuClick(p, panel.cfg);
            if (slot==49) {hub.open(p);return;}
            panel.busy=false;
            if (panel.ranking) {
                if (slot==2 || slot==4 || slot==6) {panel.mode=slot/2-1; draw(panel);}
                return;
            }
            var reward=panel.entries.get(slot);
            if (reward==null || panel.profile.states().get(reward.key())!=CareerLedger.State.READY) return;
            panel.busy=true;
            panel.inventory.setItem(slot,renderer.icon(Material.CLOCK,"career.loading",Map.of(),false));
            service.claim(p,panel.cfg,reward,key -> {
                messages.send(p,key,Map.of("coins",reward.coins()));
                if (current(p,panel)) refresh(p,panel);
            });
        });
    }
}
