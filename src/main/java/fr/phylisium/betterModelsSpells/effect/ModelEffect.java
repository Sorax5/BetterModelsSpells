package fr.phylisium.betterModelsSpells.effect;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.spelleffects.SpellEffect;
import com.nisovin.magicspells.spelleffects.effecttypes.EntityEffect;
import com.nisovin.magicspells.spelleffects.trackers.BuffTracker;
import com.nisovin.magicspells.util.Name;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.config.ConfigData;
import com.nisovin.magicspells.util.config.ConfigDataUtil;
import com.nisovin.magicspells.util.Util;
import fr.phylisium.betterModelsSpells.util.LoadChecks;
import fr.phylisium.betterModelsSpells.util.Log;
import fr.phylisium.betterModelsSpells.util.ModelDisguise;
import fr.phylisium.betterModelsSpells.util.ModelLook;
import fr.phylisium.betterModelsSpells.util.ModelNames;
import fr.phylisium.betterModelsSpells.util.TrackerRegistry;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.animation.AnimationProgress;
import kr.toxicity.model.api.data.blueprint.BlueprintAnimation;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.util.FunctionUtil;
import kr.toxicity.model.api.tracker.EntityHideOption;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.ModelRotator;
import kr.toxicity.model.api.tracker.ModelScaler;
import kr.toxicity.model.api.tracker.TrackerModifier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.joml.Vector3f;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

@Name("bettermodel")
public class ModelEffect extends EntityEffect {
    private ConfigData<String> model;
    private ConfigData<String> animation;
    private ConfigData<Float> scale;
    private ConfigData<Float> speed;
    private ConfigData<Boolean> loop;
    private ConfigData<Integer> duration;
    private ConfigData<Boolean> orient;
    private ConfigData<Boolean> orientPitch;
    private ConfigData<Boolean> hideEntity;

    private ConfigData<Boolean> attach;

    private ConfigData<Boolean> follow;
    private Vector followOffset;
    private ModelLook look;

    private ConfigData<String> bone;
    private ConfigData<String> boneModel;

    private ConfigData<Float> scaleFrom;
    private ConfigData<Float> scaleTo;
    private ConfigData<Integer> scaleTime;
    private boolean scaleGrows;

    private ConfigData<String> visibleTo;

    private static final String OWNER = "bettermodel effect";

    @Override
    protected void loadFromConfig(ConfigurationSection config) {
        model = ConfigDataUtil.getString(config, "model", null);
        animation = ConfigDataUtil.getString(config, "animation", null);
        scale = ConfigDataUtil.getFloat(config, "scale", 1);
        speed = ConfigDataUtil.getFloat(config, "speed", 1);
        loop = ConfigDataUtil.getBoolean(config, "loop", false);
        duration = ConfigDataUtil.getInteger(config, "duration", 0);
        orient = ConfigDataUtil.getBoolean(config, "orient", true);
        orientPitch = ConfigDataUtil.getBoolean(config, "orient-pitch", false);
        String hideKey = config.contains("hide-entity") ? "hide-entity"
            : config.contains("hide") ? "hide"
            : config.contains("disguise") ? "disguise"
            : "hide-entity";
        hideEntity = ConfigDataUtil.getBoolean(config, hideKey, false);
        look = new ModelLook(config);
        attach = ConfigDataUtil.getBoolean(config, "attach", true);
        follow = ConfigDataUtil.getBoolean(config, "follow", true);
        followOffset = parseVector(config.getString("offset", null));
        followOffset.setY(followOffset.getY() + config.getDouble("height-offset", 0));
        bone = ConfigDataUtil.getString(config, "bone", null);
        boneModel = ConfigDataUtil.getString(config, "bone-model", null);
        scaleFrom = ConfigDataUtil.getFloat(config, "scale-from", scale);
        scaleTo = ConfigDataUtil.getFloat(config, "scale-to", scale);
        scaleTime = ConfigDataUtil.getInteger(config, "scale-time", 0);
        scaleGrows = config.contains("scale-from") || config.contains("scale-to");
        visibleTo = ConfigDataUtil.getString(config, "visible-to", "all");
        warnIfNeverRemoved(config);
        warnIfInvalidVisibility();
        LoadChecks.check(OWNER, LoadChecks.constant(model), LoadChecks.constant(animation), null, false);
        LoadChecks.check(OWNER, LoadChecks.constant(boneModel), null, LoadChecks.constant(bone), false);
    }

