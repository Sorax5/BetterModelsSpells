package fr.phylisium.betterModelsSpells.passive;

import fr.phylisium.betterModelsSpells.BetterModelsSpells;

import com.nisovin.magicspells.spells.passive.util.PassiveListener;
import com.nisovin.magicspells.util.Name;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bone.BoneName;
import kr.toxicity.model.api.event.CancellableEvent;
import kr.toxicity.model.api.event.ModelEventListener;
import kr.toxicity.model.api.event.hitbox.HitBoxDamagedEvent;
import kr.toxicity.model.api.event.hitbox.HitBoxEvent;
import kr.toxicity.model.api.event.hitbox.HitBoxInteractAtEvent;
import kr.toxicity.model.api.nms.HitBox;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.tracker.Tracker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public abstract class ModelHitBoxListener<T extends HitBoxEvent & CancellableEvent> extends PassiveListener {
    private final Class<T> eventClass;
    private final Set<String> filters = new HashSet<>();
    private ModelEventListener subscription = ModelEventListener.NONE;

    ModelHitBoxListener(Class<T> eventClass) {
        this.eventClass = eventClass;
    }

    abstract @Nullable PlatformEntity caster(T event);

    @Override
    public void initialize(@NotNull String var) {
        for (String filter : var.replace(" ", "").toLowerCase(Locale.ROOT).split(",")) {
            if (!filter.isEmpty()) filters.add(filter);
        }
        JavaPlugin plugin = JavaPlugin.getPlugin(BetterModelsSpells.class);
        subscription = BetterModel.eventBus().subscribe(plugin::isEnabled, eventClass, this::handle);
    }

    @Override
    public void turnOff() {
        subscription.unregister();
    }

    private void handle(T event) {
        HitBox hitBox = event.getHitBox();
        PlatformEntity casterEntity = caster(event);
        if (casterEntity == null || !isCancelStateOk(event.isCancelled()) || !matches(hitBox)) return;
        if (!(entity(casterEntity.uuid()) instanceof LivingEntity caster) || !canTrigger(caster)) return;

        Entity target = entity(hitBox.source().uuid());
        if (target == null || target.equals(caster)) return;
        boolean casted = target instanceof LivingEntity living
            ? passiveSpell.activate(caster, living)
            : passiveSpell.activate(caster, target.getLocation());
        if (cancelDefaultAction(casted)) event.setCancelled(true);
    }

    private boolean matches(HitBox hitBox) {
        if (filters.isEmpty()) return true;
        String model = hitBox.registry()
            .flatMap(registry -> registry.trackers().stream()
                .filter(tracker -> tracker.bone(bone -> bone == hitBox.positionSource()) != null)
                .findFirst())
            .map(Tracker::name)
            .orElse("")
            .toLowerCase(Locale.ROOT);

        BoneName bone = hitBox.groupName();

        return filters.contains(model)
            || filters.contains(model + ":" + bone.name().toLowerCase(Locale.ROOT))
            || filters.contains(model + ":" + bone.rawName().toLowerCase(Locale.ROOT));
    }

    private static @Nullable Entity entity(UUID uuid) {
        return Bukkit.getEntity(uuid);
    }

    @Name("modelhit")
    public static class Hit extends ModelHitBoxListener<HitBoxDamagedEvent> {
        public Hit() {
            super(HitBoxDamagedEvent.class);
        }

        @Override
        @Nullable PlatformEntity caster(HitBoxDamagedEvent event) {
            return event.getSource().getCausingEntity();
        }
    }

    @Name("modelinteract")
    public static class Interact extends ModelHitBoxListener<HitBoxInteractAtEvent> {
        public Interact() {
            super(HitBoxInteractAtEvent.class);
        }

        @Override
        @Nullable PlatformEntity caster(HitBoxInteractAtEvent event) {
            return event.getWho();
        }
    }
}
