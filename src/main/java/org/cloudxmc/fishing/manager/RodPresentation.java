package org.cloudxmc.fishing.manager;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.cloudxmc.fishing.model.RodMotion;
import org.cloudxmc.fishing.text.FishingAudio;
import java.util.List;
import org.cloudxmc.fishing.model.LineProjection;
import org.cloudxmc.fishing.model.CastPose;
import org.bukkit.inventory.MainHand;
import org.joml.Vector3f;

/** 只在已持有玩家的实体上下文读写当前竿，保留 CE 自身的数据及其他插件字段。 */
final class RodPresentation {
    private static final int BASE = 210;
    private final RodMotion motion;
    // 只在玩家所有者保存本次展示的相对坐标，收线阶段不再读取物理钩。
    private Vector3f lastBobber;
    private Vector3f retrieveFrom;

    RodPresentation(String type) { motion = new RodMotion(type); }

    boolean begin(FishingSession s, ItemStack edited, FishingAudio audio) {
        var meta = edited.getItemMeta();
        var data = meta.getCustomModelDataComponent();
        if (!data.getFloats().isEmpty() && !ours(data.getFloats())) return false;
        // 只在开始和结束修改手持标记。动作帧由无身份数据的展示竿承担。
        data.setFloats(List.of(0f, (float)BASE, (float)BASE));
        meta.setCustomModelDataComponent(data);
        if (!edited.setItemMeta(meta) || !draw(s,null)) return false;
        if (motion.telescopic()) audio.play(s.player, s.config, "rod_extend");
        return true;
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
        // 最后一帧已经是收线起点。即使还没出线，也让已伸出的竿身顺势回手。
        retrieveFrom = lastBobber;
        motion.retrieve();
    }

    boolean wind(FishingSession s) {
        // 逐刻绘制 1 至 12，既不重复起点，也不遗漏最后一帧。
        return motion.wind() && draw(s,null);
    }

    private boolean draw(FishingSession s, FishingSession.HookView hook) {
        var eye = s.player.getEyeLocation();
        var anchor = new org.bukkit.Location(eye.getWorld(),s.anchorX,s.anchorY,s.anchorZ);
        var origin = new Vector3f((float)(eye.getX()-s.anchorX), (float)(eye.getY()-s.anchorY),
                (float)(eye.getZ()-s.anchorZ));
        var pose = CastPose.held(origin,eye.getYaw(),eye.getPitch(),s.player.getBodyYaw(),
                s.player.isSneaking(),s.player.getMainHand()==MainHand.LEFT,s.rod.type(),
                motion.lift(),motion.drawBack(),motion.rest());
        boolean winding = retrieveFrom != null;
        if (!winding && (hook == null || motion.payout() == 0))
            return s.display.update(anchor,pose,motion.rest(),motion.tip(),motion.wheel(),null,null);
        var target = winding ? retrieveFrom : new Vector3f((float)(hook.x()-s.anchorX),
                (float)(hook.y()+.29-s.anchorY), (float)(hook.z()-s.anchorZ));
        float fraction = winding ? 1 - motion.wound() : motion.payout();
        var tip = pose.tip();
        var bobber = LineProjection.travel(tip,target,fraction,winding);
        int tension = s.game == null ? 0 : s.game.tension();
        var line = LineProjection.connect(tip,bobber,tension);
        if (line == null && tip.distanceSquared(bobber) > .000001f) return false;
        lastBobber = bobber;
        return s.display.update(anchor,pose,motion.rest(),motion.tip(),motion.wheel(),line,bobber);
    }

    private static boolean ours(List<Float> values) {
        return values.size() == 3 && values.get(0) == 0f && values.get(1) >= BASE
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

    void clear(FishingSession s, RodService rods, FishingAudio audio) {
        if (!s.committed || s.rodIdentity.isEmpty()) return;
        if (motion.telescopic() && s.player.isOnline() && !s.player.isDead()) {
            audio.play(s.player, s.config, "rod_fold");
        }
        if (s.spent) return;
        var inventory = s.player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            var item = inventory.getItem(slot);
            if (item == null || item.getType() != Material.FISHING_ROD || !s.rodIdentity.equals(rods.identity(item))) continue;
            if (clearMarker(item)) inventory.setItem(slot,item);
            return;
        }
    }
}
