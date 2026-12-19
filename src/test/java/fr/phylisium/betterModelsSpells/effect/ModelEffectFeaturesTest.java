package fr.phylisium.betterModelsSpells.effect;

import com.nisovin.magicspells.spelleffects.trackers.BuffTracker;
import com.nisovin.magicspells.util.SpellData;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import kr.toxicity.model.api.bone.BoneName;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.platform.PlatformPlayer;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import kr.toxicity.model.api.tracker.ModelScaler;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.joml.Vector3f;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelEffectFeaturesTest extends EffectTestBase {
    private static final double EPS = 1e-4;

    private LivingEntity living() {
        return Entities.living(world, 10, 64, 10);
    }

    private LivingEntity withHeadBone(String registeredModel) {
        LivingEntity entity = living();
        RenderedBone head = mock(RenderedBone.class);
        BoneName headName = BoneName.of("h_head");
        when(head.name()).thenReturn(headName);
        when(head.worldPosition()).thenReturn(new Vector3f(1, 2, 3));
        EntityTracker worn = mock(EntityTracker.class);
        when(worn.bone(any(Predicate.class))).thenAnswer(inv -> inv.<Predicate<RenderedBone>>getArgument(0).test(head) ? head : null);
        EntityTrackerRegistry registry = mock(EntityTrackerRegistry.class);
        when(registry.trackers()).thenReturn(List.of(worn));
        when(registry.tracker(registeredModel)).thenReturn(worn);
        env.registry(entity, registry);
        return entity;
    }

    @Nested
    class Bone {
        @Test
        void followDisplay_spawnsAtTheBonePosition_andKeepsTrackingIt() {
            load("bone: h_head");
            effect.playEffectEntity(withHeadBone("golem"), NO_DATA);

            Location at = world.spawnLocations.get(0);
            assertEquals(11, at.getX(), EPS);
            assertEquals(66, at.getY(), EPS);
            assertEquals(13, at.getZ(), EPS);
            assertEquals(1, env.timers.size(), "bone forces the display route even with attach: true");
            model.verifyGetOrCreate(never());

            env.timers.get(0).task().run();
            ArgumentCaptor<Location> to = ArgumentCaptor.forClass(Location.class);
            verify(world.onlyDisplay()).teleport(to.capture());
            assertEquals(66, to.getValue().getY(), EPS);
            assertTrue(env.errors.isEmpty());
        }

        @Test
        void boneName_matchesWithOrWithoutPrefix_andIgnoringCase() {
            load("bone: HEAD");
            effect.playEffectEntity(withHeadBone("golem"), NO_DATA);

            assertEquals(66, world.spawnLocations.get(0).getY(), EPS);
            assertTrue(env.errors.isEmpty());
        }

        @Test
        void followFalse_dropsOnceAtTheBonePositionAtCastTime() {
            load("bone: h_head\nfollow: false");
            effect.playEffectEntity(withHeadBone("golem"), NO_DATA);

            Location at = world.spawnLocations.get(0);
            assertEquals(11, at.getX(), EPS);
            assertEquals(66, at.getY(), EPS);
            assertEquals(13, at.getZ(), EPS);
            assertTrue(env.timers.isEmpty());
        }

        @Test
        void otherOffsetsStillApplyOnTopOfTheBone() {
            load("bone: h_head\nheight-offset: 1\nfollow: false");
            effect.playEffectEntity(withHeadBone("golem"), NO_DATA);

            assertEquals(67, world.spawnLocations.get(0).getY(), EPS);
        }

        @Test
        void boneModel_restrictsWhichModelIsSearched() {
            load("model: foo\nbone: h_head\nbone-model: golem");
            effect.playEffectEntity(withHeadBone("golem"), NO_DATA);

            assertEquals(66, world.spawnLocations.get(0).getY(), EPS);
            assertTrue(env.errors.isEmpty());
        }

        @Test
        void boneModel_notWorn_fallsBackToTheEntityPosition_withOneError() {
            load("model: foo\nbone: h_head\nbone-model: golem");
            effect.playEffectEntity(withHeadBone("wolf"), NO_DATA);

            Location at = world.spawnLocations.get(0);
            assertEquals(10, at.getX(), EPS);
            assertEquals(64, at.getY(), EPS);
            assertEquals(List.of("bettermodel effect: bone 'h_head' not found on the entity (model 'golem'), using the entity position."), env.errors);
        }

        @Test
        void unknownBone_fallsBackToTheEntityPosition_withOneError_notRepeatedEveryTick() {
            load("bone: tail");
            effect.playEffectEntity(withHeadBone("golem"), NO_DATA);

            assertEquals(64, world.spawnLocations.get(0).getY(), EPS);
            assertEquals(List.of("bettermodel effect: bone 'tail' not found on the entity, using the entity position."), env.errors);

            env.timers.get(0).task().run();
            env.timers.get(0).task().run();
            assertEquals(1, env.errors.size());
        }

        @Test
        void entityWithoutAnyModel_fallsBackWithOneError() {
            load("bone: h_head\nfollow: false");
            effect.playEffectEntity(living(), NO_DATA);

            assertEquals(64, world.spawnLocations.get(0).getY(), EPS);
            assertEquals(1, env.errors.size());
        }

        @Test
        void withoutTheKey_nothingChanges() {
            load("attach: false");
            effect.playEffectEntity(withHeadBone("golem"), NO_DATA);

            assertEquals(64, world.spawnLocations.get(0).getY(), EPS);
            assertTrue(env.errors.isEmpty());
        }

        @Test
        void buffPath_followsTheBoneToo() {
            load("bone: h_head");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(withHeadBone("golem"), e -> true, NO_DATA);

            assertTrue(tracker != null);
            assertEquals(66, world.spawnLocations.get(0).getY(), EPS);
            assertEquals(1, env.timers.size());
        }
    }

    @Nested
    class ScaleGrowth {
        private float lastScale() {
            ArgumentCaptor<ModelScaler> scaler = ArgumentCaptor.forClass(ModelScaler.class);
            verify(model.tracker, org.mockito.Mockito.atLeastOnce()).scaler(scaler.capture());
            return scaler.getValue().scale(model.tracker);
        }

        @Test
        void startsAtScaleFrom_thenGrowsLinearlyEveryTick_andStopsAtScaleTo() {
            load("scale-from: 0.5\nscale-to: 2\nscale-time: 4");
            effect.playEffectEntity(living(), NO_DATA);

            assertEquals(0.5f, lastScale(), EPS);
            assertEquals(1, env.timers.size());
            assertEquals(1, env.timers.get(0).delay());
            assertEquals(1, env.timers.get(0).period());

            Runnable tick = env.timers.get(0).task();
            tick.run();
            assertEquals(0.875f, lastScale(), EPS);
            tick.run();
            assertEquals(1.25f, lastScale(), EPS);
            tick.run();
            tick.run();
            assertEquals(2f, lastScale(), EPS);
            verify(env.timers.get(0).handle()).cancel();
        }

        @Test
        void scaleToOnly_growsFromScale() {
            load("scale: 1\nscale-to: 3\nscale-time: 2");
            effect.playEffectEntity(living(), NO_DATA);

            Runnable tick = env.timers.get(0).task();
            tick.run();
            assertEquals(2f, lastScale(), EPS);
            tick.run();
            assertEquals(3f, lastScale(), EPS);
        }

        @Test
        void scaleFromOnly_shrinksToScale() {
            load("scale: 1\nscale-from: 3\nscale-time: 2");
            effect.playEffectEntity(living(), NO_DATA);

            assertEquals(3f, lastScale(), EPS);
            env.timers.get(0).task().run();
            env.timers.get(0).task().run();
            assertEquals(1f, lastScale(), EPS);
        }

        @Test
        void closedTracker_cancelsTheTask_withoutTouchingTheScale() {
            load("scale-from: 1.5\nscale-to: 2\nscale-time: 10");
            effect.playEffectEntity(living(), NO_DATA);
            when(model.tracker.isClosed()).thenReturn(true);
            float before = lastScale();

            env.timers.get(0).task().run();

            verify(env.timers.get(0).handle()).cancel();
            assertEquals(before, lastScale(), EPS);
        }

        @Test
        void withoutScaleTime_orWithoutFromTo_scaleIsConstant() {
            load("scale: 2\nscale-from: 0.5\nscale-to: 3");
            effect.playEffectEntity(living(), NO_DATA);
            assertEquals(2f, lastScale(), EPS);
            assertTrue(env.timers.isEmpty());

            load("scale: 2\nscale-time: 20");
            effect.playEffectEntity(living(), NO_DATA);
            assertTrue(env.timers.isEmpty());
        }

        @Test
        void withoutAnimation_anEmptyLoopingDriverPushesEachStep_thenStopsAfterTheLastOne() {
            load("scale-from: 1\nscale-to: 2\nscale-time: 2");
            when(model.tracker.animate(any(kr.toxicity.model.api.data.blueprint.BlueprintAnimation.class),
                any(kr.toxicity.model.api.animation.AnimationModifier.class))).thenReturn(true);
            effect.playEffectEntity(living(), NO_DATA);

            ArgumentCaptor<kr.toxicity.model.api.data.blueprint.BlueprintAnimation> driver =
                ArgumentCaptor.forClass(kr.toxicity.model.api.data.blueprint.BlueprintAnimation.class);
            verify(model.tracker).animate(driver.capture(), any(kr.toxicity.model.api.animation.AnimationModifier.class));
            assertEquals("bms_scale_driver", driver.getValue().name());
            assertTrue(driver.getValue().animator().isEmpty(), "no bone animator: the pose is kept");

            int before = env.laterTasks.size();
            env.timers.get(0).task().run();
            verify(model.tracker, never()).stopAnimation("bms_scale_driver");
            env.timers.get(0).task().run();
            assertEquals(before + 1, env.laterTasks.size());
            env.laterTasks.get(before).task().run();
            verify(model.tracker).stopAnimation("bms_scale_driver");
        }

        @Test
        void withAnimation_noDriver() {
            load("animation: idle\nloop: true\nscale-from: 1\nscale-to: 2\nscale-time: 2");
            effect.playEffectEntity(living(), NO_DATA);

            verify(model.tracker, never()).animate(any(kr.toxicity.model.api.data.blueprint.BlueprintAnimation.class),
                any(kr.toxicity.model.api.animation.AnimationModifier.class));
        }

        @Test
        void locationDisplay_growsToo() {
            load("scale-from: 1\nscale-to: 2\nscale-time: 2");
            effect.playEffectLocation(world.at(0, 70, 0), NO_DATA);

            assertEquals(1, env.timers.size());
            env.timers.get(0).task().run();
            env.timers.get(0).task().run();
            assertEquals(2f, lastScale(), EPS);
        }
    }

    @Nested
    class VisibleTo {
        private final LivingEntity caster = living();
        private final LivingEntity target = living();

        private SpellData data() {
            return SpellData.NULL.caster(caster).target(target);
        }

        private Predicate<PlatformPlayer> condition() {
            ArgumentCaptor<Predicate<PlatformPlayer>> captor = ArgumentCaptor.forClass(Predicate.class);
            verify(model.tracker).spawnCondition(captor.capture());
            return captor.getValue();
        }

        private PlatformPlayer viewer(UUID uuid) {
            PlatformPlayer player = mock(PlatformPlayer.class);
            when(player.uuid()).thenReturn(uuid);
            return player;
        }

        @Test
        void all_isTheDefault_noSpawnCondition() {
            load("");
            effect.playEffectEntity(target, data());
            verify(model.tracker, never()).spawnCondition(any());
        }

        @Test
        void caster_onlyTheCasterSeesTheModel() {
            load("visible-to: caster");
            effect.playEffectEntity(target, data());

            Predicate<PlatformPlayer> condition = condition();
            assertTrue(condition.test(viewer(caster.getUniqueId())));
            assertFalse(condition.test(viewer(target.getUniqueId())));
            assertFalse(condition.test(viewer(UUID.randomUUID())));
        }

        @Test
        void target_onlyTheTargetSeesTheModel() {
            load("visible-to: TARGET");
            effect.playEffectEntity(target, data());

            Predicate<PlatformPlayer> condition = condition();
            assertTrue(condition.test(viewer(target.getUniqueId())));
            assertFalse(condition.test(viewer(caster.getUniqueId())));
        }

        @Test
        void displayModels_areRestrictedToo() {
            load("visible-to: caster");
            effect.playEffectLocation(world.at(0, 70, 0), data());

            assertTrue(condition().test(viewer(caster.getUniqueId())));
        }

        @Test
        void missingCaster_meansEveryone() {
            load("visible-to: caster");
            effect.playEffectEntity(target, SpellData.NULL.target(target));

            verify(model.tracker, never()).spawnCondition(any());
        }

        @Test
        void invalidValue_warnsAtLoad_andActsLikeAll() {
            load("visible-to: everyone");

            assertEquals(1, env.warnings.stream().filter(w -> w.contains("invalid visible-to 'everyone'")).count());
            effect.playEffectEntity(target, data());
            verify(model.tracker, never()).spawnCondition(any());
        }
    }
}