    private void warnIfInvalidVisibility() {
        String mode = LoadChecks.constant(visibleTo);
        if (mode != null && !Set.of("all", "caster", "target").contains(mode.toLowerCase(Locale.ROOT))) {
            Log.warn(OWNER + ": invalid visible-to '" + mode + "', expected all, caster or target (using all).");
        }
    }

    private static final Set<String> SELF_REMOVING_POSITIONS = Set.of("buff", "projectile", "orbit", "cooldown");

    private void warnIfNeverRemoved(ConfigurationSection config) {
        if (SELF_REMOVING_POSITIONS.contains(config.getString("position", "").toLowerCase(Locale.ROOT))) return;
        if (!duration.isConstant() || duration.get(SpellData.NULL) > 0) return;
        boolean looping = loop.isConstant() && loop.get(SpellData.NULL);
        boolean noAnimation = animation.isConstant() && animation.get(SpellData.NULL) == null;
        if (!looping && !noAnimation) return;
        String modelName = model.isConstant() ? model.get(SpellData.NULL) : "?";
        Log.warn("bettermodel effect (model '" + modelName + "'): no 'duration' and "
            + (looping ? "a looping animation" : "no animation")
            + ", so the model is never removed until the next reload. Set 'duration' (ticks) to remove it.");
    }

    private boolean usesBone(SpellData data) {
        return bone.get(data) != null;
    }

    private Location boneLocation(Entity entity, SpellData data, boolean report) {
        Location base = entity.getLocation();
        String boneName = bone.get(data);
        if (boneName == null) return base;
        String modelName = boneModel.get(data);
        for (EntityTracker tracker : ModelNames.trackers(entity, modelName)) {
            RenderedBone found = ModelNames.bone(tracker, boneName);
            if (found != null) {
                Vector3f p = found.worldPosition();
                return base.add(p.x, p.y, p.z);
            }
        }
        if (report) {
            MagicSpells.error("bettermodel effect: bone '" + boneName + "' not found on the entity"
                + (modelName != null ? " (model '" + modelName + "')" : "") + ", using the entity position.");
        }
        return base;
    }

    private Runnable drop(Entity entity, SpellData data) {
        if (!usesBone(data)) return super.playEffectEntity(entity, data);
        return playEffectLocation(applyOffsets(boneLocation(entity, data, true), data), data);
    }

    private boolean growing(SpellData data) {
        return scaleGrows && scaleTime.get(data) > 0;
    }

    private float initialScale(SpellData data) {
        return growing(data) ? scaleFrom.get(data) : scale.get(data);
    }

    private void startGrowth(EntityTracker tracker, SpellData data) {
        if (!growing(data)) return;
        float from = scaleFrom.get(data);
        float to = scaleTo.get(data);
        int time = scaleTime.get(data);

        boolean driven = this.animation.get(data) == null && tracker.animate(growthDriver(), driverModifier());
        int[] ticks = {0};
        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(MagicSpells.getInstance(), () -> {
            if (tracker.isClosed()) {
                task[0].cancel();
                return;
            }
            ticks[0]++;
            float progress = Math.min(1f, ticks[0] / (float) time);
            tracker.scaler(ModelScaler.value(from + (to - from) * progress));
            if (ticks[0] >= time) {
                task[0].cancel();

                if (driven) {
                    Bukkit.getScheduler().runTaskLater(MagicSpells.getInstance(), () -> {
                        if (!tracker.isClosed()) tracker.stopAnimation(GROWTH_DRIVER);
                    }, 2L);
                }
            }
        }, 1L, 1L);
    }

    private static final String GROWTH_DRIVER = "bms_scale_driver";
    private static BlueprintAnimation growthDriver;

    private static synchronized BlueprintAnimation growthDriver() {
        if (growthDriver == null) {
            growthDriver = new BlueprintAnimation(GROWTH_DRIVER, AnimationIterator.Type.LOOP, 0.05f, false,
                Map.of(), null, AnimationProgress.emptyStorage(0.05f));
        }
        return growthDriver;
    }

