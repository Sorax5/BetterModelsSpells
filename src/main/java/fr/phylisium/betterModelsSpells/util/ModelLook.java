package fr.phylisium.betterModelsSpells.util;

import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.config.ConfigData;
import com.nisovin.magicspells.util.config.ConfigDataUtil;
import kr.toxicity.model.api.tracker.Tracker;
import kr.toxicity.model.api.tracker.TrackerUpdateAction;
import kr.toxicity.model.api.util.function.BonePredicate;
import org.bukkit.Color;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

public final class ModelLook {
    private final ConfigData<Color> tint;
    private final ConfigData<Color> glowColor;
    private final ConfigData<Boolean> glow;
    private final ConfigData<Boolean> enchant;
    private final ConfigData<Integer> brightness;
    private final List<String> hideBones;

    public ModelLook(ConfigurationSection config) {
        tint = ConfigDataUtil.getColor(config, "tint", null);
        glowColor = ConfigDataUtil.getColor(config, "glow-color", null);
        glow = ConfigDataUtil.getBoolean(config, "glow", false);
        enchant = ConfigDataUtil.getBoolean(config, "enchant", false);
        brightness = ConfigDataUtil.getInteger(config, "brightness", -1);
        hideBones = config.getStringList("hide-bones");
    }

    public void restore(Tracker tracker, SpellData data) {
        if (tint.get(data) != null) tracker.update(TrackerUpdateAction.previousTint());
        if (glow.get(data)) tracker.update(TrackerUpdateAction.glow(false));
        if (enchant.get(data)) tracker.update(TrackerUpdateAction.enchant(false));
        for (String bone : hideBones)
            tracker.update(TrackerUpdateAction.togglePart(true), BonePredicate.name(bone).withChildren());
    }

    public void apply(Tracker tracker, SpellData data) {
        Color tint = this.tint.get(data);
        if (tint != null) tracker.update(TrackerUpdateAction.tint(tint.asRGB()));

        if (glow.get(data)) {
            tracker.update(TrackerUpdateAction.glow(true));
            Color glowColor = this.glowColor.get(data);
            if (glowColor != null) tracker.update(TrackerUpdateAction.glowColor(glowColor.asRGB()));
        }

        int brightness = this.brightness.get(data);
        if (brightness >= 0) tracker.update(TrackerUpdateAction.brightness(brightness, brightness));

        if (enchant.get(data)) tracker.update(TrackerUpdateAction.enchant(true));

        for (String bone : hideBones)
            tracker.update(TrackerUpdateAction.togglePart(false), BonePredicate.name(bone).withChildren());
    }
}
