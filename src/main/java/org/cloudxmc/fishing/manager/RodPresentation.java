package org.cloudxmc.fishing.manager;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.cloudxmc.fishing.model.RodMotion;
import org.cloudxmc.fishing.model.TackleMotion;
import org.cloudxmc.fishing.text.FishingAudio;
import java.util.List;
import org.cloudxmc.fishing.model.WireProjection;
import org.cloudxmc.fishing.model.CastPose;
import org.bukkit.inventory.MainHand;
import org.joml.Vector3f;

/** 只在已持有玩家的实体上下文读写当前竿，保留 CE 自身的数据及其他插件字段。 */
final class RodPresentation {
    private static final int BASE = 210;
    private static final List<Float> IDLE = List.of(0f,209f,210f);

    static boolean markIdle(ItemStack copy) {
        var meta = copy.getItemMeta();
        var data = meta.getCustomModelDataComponent();
        if (!data.getFloats().isEmpty() && !ours(data.getFloats())) return false;
        data.setFloats(IDLE);
        meta.setCustomModelDataComponent(data);
        return copy.setItemMeta(meta);
    }

    static boolean idleMarker(ItemStack item) {
        return item.getType() == Material.FISHING_ROD
            && IDLE.equals(item.getItemMeta().getCustomModelDataComponent().getFloats());
    }
    private final RodMotion motion;
    private final TackleMotion tackle;
    private WireProjection wire;

    RodPresentation(String type) {
        motion = new RodMotion(type);
        tackle = new TackleMotion(motion.drop());
    }

    boolean begin(FishingSession s, ItemStack edited) {
        var meta = edited.getItemMeta();
        var data = meta.getCustomModelDataComponent();
        if (!data.getFloats().isEmpty() && !ours(data.getFloats())) return false;
        // 只在开始和结束修改手持标记。动作帧由无身份数据的展示竿承担。
        data.setFloats(List.of(0f, (float)BASE, (float)BASE));
        meta.setCustomModelDataComponent(data);
        return edited.setItemMeta(meta) && draw(s,null);
    }

    boolean update(FishingSession s, FishingSession.HookView hook, FishingAudio audio) {
        var game = s.game;
        String cue = motion.advance(s.frames, game == null ? 0 : game.progress(),
            game == null ? 0 : game.tension(), game != null && game.surge(), game != null,
            game != null && game.encounter().active(), game != null && game.landing(),
            game != null && game.line().tracking());
        if (cue != null) audio.play(s.player, s.config, cue);
        return draw(s,hook);
    }

    boolean paidOut() { return motion.payout() >= 1f; }

    void startRetrieval() {
        tackle.retrieve();
        motion.retrieve();
    }

    boolean returned() { return motion.wound() >= 1f; }

    boolean wind(FishingSession s) {
        return motion.wind() && draw(s,null);
    }

    private boolean draw(FishingSession s, FishingSession.HookView hook) {
        var eye = s.player.getEyeLocation();
        var anchor = new org.bukkit.Location(eye.getWorld(),s.anchorX,s.anchorY,s.anchorZ);
        var origin = new Vector3f((float)(eye.getX()-s.anchorX), (float)(eye.getY()-s.anchorY),
                (float)(eye.getZ()-s.anchorZ));
        var pose = CastPose.held(origin,eye.getYaw(),eye.getPitch(),s.player.getBodyYaw(),
                s.player.isSneaking(),s.player.getMainHand()==MainHand.LEFT,s.rod.type(),motion);
        if (wire == null) {
            pose = s.display.firstPose(pose);
            wire = new WireProjection(eye.getYaw());
        } else {
            pose = s.display.follow(pose);
        }
        var target = hook == null ? null : new Vector3f((float)(hook.x()-s.anchorX),
                (float)(hook.y()+.29-s.anchorY), (float)(hook.z()-s.anchorZ));
        var tip = pose.tip();
        var bobber = tackle.sample(tip,target,motion);
        int tension = s.game == null ? 0 : s.game.tension();
        var line = wire.project(tip,bobber,tension);
        return line != null && s.display.update(anchor,pose,motion.tip(),motion.wheel(),wire,line,bobber,tackle.hanging());
    }

    private static boolean ours(List<Float> values) {
        return IDLE.equals(values) || values.size() == 3 && values.get(0) == 0f && values.get(1) >= BASE
            && values.get(1) <= BASE + 10 && values.get(2) >= BASE && values.get(2) <= BASE + 11;
    }

    static boolean clearMarker(ItemStack item) {
        var meta = item.getItemMeta();
        return clearMarker(meta) && item.setItemMeta(meta);
    }

    static boolean clearMarker(ItemMeta meta) {
        var data = meta.getCustomModelDataComponent();
        if (!ours(data.getFloats())) return false;
        data.setFloats(List.of());
        boolean empty = data.getStrings().isEmpty() && data.getFlags().isEmpty() && data.getColors().isEmpty();
        meta.setCustomModelDataComponent(empty ? null : data);
        return true;
    }

    void clear(FishingSession s, RodService rods) {
        if (s.rodIdentity.isEmpty()) return;
        if (s.spent) return;
        var inventory = s.player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            var item = inventory.getItem(slot);
            if (item == null || item.getType() != Material.FISHING_ROD || !s.rodIdentity.equals(rods.identity(item))) continue;
            if (!s.committed && !idleMarker(item)) return;
            var clean = item.clone();
            if (clearMarker(clean)) inventory.setItem(slot,clean);
            return;
        }
    }
}
