package fr.phylisium.betterModelsSpells.condition;

import com.nisovin.magicspells.castmodifiers.Condition;
import com.nisovin.magicspells.util.Name;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

@Name("hasmodel")
public class HasModelCondition extends Condition {
    private String model;

    @Override
    public boolean initialize(@NotNull String var) {
        model = var.isBlank() ? null : var.trim().toLowerCase(Locale.ROOT);
        return true;
    }

    @Override
    public boolean check(LivingEntity caster) {
        return hasModel(caster);
    }

    @Override
    public boolean check(LivingEntity caster, LivingEntity target) {
        return hasModel(target);
    }

    @Override
    public boolean check(LivingEntity caster, Location location) {
        return false;
    }

    private boolean hasModel(LivingEntity entity) {
        EntityTrackerRegistry registry = BetterModel.registryOrNull(entity.getUniqueId());
        if (registry == null) return false;
        return model == null ? !registry.trackers().isEmpty() : registry.tracker(model) != null;
    }
}
