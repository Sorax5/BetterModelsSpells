package fr.phylisium.betterModelsSpells.util;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.config.ConfigData;
import com.nisovin.magicspells.util.config.ConfigDataUtil;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.tracker.EntityHideOption;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.TrackerModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

public final class ModelDisguise {
    private final ConfigData<String> model;
    private final ConfigData<String> animation;
    private final ConfigData<Float> speed;
    private final ConfigData<Boolean> loop;
    private final ConfigData<Boolean> disguise;
    private final ConfigData<Boolean> hide;
    private final ModelLook look;

    public ModelDisguise(ConfigurationSection config) {
        model = ConfigDataUtil.getString(config, "model", null);
        animation = ConfigDataUtil.getString(config, "animation", null);
        speed = ConfigDataUtil.getFloat(config, "speed", 1);
        loop = ConfigDataUtil.getBoolean(config, "loop", false);
        disguise = ConfigDataUtil.getBoolean(config, "disguise", true);
        hide = ConfigDataUtil.getBoolean(config, "hide", true);
        look = new ModelLook(config);
    }

    public void checkAtLoad(String owner) {
        LoadChecks.check(owner, LoadChecks.constant(model), LoadChecks.constant(animation), null, false);
    }

    public @Nullable String model(SpellData data, String owner) {
        String modelName = model.get(data);
        if (modelName == null) MagicSpells.error(owner + ": no 'model' set.");
        return modelName;
    }

    public @Nullable EntityTracker apply(LivingEntity target, SpellData data, String owner) {
        String modelName = model(data, owner);
        if (modelName == null) return null;
        ModelRenderer renderer = BetterModel.modelOrNull(modelName);
        if (renderer == null) {
            MagicSpells.error(owner + ": unknown model '" + modelName + "'.");
            return null;
        }

        boolean hideEntity = disguise.get(data) && hide.get(data);
        EntityTracker tracker = renderer.getOrCreate(adapt(target), TrackerModifier.DEFAULT, t -> {
            if (!hideEntity) t.hideOption(EntityHideOption.FALSE);
        });
        TrackerRegistry.track(tracker);
        if (!hideEntity) tracker.hideOption(EntityHideOption.FALSE);
        look.apply(tracker, data);

        String animation = this.animation.get(data);
        if (animation == null) return tracker;
        AnimationModifier modifier = AnimationModifier.builder()
            .type(loop.get(data) ? AnimationIterator.Type.LOOP : AnimationIterator.Type.PLAY_ONCE)
            .speed(speed.get(data))
            .build();
        if (!tracker.animate(animation, modifier)) {
            MagicSpells.error(owner + ": model '" + modelName + "' has no animation '" + animation + "'.");
            TrackerRegistry.close(tracker);
            return null;
        }
        return tracker;
    }

    public static PlatformEntity adapt(LivingEntity entity) {
        if (entity instanceof Player player) {
            return BukkitAdapter.adapt(player);
        }
        return BukkitAdapter.adapt(entity);
    }
}
