package fr.phylisium.betterModelsSpells.spell;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.util.CastResult;
import com.nisovin.magicspells.util.MagicConfig;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.config.ConfigData;
import com.nisovin.magicspells.util.config.ConfigDataUtil;
import fr.phylisium.betterModelsSpells.util.LoadChecks;
import fr.phylisium.betterModelsSpells.util.ModelLook;
import fr.phylisium.betterModelsSpells.util.ModelNames;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;

import java.util.List;

public class ModelLookSpell extends ModelTargetSpell {
    private final ConfigData<String> model;
    private final ConfigData<Integer> duration;
    private final ModelLook look;

    public ModelLookSpell(MagicConfig config, String spellName) {
        super(config, spellName);

        ConfigurationSection section = section(config, spellName);
        model = ConfigDataUtil.getString(section, "model", null);
        duration = ConfigDataUtil.getInteger(section, "duration", 0);
        look = new ModelLook(section);

        LoadChecks.check("ModelLookSpell '" + spellName + "'", LoadChecks.constant(model), null, null, false);
    }

    @Override
    CastResult castOn(SpellData data, LivingEntity target) {
        List<EntityTracker> trackers = ModelNames.trackers(target, model.get(data));
        if (trackers.isEmpty()) return noTarget(data);

        for (EntityTracker tracker : trackers) look.apply(tracker, data);

        int ticks = duration.get(data);
        if (ticks > 0) {
            MagicSpells.scheduleDelayedTask(() -> {
                for (EntityTracker tracker : trackers) {
                    if (!tracker.isClosed()) look.restore(tracker, data);
                }
            }, ticks);
        }
        return success(data);
    }
}
