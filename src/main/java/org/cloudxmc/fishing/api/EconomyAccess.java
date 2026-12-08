package org.cloudxmc.fishing.api;

import org.bukkit.entity.Player;
import org.bukkit.Bukkit;

/** 可选依赖隔离，缺Vault时不会解析其实现类。同步API仅在玩家上下文执行。 */
public interface EconomyAccess {
    boolean available();boolean deposit(Player p,double amount);double balance(Player p);
    static EconomyAccess create(){
        if(Bukkit.getPluginManager().isPluginEnabled("Vault"))return new VaultAccess();
        return new EconomyAccess(){public boolean available(){return false;}public boolean deposit(Player p,double amount){return false;}public double balance(Player p){return 0;}};
    }
    final class VaultAccess implements EconomyAccess{
        private net.milkbowl.vault.economy.Economy provider(){var registration=Bukkit.getServicesManager().getRegistration(net.milkbowl.vault.economy.Economy.class);return registration==null?null:registration.getProvider();}
        public boolean available(){return provider()!=null;}
        public boolean deposit(Player p,double amount){var e=provider();return e!=null&&e.depositPlayer(p,amount).transactionSuccess();}
        public double balance(Player p){var e=provider();return e==null?0:e.getBalance(p);}
    }
}