    private static AnimationModifier driverModifier() {
        return AnimationModifier.builder().type(AnimationIterator.Type.LOOP).build();
    }

    private void applyVisibility(EntityTracker tracker, SpellData data) {
        String mode = visibleTo.get(data);
        Entity viewer = mode == null ? null : switch (mode.toLowerCase(Locale.ROOT)) {
            case "caster" -> data.caster();
            case "target" -> data.target();
            default -> null;
        };
        if (viewer == null) return;
        UUID uuid = viewer.getUniqueId();
        tracker.spawnCondition(player -> player.uuid().equals(uuid));
    }

    private boolean removeOnAnimationEnd(SpellData data) {
        return duration.get(data) <= 0 && !loop.get(data) && animation.get(data) != null;
    }

    private static Vector parseVector(String raw) {
        if (raw == null) return new Vector();
        String[] p = raw.split(",");
        if (p.length != 3) {
            MagicSpells.error("bettermodel effect: invalid offset '" + raw + "', expected x,y,z.");
            return new Vector();
        }
        try {
            return new Vector(Double.parseDouble(p[0].trim()), Double.parseDouble(p[1].trim()), Double.parseDouble(p[2].trim()));
        } catch (NumberFormatException e) {
            MagicSpells.error("bettermodel effect: invalid offset '" + raw + "', expected x,y,z.");
            return new Vector();
        }
    }

