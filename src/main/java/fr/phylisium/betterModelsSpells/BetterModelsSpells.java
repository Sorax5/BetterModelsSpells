package fr.phylisium.betterModelsSpells;

import com.nisovin.magicspells.events.ConditionsLoadingEvent;
import com.nisovin.magicspells.events.PassiveListenersLoadingEvent;
import com.nisovin.magicspells.events.SpellEffectsLoadingEvent;
import fr.phylisium.betterModelsSpells.command.BmsCommand;
import fr.phylisium.betterModelsSpells.condition.HasBoneCondition;
import fr.phylisium.betterModelsSpells.condition.HasModelCondition;
import fr.phylisium.betterModelsSpells.condition.ModelAnimationCondition;
import fr.phylisium.betterModelsSpells.effect.ModelEffect;
import fr.phylisium.betterModelsSpells.effect.PlayerAnimationEffect;
import fr.phylisium.betterModelsSpells.passive.ModelHitBoxListener;
import fr.phylisium.betterModelsSpells.util.LoadChecks;
import fr.phylisium.betterModelsSpells.util.TrackerRegistry;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;

public final class BetterModelsSpells extends JavaPlugin implements Listener {
    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().addPermission(new Permission(BmsCommand.PERMISSION, "Use /bms", PermissionDefault.OP));
        registerCommands();
    }

    void registerCommands() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar().register(BmsCommand.node(), "BetterModelsSpells admin command"));
    }

    @Override
    public void onDisable() {
        TrackerRegistry.closeAll();
        LoadChecks.reset();
    }

    @EventHandler
    public void onSpellEffectsLoad(SpellEffectsLoadingEvent event) {
        event.getSpellEffectManager().addSpellEffect(ModelEffect.class);
        event.getSpellEffectManager().addSpellEffect(PlayerAnimationEffect.class);
    }

    @EventHandler
    public void onConditionsLoad(ConditionsLoadingEvent event) {
        event.getConditionManager().addCondition(HasModelCondition.class);
        event.getConditionManager().addCondition(ModelAnimationCondition.class);
        event.getConditionManager().addCondition(HasBoneCondition.class);
    }

    @EventHandler
    public void onPassiveListenersLoad(PassiveListenersLoadingEvent event) {
        event.getPassiveManager().addListener(ModelHitBoxListener.Hit.class);
        event.getPassiveManager().addListener(ModelHitBoxListener.Interact.class);
    }
}
