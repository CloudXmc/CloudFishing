package org.cloudxmc.fishing.model;

import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/** 单次真实钓获的快照。签发编号独立，任何堆叠都不是多条独立的鱼。 */
public record SaleLine(ItemStack original, UUID serial, String fishId, long unitCents, boolean hidden) {
    public SaleLine {
        if (original == null || original.getType().isAir() || original.getAmount() != 1
                || serial == null || fishId == null || unitCents < 1 || unitCents > 50_000_000L)
            throw new IllegalArgumentException("sale line");
        original = original.clone();
    }

    @Override public ItemStack original() { return original.clone(); }
    public boolean matches(ItemStack current) { return original.equals(current); }
}
