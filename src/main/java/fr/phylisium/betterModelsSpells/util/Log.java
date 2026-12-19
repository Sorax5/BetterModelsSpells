package fr.phylisium.betterModelsSpells.util;

import com.nisovin.magicspells.MagicSpells;
import fr.phylisium.betterModelsSpells.BetterModelsSpells;
import org.bukkit.plugin.java.JavaPlugin;

public final class Log {
    private Log() {}

    public static void warn(String message) {
        try {
            JavaPlugin.getPlugin(BetterModelsSpells.class).getLogger().warning(message);
        } catch (RuntimeException | LinkageError e) {
            MagicSpells.error(message);
        }
    }
}
