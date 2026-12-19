package fr.phylisium.betterModelsSpells.effect;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.spelleffects.SpellEffect;
import com.nisovin.magicspells.util.Name;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.config.ConfigData;
import com.nisovin.magicspells.util.config.ConfigDataUtil;
import fr.phylisium.betterModelsSpells.util.LoadChecks;
import fr.phylisium.betterModelsSpells.util.TrackerRegistry;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

@Name("playeranimation")
public class PlayerAnimationEffect extends SpellEffect {
    private ConfigData<String> model;
    private ConfigData<String> animation;
    private ConfigData<Float> speed;

    @Override
    protected void loadFromConfig(ConfigurationSection config) {
        model = ConfigDataUtil.getString(config, "model", "steve");
        animation = ConfigDataUtil.getString(config, "animation", null);
        speed = ConfigDataUtil.getFloat(config, "speed", 1);
        LoadChecks.check("playeranimation effect", LoadChecks.constant(model), LoadChecks.constant(animation), null, true);
    }

    @Override
    protected Runnable playEffectEntity(Entity entity, SpellData data) {
        if (!(entity instanceof Player player)) return null;

        String modelName = model.get(data);
        ModelRenderer renderer = BetterModel.limbOrNull(modelName);
        if (renderer == null) {
            MagicSpells.error("playeranimation effect: unknown player model '" + modelName + "' (plugins/BetterModel/players, module.player-animation).");
            return null;
        }

        String animation = this.animation.get(data);
        AnimationModifier modifier = AnimationModifier.builder()
            .type(AnimationIterator.Type.PLAY_ONCE)
            .speed(speed.get(data))
            .build();

        EntityTracker tracker = renderer.getOrCreate(BukkitAdapter.adapt(player));
        TrackerRegistry.track(tracker);

        Runnable onEnd = () -> Bukkit.getScheduler().runTask(MagicSpells.getInstance(), () -> TrackerRegistry.close(tracker));
        if (animation == null || !tracker.animate(animation, modifier, onEnd)) {
            MagicSpells.error("playeranimation effect: player model '" + modelName + "' has no animation '" + animation + "'.");
            TrackerRegistry.close(tracker);
        }
        return null;
    }
}