    @Override
    protected Runnable playEffectEntity(Entity entity, SpellData data) {
        if (!follow.get(data)) return drop(entity, data);

        if (entity instanceof LivingEntity living && (!attach.get(data) || usesBone(data))) {
            int duration = this.duration.get(data);
            Entity base = follow(living, data, removeOnAnimationEnd(data));
            if (base == null) return null;
            Runnable cleanup = () -> remove(base);
            if (duration > 0) MagicSpells.scheduleDelayedTask(cleanup, duration);
            return cleanup;
        }
        if (entity instanceof LivingEntity living) {
            int duration = this.duration.get(data);

            AtomicBoolean closed = new AtomicBoolean(false);
            EntityTracker[] trackerHolder = new EntityTracker[1];

            Runnable cleanup = () -> {
                if (closed.compareAndSet(false, true)) TrackerRegistry.close(trackerHolder[0]);
            };

            EntityTracker tracker = attach(living, data, removeOnAnimationEnd(data), cleanup);
            if (tracker == null) return null;
            trackerHolder[0] = tracker;

            if (duration > 0) {
                MagicSpells.scheduleDelayedTask(cleanup, duration);
            }
            return cleanup;
        }
        return drop(entity, data);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected Runnable playEffectEntity(Entity entity) {
        return playEffectEntity(entity, SpellData.NULL);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BuffTracker playEffectWhileActiveOnEntity(Entity entity, SpellEffectActiveChecker checker) {
        return playEffectWhileActiveOnEntity(entity, checker, SpellData.NULL);
    }

    @Override
    public BuffTracker playEffectWhileActiveOnEntity(Entity entity, SpellEffectActiveChecker checker, SpellData data) {
        if (entity instanceof LivingEntity living && (!attach.get(data) || usesBone(data))) {
            int duration = this.duration.get(data);
            Entity base = follow(living, data, removeOnAnimationEnd(data));
            if (base == null) return null;
            FollowBuffTracker buffTracker = new FollowBuffTracker(living, checker, this, data, base);
            if (duration > 0) MagicSpells.scheduleDelayedTask(buffTracker::stop, duration);
            return buffTracker;
        }
        if (entity instanceof LivingEntity living) {
            int duration = this.duration.get(data);

            ModelBuffTracker[] trackerRef = new ModelBuffTracker[1];
            EntityTracker tracker = attach(living, data, removeOnAnimationEnd(data), () -> {
                if (trackerRef[0] != null) trackerRef[0].stop();
            });
            if (tracker == null) return null;

            ModelBuffTracker buffTracker = new ModelBuffTracker(living, checker, this, data, tracker);
            trackerRef[0] = buffTracker;

            if (duration > 0) {
                MagicSpells.scheduleDelayedTask(buffTracker::stop, duration);
            }
            return buffTracker;
        }
        return super.playEffectWhileActiveOnEntity(entity, checker, data);
    }

    @Override
    protected Entity playEntityEffectLocation(Location location, SpellData data) {
        return spawn(location, data, false);
    }

    @Override
    public Runnable playEffectLocation(Location location, SpellData data) {
        int duration = this.duration.get(data);
        Entity entity = spawn(location, data, removeOnAnimationEnd(data));
        if (entity == null) return null;

        entities.add(entity);
        if (duration > 0) MagicSpells.scheduleDelayedTask(() -> remove(entity), duration);
        return null;
    }

    @Override
    public void turnOff() {
        super.turnOff();
        TrackerRegistry.closeAll();
    }

    private EntityTracker attach(LivingEntity target, SpellData data, boolean removeOnAnimationEnd, Runnable onEnd) {
        if (target == null || !target.isValid()) return null;

        String modelName = model.get(data);
        ModelRenderer renderer = modelName == null ? null : BetterModel.modelOrNull(modelName);
        if (renderer == null) {
            MagicSpells.error("bettermodel effect: unknown model '" + modelName + "'.");
            return null;
        }

        boolean hide = hideEntity.get(data);
        EntityHideOption hideOpt = hide ? EntityHideOption.DEFAULT : EntityHideOption.FALSE;

        float scale = initialScale(data);
        EntityTracker tracker = renderer.getOrCreate(ModelDisguise.adapt(target), TrackerModifier.DEFAULT, t -> {
            t.hideOption(hideOpt);
            if (scale != 1) t.scaler(ModelScaler.value(scale));
            applyOffset(t, data);
            applyVisibility(t, data);
        });
        TrackerRegistry.track(tracker);
        tracker.hideOption(hideOpt);
        if (scale != 1) tracker.scaler(ModelScaler.value(scale));
        startGrowth(tracker, data);
        look.apply(tracker, data);
        applyOrientation(tracker, data);
        applyOffset(tracker, data);

        String animation = this.animation.get(data);
        if (animation != null) {
            AnimationModifier modifier = animationModifier(data);

            boolean played = (removeOnAnimationEnd && onEnd != null)
                ? tracker.animate(animation, modifier, () -> Bukkit.getScheduler().runTask(MagicSpells.getInstance(), onEnd))
                : tracker.animate(animation, modifier);
            if (!played) MagicSpells.error("bettermodel effect: model '" + modelName + "' has no animation '" + animation + "'.");
        }
        return tracker;
    }

    private void applyOffset(EntityTracker tracker, SpellData data) {
        Vector relative = getRelativeOffset().get(data).clone();
        relative.setZ(relative.getZ() + getZOffset().get(data));
        double forward = getForwardOffset().get(data);
        if (followOffset.lengthSquared() == 0 && relative.isZero() && forward == 0) return;

        BaseEntity source = tracker.sourceEntity();
        Vector3f offset = new Vector3f((float) followOffset.getX(), (float) followOffset.getY(), (float) followOffset.getZ());
        Vector3f cache = new Vector3f();
        Supplier<Vector3f> position = FunctionUtil.throttleTick(() -> {
            Vector3f result = source.passengerPosition(cache).mul(-1).add(offset);
            if (!relative.isZero()) {
                Vector turned = Util.rotateVector(relative.clone(), source.yaw(), source.pitch());
                result.add((float) turned.getX(), (float) turned.getY(), (float) turned.getZ());
            }
            if (forward != 0) {
                Vector ahead = Util.getDirection(source.yaw(), 0).multiply(forward);
                result.add((float) ahead.getX(), (float) ahead.getY(), (float) ahead.getZ());
            }
            return result;
        });
        tracker.bones().forEach(bone -> bone.defaultPosition(position));
    }

    private Location followLocation(LivingEntity living, SpellData data, boolean report) {
        return applyOffsets(boneLocation(living, data, report), data);
    }

    private Entity follow(LivingEntity living, SpellData data, boolean removeOnAnimationEnd) {
        if (living == null || !living.isValid()) return null;
        Entity base = spawn(followLocation(living, data, true), data, removeOnAnimationEnd);
        if (base == null) return null;
        if (base instanceof ItemDisplay display) display.setTeleportDuration(1);
        entities.add(base);

        BukkitTask[] task = new BukkitTask[1];
        task[0] = Bukkit.getScheduler().runTaskTimer(MagicSpells.getInstance(), () -> {
            if (!base.isValid()) {
                task[0].cancel();
                return;
            }
            if (!living.isValid()) {
                task[0].cancel();
                remove(base);
                return;
            }
            base.teleport(followLocation(living, data, false));
        }, 1L, 1L);
        return base;
    }

    private Entity spawn(Location location, SpellData data, boolean removeOnAnimationEnd) {
        String modelName = model.get(data);
        ModelRenderer renderer = modelName == null ? null : BetterModel.modelOrNull(modelName);
        if (renderer == null) {
            MagicSpells.error("bettermodel effect: unknown model '" + modelName + "'.");
            return null;
        }

        ItemDisplay base = location.getWorld().spawn(location, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.addScoreboardTag(ENTITY_TAG);
        });

        float scale = initialScale(data);
        EntityTracker tracker = renderer.create(BukkitAdapter.adapt(base), TrackerModifier.DEFAULT, t -> {
            if (scale != 1) t.scaler(ModelScaler.value(scale));
            applyVisibility(t, data);
        });
        TrackerRegistry.track(tracker);
        startGrowth(tracker, data);
        look.apply(tracker, data);
        applyOrientation(tracker, data);

        String animation = this.animation.get(data);
        if (animation == null) return base;

        AnimationModifier modifier = animationModifier(data);

        boolean played = removeOnAnimationEnd
            ? tracker.animate(animation, modifier, () -> Bukkit.getScheduler().runTask(MagicSpells.getInstance(), () -> remove(base)))
            : tracker.animate(animation, modifier);
        if (!played) MagicSpells.error("bettermodel effect: model '" + modelName + "' has no animation '" + animation + "'.");
        return base;
    }

    private void applyOrientation(EntityTracker tracker, SpellData data) {
        if (!orient.get(data)) tracker.rotator(ModelRotator.EMPTY);
        else if (orientPitch.get(data)) tracker.rotator(ModelRotator.DEFAULT);
    }

    private AnimationModifier animationModifier(SpellData data) {
        return AnimationModifier.builder()
            .type(loop.get(data) ? AnimationIterator.Type.LOOP : AnimationIterator.Type.PLAY_ONCE)
            .speed(speed.get(data))
            .build();
    }

    private static void remove(Entity entity) {
        entities.remove(entity);
        entity.remove();
    }

    private static class FollowBuffTracker extends BuffTracker {
        private final Entity base;
        private final AtomicBoolean stopped = new AtomicBoolean(false);

        public FollowBuffTracker(Entity entity, SpellEffectActiveChecker checker, SpellEffect effect, SpellData data, Entity base) {
            super(entity, checker, effect, data);
            this.base = base;
        }

        @Override
        public void run() {
            if (checker != null && entity != null && !checker.isActive(entity)) {
                stop();
                return;
            }

            if (!base.isValid()) stop();
        }

        @Override
        public void stop() {
            if (stopped.compareAndSet(false, true)) {
                super.stop();
                remove(base);
            }
        }
    }

    private static class ModelBuffTracker extends BuffTracker {
        private final EntityTracker tracker;
        private final AtomicBoolean stopped = new AtomicBoolean(false);

        public ModelBuffTracker(Entity entity, SpellEffectActiveChecker checker, SpellEffect effect, SpellData data, EntityTracker tracker) {
            super(entity, checker, effect, data);
            this.tracker = tracker;
        }

        @Override
        public void run() {
            if (checker != null && entity != null && !checker.isActive(entity)) {
                stop();
                return;
            }
            if (entity != null && !entity.isValid() && !(entity instanceof Player)) {
                stop();
                return;
            }
        }

        @Override
        public void stop() {
            if (stopped.compareAndSet(false, true)) {
                super.stop();
                TrackerRegistry.close(tracker);
            }
        }
    }
}
