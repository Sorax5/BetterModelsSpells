package fr.phylisium.betterModelsSpells.spell;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.spells.TargetedEntitySpell;
import com.nisovin.magicspells.spells.TargetedSpell;
import com.nisovin.magicspells.util.CastResult;
import com.nisovin.magicspells.util.MagicConfig;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.TargetInfo;
import com.nisovin.magicspells.util.config.ConfigData;
import fr.phylisium.betterModelsSpells.util.ModelDisguise;
import kr.toxicity.model.api.BetterModel;
import fr.phylisium.betterModelsSpells.util.TrackerRegistry;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.nms.HitBox;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.entity.LivingEntity;

public class ModelSpell extends TargetedSpell implements TargetedEntitySpell {
    private final ConfigData<Integer> duration;
    private final ConfigData<Boolean> remove;
    private final ConfigData<Boolean> mount;
    private final ModelDisguise disguise;

    public ModelSpell(MagicConfig config, String spellName) {
        super(config, spellName);

        duration = getConfigDataInt("duration", 0);
        remove = getConfigDataBoolean("remove", false);
        mount = getConfigDataBoolean("mount", false);
        disguise = new ModelDisguise(config.getMainConfig().getConfigurationSection("spells." + spellName));
        disguise.checkAtLoad("ModelSpell '" + spellName + "'");
    }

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

        String owner = "ModelSpell '" + internalName + "'";
        if (remove.get(data)) {
            String modelName = disguise.model(data, owner);
            EntityTrackerRegistry registry = BetterModel.registryOrNull(target.getUniqueId());
            if (modelName == null || registry == null || !registry.remove(modelName)) return noTarget(data);
            return success(data);
        }

        if (mount.get(data)) return mount(data, disguise.model(data, owner));

        EntityTracker tracker = disguise.apply(target, data, owner);
        if (tracker == null) return noTarget(data);

        int duration = this.duration.get(data);
        if (duration > 0) MagicSpells.scheduleDelayedTask(() -> TrackerRegistry.close(tracker), duration);

        return success(data);
    }

    private CastResult mount(SpellData data, String modelName) {
        LivingEntity target = data.target();
        if (target == null || modelName == null) return noTarget(data);
        EntityTrackerRegistry registry = BetterModel.registryOrNull(target.getUniqueId());
        EntityTracker tracker = registry == null ? null : registry.tracker(modelName);
        RenderedBone seat = tracker == null ? null
            : tracker.bone(bone -> bone.getHitBox() != null && bone.getHitBox().mountController().canMount());
        if (seat == null || !data.hasCaster() || data.caster().equals(target)) return noTarget(data);

        PlatformEntity rider = ModelDisguise.adapt(data.caster());
        seat.getHitBox().mount(rider);

        int duration = this.duration.get(data);
        if (duration > 0) {
            HitBox hitBox = seat.getHitBox();
            MagicSpells.scheduleDelayedTask(() -> {
                hitBox.dismount(rider);
                if (!tracker.isClosed()) tracker.close();
            }, duration);
        }
        return success(data);
    }

    private CastResult success(SpellData data) {
        playSpellEffects(data);
        return new CastResult(PostCastAction.HANDLE_NORMALLY, data);
    }
}
