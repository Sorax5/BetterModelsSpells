package fr.phylisium.betterModelsSpells.util;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bone.BoneName;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ModelNames {
    private ModelNames() {}

    public static @Nullable String normalize(@Nullable String name) {
        if (name == null || name.isBlank()) return null;
        return name.trim().toLowerCase(Locale.ROOT);
    }

    public static List<EntityTracker> trackers(Entity entity, @Nullable String model) {
        if (entity == null) return List.of();
        EntityTrackerRegistry registry = BetterModel.registryOrNull(entity.getUniqueId());
        if (registry == null) return List.of();
        String key = normalize(model);
        if (key == null) return new ArrayList<>(registry.trackers());
        EntityTracker tracker = registry.tracker(key);
        return tracker == null ? List.of() : List.of(tracker);
    }

    public static boolean boneMatches(BoneName bone, String wanted) {
        return bone.name().equalsIgnoreCase(wanted) || bone.rawName().equalsIgnoreCase(wanted);
    }

    public static @Nullable RenderedBone bone(EntityTracker tracker, String wanted) {
        return tracker.bone(bone -> boneMatches(bone.name(), wanted));
    }
}
