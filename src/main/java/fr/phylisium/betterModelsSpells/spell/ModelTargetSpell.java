package fr.phylisium.betterModelsSpells.spell;

import com.nisovin.magicspells.spells.TargetedEntitySpell;
import com.nisovin.magicspells.spells.TargetedSpell;
import com.nisovin.magicspells.util.CastResult;
import com.nisovin.magicspells.util.MagicConfig;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.TargetInfo;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;

abstract class ModelTargetSpell extends TargetedSpell implements TargetedEntitySpell {
    ModelTargetSpell(MagicConfig config, String spellName) {
        super(config, spellName);
    }

    static ConfigurationSection section(MagicConfig config, String spellName) {
        return config.getMainConfig().getConfigurationSection("spells." + spellName);
    }

    abstract CastResult castOn(SpellData data, LivingEntity target);

    @Override
    public CastResult cast(SpellData data) {
        TargetInfo<LivingEntity> info = getTargetedEntity(data);
        if (info.noTarget()) {
            if (data.hasCaster() && (validTargetList.canTargetSelf() || targetSelf.get(data))) {
                return castAtEntity(data.target(data.caster()));
            }
            return noTarget(info);
        }
        return castAtEntity(info.spellData());
    }

    @Override
    public CastResult castAtEntity(SpellData data) {
        LivingEntity target = data.target();
        if (target == null && data.hasCaster() && (validTargetList.canTargetSelf() || targetSelf.get(data))) {
            target = data.caster();
            data = data.target(target);
        }
        if (target == null) return noTarget(data);
        return castOn(data, target);
    }

    final CastResult success(SpellData data) {
        playSpellEffects(data);
        return new CastResult(PostCastAction.HANDLE_NORMALLY, data);
    }
}
