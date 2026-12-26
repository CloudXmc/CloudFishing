package org.cloudxmc.fishing.manager;

import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Boat;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.cloudxmc.fishing.util.TaskScheduler;

/** 在玩家所属区域内将本刻的位置副本校准到 26.3 客户端乘客座位。 */
final class BoatSeat {
    private BoatSeat() {}

    static float align(Player player, Boat boat, Location position) {
        // 移船包处理时驾驶员坐标可能暂时等于船心。每次从船身重建，避免重复扣除座高。
        if (!TaskScheduler.owns(boat) || !boat.isValid()) return player.getBodyYaw();
        var seat = boat.getLocation();
        if (!seat.getWorld().equals(position.getWorld())) return player.getBodyYaw();
        var type = boat.getType();
        boolean raft = type == EntityType.BAMBOO_RAFT || type == EntityType.BAMBOO_CHEST_RAFT;
        double height = boat.getHeight() * (raft ? 8.0 / 9.0 : 1.0 / 3.0);
        var scale = player.getAttribute(Attribute.SCALE);
        double attachment = .6 * (scale == null ? 1 : scale.getValue());
        var riders = boat.getPassengers();
        double forward = boat instanceof ChestBoat ? 0.15 : 0;
        if (riders.size() > 1) forward = riders.getFirst().equals(player) ? .2 : -.6;
        double yaw = Math.toRadians(seat.getYaw());
        position.setX(seat.getX() - Math.sin(yaw)*forward);
        position.setY(seat.getY() + height - attachment);
        position.setZ(seat.getZ() + Math.cos(yaw)*forward);
        return seat.getYaw();
    }
}
