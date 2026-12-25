package org.cloudxmc.fishing.manager;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.cloudxmc.fishing.api.CraftEngineAccess;
import org.cloudxmc.fishing.command.CommandAccess;
import org.cloudxmc.fishing.config.FishingSettings;
import org.cloudxmc.fishing.text.Messages;
import org.cloudxmc.fishing.util.TaskScheduler;
import java.util.Map;

/** 只读旧版地面余量。区块加载时换为原饵料图标，原放置者或管理员可一次取回。 */
public final class BaitTinService {
    private static final NamespacedKey TIN = new NamespacedKey("cloudfishing","tin");
    private static final NamespacedKey OWNER = new NamespacedKey("cloudfishing","tin_owner");
    private static final NamespacedKey LEFT = new NamespacedKey("cloudfishing","tin_left");
    private final CraftEngineAccess ce;
    private final Messages messages;
    private final FishingManager fishing;
    private final RodService rods;
    private final CommandAccess access;

    public BaitTinService(CraftEngineAccess ce, Messages messages, FishingManager fishing, RodService rods) {
        this.ce=ce;
        this.messages=messages;
        this.fishing=fishing;
        this.rods=rods;
        this.access=new CommandAccess(messages);
    }

    public FishingSettings.Bait bait(String id) {
        return BaitItems.find(messages.settings(), id);
    }

    public static boolean marked(Entity entity) {
        return (entity instanceof Interaction || entity instanceof ItemDisplay || entity instanceof Shulker) && TaskScheduler.owns(entity)
                && entity.getPersistentDataContainer().has(TIN,PersistentDataType.STRING);
    }

    private boolean available(Player p) {
        if (!TaskScheduler.owns(p) || !p.isOnline() || p.isDead() || p.getGameMode()==GameMode.SPECTATOR
                || !access.use(p)) return false;
        if (!messages.settings().enabled()) { messages.send(p,"disabled"); return false; }
        if (fishing.hasCast(p)) { messages.send(p,"busy"); return false; }
        return true;
    }

    private static Map<String,Object> fields(FishingSettings.Bait bait,int left) {
        return Map.of("bait",bait.name(),"left",left,"capacity",BaitItems.CAPACITY);
    }

    public void restore(ItemDisplay model) {
        if (!marked(model) || !model.isValid()) return;
        for (var part : model.getPassengers()) {
            if (part instanceof Shulker && marked(part) && part.isValid()) part.remove();
        }
        var data = model.getPersistentDataContainer();
        String id = data.get(TIN, PersistentDataType.STRING);
        var entry = bait(id);
        int left = data.getOrDefault(LEFT, PersistentDataType.INTEGER, 0);
        if (entry == null || left < 1 || left > BaitItems.CAPACITY) return;
        var hit = interaction(model);
        if (hit == null) hit = addInteraction(model, id);
        if (hit == null) return;
        var label = messages.component("tin.label", fields(entry, left));
        // 使用下发包中的物品模型，不把可钓鱼的 CE 实物或可兑换数据复制给展示物。
        var icon = new ItemStack(Material.FLOWER_POT);
        var meta = icon.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(id));
        meta.itemName(label);
        icon.setItemMeta(meta);
        model.setItemStack(icon);
        // 旧罐模型以底面为原点。平面图标居中抬高，避免半截埋进地面或侧看消失。
        var pose = model.getTransformation();
        pose.getTranslation().set(0, .35f, 0);
        pose.getScale().set(.60f);
        model.setTransformation(pose);
        model.setBillboard(Display.Billboard.VERTICAL);
        model.customName(label);
        model.setCustomNameVisible(false);
        hit.customName(label);
        hit.setCustomNameVisible(true);
    }

    private static Interaction addInteraction(ItemDisplay model, String id) {
        var at=model.getLocation();
        if (!TaskScheduler.owns(at)) return null;
        var hit=at.getWorld().spawn(at,Interaction.class,e->{
            e.setPersistent(true);
            e.setGravity(false);
            e.setInvulnerable(true);
            e.setInteractionWidth(.72f);
            e.setInteractionHeight(.70f);
            e.setResponsive(true);
            e.getPersistentDataContainer().set(TIN,PersistentDataType.STRING,id);
        });
        boolean attached=false;
        try {
            attached=TaskScheduler.owns(hit) && hit.isValid() && model.isValid() && model.addPassenger(hit);
            return attached ? hit : null;
        } finally {
            if (!attached && TaskScheduler.owns(hit) && hit.isValid()) hit.remove();
        }
    }

    private static Interaction interaction(ItemDisplay model) {
        for (var part:model.getPassengers()) {
            if (part instanceof Interaction hit && marked(hit) && hit.isValid()) return hit;
        }
        return null;
    }

    public void interact(Player p, Interaction hit) {
        interact(p,(Entity)hit);
    }

    public void interact(Player p, Entity part) {
        if (!available(p) || !TaskScheduler.owns(part) || !marked(part) || !part.isValid()) return;
        var root=part instanceof ItemDisplay ? part : part.getVehicle();
        if (!(root instanceof ItemDisplay model) || !TaskScheduler.owns(model) || !marked(model) || !model.isValid()
                || !model.getWorld().equals(p.getWorld()) || model.getLocation().distanceSquared(p.getLocation())>36) return;
        var hit=interaction(model);
        if (hit==null) return;
        var data=model.getPersistentDataContainer();
        int left=data.getOrDefault(LEFT,PersistentDataType.INTEGER,0);
        String id=data.get(TIN,PersistentDataType.STRING);
        var bait=bait(id);
        if (bait==null || left<1 || left>BaitItems.CAPACITY) { messages.send(p,"tin.invalid");return; }
        if (!p.getUniqueId().toString().equals(data.get(OWNER, PersistentDataType.STRING)) && !access.canAdmin(p)) {
            messages.send(p, "tin.owner");
            return;
        }
        var inventory = p.getInventory();
        int slot = inventory.getItemInMainHand().getType().isAir()
                ? inventory.getHeldItemSlot() : inventory.firstEmpty();
        if (slot < 0) { messages.send(p,"tin.full"); return; }
        var item = ce.build(id,p);
        if (item == null || !id.equals(ce.id(item)) || left > item.getMaxStackSize()) {
            messages.send(p,"tin.invalid");
            return;
        }
        item.setAmount(left);
        rods.styleBait(item);
        var current = inventory.getItem(slot);
        if (!p.isOnline() || p.isDead() || (current != null && !current.getType().isAir())
                || !model.isValid() || !hit.isValid() || !model.equals(hit.getVehicle())
                || !id.equals(data.get(TIN, PersistentDataType.STRING))
                || data.getOrDefault(LEFT,PersistentDataType.INTEGER,0) != left) return;

        // 先封存余量。移除乘客触发的同步事件即使重入，也无法领第二次。
        data.remove(LEFT);
        try {
            inventory.setItem(slot,item);
        } catch (RuntimeException failure) {
            data.set(LEFT,PersistentDataType.INTEGER,left);
            throw failure;
        }
        for (var passenger : model.getPassengers()) {
            if (marked(passenger) && passenger.isValid()) passenger.remove();
        }
        model.remove();
        messages.send(p,"tin.picked",fields(bait,left));
    }
}
