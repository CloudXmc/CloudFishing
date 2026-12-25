package org.cloudxmc.fishing.manager;

import org.bukkit.Material;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.MainHand;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.cloudxmc.fishing.model.RodMotion;
import org.cloudxmc.fishing.util.TaskScheduler;
import org.cloudxmc.fishing.model.TackleMotion;
import org.cloudxmc.fishing.text.FishingAudio;
import java.util.List;
import org.cloudxmc.fishing.model.WireProjection;
import org.cloudxmc.fishing.model.CastPose;
import org.joml.Vector3f;

/** 只在已持有玩家的实体上下文读写当前竿，保留 CE 自身的数据及其他插件字段。 */
final class RodPresentation {
    private static final int BASE = 210;
    private static final int FIRST_HAND = 300, THIRD_HAND = 600;
    private static final List<Float> SEATED = List.of(0f,0f,0f,0f,418f);
    private static final List<Float> CROUCHED = List.of(0f,0f,0f,0f,423f);
    private final RodService rods;
    private List<Float> frame;
    private final RodMotion motion;
    private final TackleMotion tackle;
    private WireProjection wire;

    RodPresentation(String type, RodService rods) {
        this.rods = rods;
        motion = new RodMotion(type);
        tackle = new TackleMotion(motion.drop());
    }

    boolean begin(FishingSession s, ItemStack edited) {
        var meta = edited.getItemMeta();
        var data = meta.getCustomModelDataComponent();
        if (!data.getFloats().isEmpty() && !ours(data.getFloats())) return false;
        if (!draw(s,null)) return false;
        data.setFloats(frame);
        meta.setCustomModelDataComponent(data);
        return edited.setItemMeta(meta);
    }

    boolean update(FishingSession s, FishingSession.HookView hook, FishingAudio audio) {
        var game = s.game;
        String cue = motion.advance(s.frames, game == null ? 0 : game.progress(),
            game == null ? 0 : game.tension(), game != null && game.surge(), game != null,
            game != null && game.encounter().active(), game != null && game.landing(),
            game != null && game.line().tracking());
        if (cue != null) audio.play(s.player, s.config, cue);
        return draw(s,hook) && syncHand(s);
    }

    boolean paidOut() { return motion.payout() >= 1f; }

    void startRetrieval() {
        tackle.retrieve();
        motion.retrieve();
    }

    boolean returned() { return motion.wound() >= 1f; }

    boolean wind(FishingSession s) {
        return motion.wind() && draw(s,null) && syncHand(s);
    }

    /** 每次姿态或线轮档位变化时更新主手物品，让两种视角走原生手臂模型。 */
    private boolean syncHand(FishingSession s) {
        if (s.spent || s.terminated() || !TaskScheduler.owns(s.player)) return false;
        ItemStack current=s.player.getInventory().getItem(s.hand);
        if (current.getType()!=Material.FISHING_ROD) return false;
        var meta=current.getItemMeta();
        if (!s.rodIdentity.equals(rods.identityOf(meta))) return false;
        var data=meta.getCustomModelDataComponent();
        if (!activeMarker(data.getFloats())) return false;
        if (data.getFloats().equals(frame)) return true;
        data.setFloats(frame);
        meta.setCustomModelDataComponent(data);
        ItemStack updated=current.clone();
        if (!updated.setItemMeta(meta)) return false;
        s.player.getInventory().setItem(s.hand,updated);
        return true;
    }

