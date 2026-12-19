package fr.phylisium.betterModelsSpells.spell;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.util.CastResult;
import com.nisovin.magicspells.util.MagicConfig;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.config.ConfigData;
import com.nisovin.magicspells.util.config.ConfigDataUtil;
import fr.phylisium.betterModelsSpells.util.LoadChecks;
import fr.phylisium.betterModelsSpells.util.ModelNames;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;

import java.util.List;

public class ModelAnimateSpell extends ModelTargetSpell {
    private final ConfigData<String> animation;
    private final ConfigData<String> model;
    private final ConfigData<Float> speed;
    private final ConfigData<Boolean> loop;
    private final ConfigData<Boolean> stop;

    public ModelAnimateSpell(MagicConfig config, String spellName) {
        super(config, spellName);

        ConfigurationSection section = section(config, spellName);
        animation = ConfigDataUtil.getString(section, "animation", null);
        model = ConfigDataUtil.getString(section, "model", null);
        speed = ConfigDataUtil.getFloat(section, "speed", 1);
        loop = ConfigDataUtil.getBoolean(section, "loop", false);
        stop = ConfigDataUtil.getBoolean(section, "stop", false);

        String owner = "ModelAnimateSpell '" + spellName + "'";
        if (animation.isConstant() && animation.get(SpellData.NULL) == null) MagicSpells.error(owner + ": no 'animation' set.");
        LoadChecks.check(owner, LoadChecks.constant(model), LoadChecks.constant(animation), null, false);
    }

    @Override
    CastResult castOn(SpellData data, LivingEntity target) {
        String animationName = animation.get(data);
        if (animationName == null) {
            MagicSpells.error("ModelAnimateSpell '" + internalName + "': no 'animation' set.");
            return noTarget(data);
        }

        List<EntityTracker> trackers = ModelNames.trackers(target, model.get(data));
        AnimationModifier modifier = AnimationModifier.builder()
            .type(loop.get(data) ? AnimationIterator.Type.LOOP : AnimationIterator.Type.PLAY_ONCE)
            .speed(speed.get(data))
            .build();
        boolean stopping = stop.get(data);

        boolean done = false;
        for (EntityTracker tracker : trackers) {
            done |= stopping ? tracker.stopAnimation(animationName) : tracker.animate(animationName, modifier);
        }
        return done ? success(data) : noTarget(data);
    }
}
