package org.cloudxmc.fishing.text;

import org.cloudxmc.fishing.config.FishingSettings;

public final class RodNames {
    private RodNames(){}
    public static String display(FishingSettings.Rod rod,Messages messages){return messages.raw("rods.tiers."+rod.tier())+messages.raw("rods.types."+rod.type());}
}