    private boolean draw(FishingSession s, FishingSession.HookView hook) {
        if (s.terminated() || !TaskScheduler.owns(s.player)) return false;
        var at = s.player.getLocation();
        if (!s.worldId.equals(at.getWorld().getUID()) || hook != null && !s.worldId.equals(hook.world())) return false;
        var anchor = new org.bukkit.Location(at.getWorld(),s.anchorX,s.anchorY,s.anchorZ);
        var origin = new Vector3f((float)(at.getX()-s.anchorX), (float)(at.getY()-s.anchorY),
                (float)(at.getZ()-s.anchorZ));
        var pose = CastPose.handFrame(origin,s.player.getBodyYaw(),at.getPitch(),s.player.isInsideVehicle(),
                s.player.getPose()==Pose.SNEAKING,s.player.getMainHand()==MainHand.LEFT,
                s.rod.type(),motion);
        float first = FIRST_HAND + pose.first(), third = THIRD_HAND + pose.third();
        float tipFrame = BASE + motion.tip(), wheelFrame = BASE + motion.wheel();
        boolean turning = frame != null && frame.get(4) != third;
        if (frame == null || turning || frame.get(3) != first || frame.get(1) != tipFrame || frame.get(2) != wheelFrame)
            frame = List.of(0f,tipFrame,wheelFrame,first,third);
        if (wire == null) wire = new WireProjection(at.getYaw());
        var target = hook == null ? null : new Vector3f((float)(hook.x()-s.anchorX),
                (float)(hook.y()+.29-s.anchorY), (float)(hook.z()-s.anchorZ));
        var tip = pose.tip();
        var bobber = tackle.sample(tip,target,motion);
        int tension = s.game == null ? 0 : s.game.tension();
        var line = wire.project(tip,bobber,tension);
        return line != null && s.display.update(anchor,wire,line,bobber,tackle.hanging(),turning);
    }

    private static boolean ours(List<Float> values) {
        return SEATED.equals(values) || CROUCHED.equals(values) || activeMarker(values);
    }

    private static boolean activeMarker(List<Float> values) {
        return values.size() == 5 && values.get(0) == 0f
            && values.get(1) >= BASE && values.get(1) <= BASE + 15
            && values.get(2) >= BASE && values.get(2) <= BASE + 11
            && values.get(3) >= FIRST_HAND+CastPose.FIRST_MIN && values.get(3) <= FIRST_HAND+CastPose.FIRST_MAX
            && values.get(4) >= THIRD_HAND+CastPose.THIRD_MIN && values.get(4) <= THIRD_HAND+CastPose.THIRD_MAX;
    }

    /** 只有坐姿和潜行需要修正待机角度。未知自定义数据原样保留。 */
    static boolean idle(ItemStack item, boolean seated, boolean crouched) {
        if (!seated && !crouched) return clearMarker(item);
        var meta = item.getItemMeta();
        var data = meta.getCustomModelDataComponent();
        var target = seated ? SEATED : CROUCHED;
        if (data.getFloats().equals(target)) return false;
        if (!data.getFloats().isEmpty() && !clearMarker(meta)) return false;
        data.setFloats(target);
        meta.setCustomModelDataComponent(data);
        return item.setItemMeta(meta);
    }

    static boolean clearMarker(ItemStack item) {
        var meta = item.getItemMeta();
        return clearMarker(meta) && item.setItemMeta(meta);
    }

    static boolean clearMarker(ItemMeta meta) {
        var data = meta.getCustomModelDataComponent();
        var values=data.getFloats();
        boolean legacy=values.size()==3 && values.get(0)==0f
                && (values.get(1)==209f && values.get(2)==210f
                    || values.get(1)>=210f && values.get(1)<=BASE+15
                        && values.get(2)>=BASE && values.get(2)<=BASE+11);
        if (!ours(values) && !legacy) return false;
        data.setFloats(List.of());
        boolean empty = data.getStrings().isEmpty() && data.getFlags().isEmpty() && data.getColors().isEmpty();
        meta.setCustomModelDataComponent(empty ? null : data);
        return true;
    }

    void clear(FishingSession s) {
        if (s.rodIdentity.isEmpty()) return;
        if (s.spent) return;
        var inventory = s.player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            var item = inventory.getItem(slot);
            if (item == null || item.getType() != Material.FISHING_ROD || !s.rodIdentity.equals(rods.identity(item))) continue;
            if (!s.committed && !ours(item.getItemMeta().getCustomModelDataComponent().getFloats())) return;
            var clean = item.clone();
            if (clearMarker(clean)) inventory.setItem(slot,clean);
            return;
        }
    }
}
