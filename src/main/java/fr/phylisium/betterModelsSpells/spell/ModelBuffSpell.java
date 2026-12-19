package fr.phylisium.betterModelsSpells.spell;

import com.nisovin.magicspells.spells.BuffSpell;
import com.nisovin.magicspells.util.MagicConfig;
import com.nisovin.magicspells.util.SpellData;
import fr.phylisium.betterModelsSpells.util.ModelDisguise;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.entity.LivingEntity;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ModelBuffSpell extends BuffSpell {
    private final Map<UUID, EntityTracker> trackers = new HashMap<>();
    private final ModelDisguise disguise;

    public ModelBuffSpell(MagicConfig config, String spellName) {
        super(config, spellName);

        disguise = new ModelDisguise(config.getMainConfig().getConfigurationSection("spells." + spellName));
        disguise.checkAtLoad("ModelBuffSpell '" + spellName + "'");
    }

    @Override
    public boolean castBuff(SpellData data) {
        LivingEntity target = data.target();
        if (target == null) return false;
        EntityTracker tracker = disguise.apply(target, data, "ModelBuffSpell '" + internalName + "'");
        if (tracker == null) return false;
        trackers.put(target.getUniqueId(), tracker);
        return true;
    }

    @Override
    public boolean isActive(LivingEntity entity) {
        return trackers.containsKey(entity.getUniqueId());
    }

    @Override
    protected void turnOffBuff(LivingEntity entity) {
        EntityTracker tracker = trackers.remove(entity.getUniqueId());
        if (tracker != null) tracker.close();
    }

    @Override
    protected Collection<UUID> getActiveEntities() {
        return trackers.keySet();
    }
}
