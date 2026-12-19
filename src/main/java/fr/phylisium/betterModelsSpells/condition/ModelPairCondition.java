package fr.phylisium.betterModelsSpells.condition;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.castmodifiers.Condition;
import fr.phylisium.betterModelsSpells.util.LoadChecks;
import fr.phylisium.betterModelsSpells.util.ModelNames;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

import java.util.List;

abstract class ModelPairCondition extends Condition {
    String model;
    String name;

    abstract String conditionName();

    abstract boolean matches(EntityTracker tracker, String name);

    abstract void queueLoadCheck(String owner);

    @Override
    public boolean initialize(@NotNull String var) {
        int split = var.indexOf(':');
        String parsedModel = split < 0 ? null : ModelNames.normalize(var.substring(0, split));
        String parsedName = split < 0 ? null : ModelNames.normalize(var.substring(split + 1));
        if (parsedModel == null || parsedName == null) {
            MagicSpells.error(conditionName() + ": expected <model>:<name>, got '" + var + "'.");
            return false;
        }
        model = parsedModel;
        name = parsedName;
        queueLoadCheck("Condition '" + conditionName() + "'");
        return true;
    }

    @Override
    public boolean check(LivingEntity caster) {
        return test(caster);
    }

    @Override
    public boolean check(LivingEntity caster, LivingEntity target) {
        return test(target);
    }

    @Override
    public boolean check(LivingEntity caster, Location location) {
        return false;
    }

    private boolean test(LivingEntity entity) {
        List<EntityTracker> trackers = ModelNames.trackers(entity, model);
        return trackers.stream().anyMatch(tracker -> matches(tracker, name));
    }

    static void check(String owner, String model, String animation, String bone) {
        LoadChecks.check(owner, model, animation, bone, false);
    }
}
