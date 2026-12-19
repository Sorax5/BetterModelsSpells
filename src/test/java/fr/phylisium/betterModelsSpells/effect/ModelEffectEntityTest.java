package fr.phylisium.betterModelsSpells.effect;

import com.nisovin.magicspells.spelleffects.effecttypes.EntityEffect;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.platform.PlatformLivingEntity;
import kr.toxicity.model.api.platform.PlatformPlayer;
import kr.toxicity.model.api.tracker.EntityHideOption;
import kr.toxicity.model.api.tracker.TrackerModifier;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelEffectEntityTest extends EffectTestBase {
    private LivingEntity living() {
        return Entities.living(world, 10, 64, 10);
    }

    private static Consumer<kr.toxicity.model.api.tracker.EntityTracker> anyInit() {
        return any();
    }

    @Nested
    class FollowFalseDropsAStaticModel {
        @Test
        void livingEntity_spawnsOneDisplayAtItsLocationAndReturnsNoCleanup() {
            load("follow: false");
            LivingEntity entity = living();

            Runnable cleanup = effect.playEffectEntity(entity, NO_DATA);

            assertNull(cleanup);
            Location at = world.spawnLocations.get(0);
            assertEquals(10, at.getX());
            assertEquals(64, at.getY());
            assertEquals(10, at.getZ());
            verify(model.renderer, never()).getOrCreate(any(kr.toxicity.model.api.platform.PlatformEntity.class), any(TrackerModifier.class), anyInit());
            assertTrue(env.timers.isEmpty());
        }

        @Test
        void followFalse_winsOverAttachFalse() {
            load("follow: false\nattach: false");
            effect.playEffectEntity(living(), NO_DATA);

            assertTrue(env.timers.isEmpty(), "no per-tick follow task");
            verify(world.onlyDisplay(), never()).setTeleportDuration(1);
        }

        @Test
        void nonLivingEntity_takesTheSameRoute() {
            load("follow: false");
            Entity arrow = Entities.plain(world, 1, 2, 3);

            assertNull(effect.playEffectEntity(arrow, NO_DATA));
            assertEquals(1, world.displays.size());
            assertEquals(2, world.spawnLocations.get(0).getY());
        }

        @Test
        void spellEffectHeightOffset_isAppliedByTheSuperRoute_andNotTwice() {
            load("follow: false\nheight-offset: 2");
            effect.playEffectEntity(living(), NO_DATA);

            assertEquals(66, world.spawnLocations.get(0).getY());
        }

        @Test
        void effectOffset_isAppliedOnce() {
            load("follow: false\noffset: \"1,3,-2\"");
            effect.playEffectEntity(living(), NO_DATA);

            Location at = world.spawnLocations.get(0);
            assertEquals(11, at.getX());
            assertEquals(67, at.getY());
            assertEquals(8, at.getZ());
        }

        @Test
        void offsetAndHeightOffset_add_up() {
            load("follow: false\noffset: \"0,1,0\"\nheight-offset: 2");
            effect.playEffectEntity(living(), NO_DATA);

            assertEquals(67, world.spawnLocations.get(0).getY());
        }

        @Test
        void forwardAndZOffset_areAppliedBySuperRoute() {
            load("follow: false\nforward-offset: 2\nz-offset: 1");
            effect.playEffectEntity(living(), NO_DATA);

            Location at = world.spawnLocations.get(0);
            assertEquals(12, at.getZ(), 1e-6);
            assertEquals(1, Math.abs(at.getX() - 10), 1e-6);
        }

        @Test
        void staticDrop_staysUntilTurnOff() {
            load("follow: false\nanimation: spike");
            effect.playEffectEntity(living(), NO_DATA);
            ItemDisplay display = world.onlyDisplay();

            assertTrue(EntityEffect.entities.contains(display));
            effect.turnOff();
            verify(display).remove();
            assertTrue(EntityEffect.entities.isEmpty());
        }

        @Test
        void duration_removesTheDropLater() {
            load("follow: false\nduration: 30");
            effect.playEffectEntity(living(), NO_DATA);
            ItemDisplay display = world.onlyDisplay();

            assertEquals(1, env.delayed.size());
            assertEquals(30, env.delayed.get(0).ticks());
            verify(display, never()).remove();
            env.runDelayed();
            verify(display).remove();
            assertFalse(EntityEffect.entities.contains(display));
        }
    }

    @Nested
    class AttachedToTheEntity {
        @Test
        void livingEntity_getsATrackerFromTheModelRenderer_notACreate() {
            load("");
            LivingEntity entity = living();

            Runnable cleanup = effect.playEffectEntity(entity, NO_DATA);

            assertNotNull(cleanup);
            verify(model.renderer).getOrCreate(same(env.adapted(entity, PlatformLivingEntity.class)), eq(TrackerModifier.DEFAULT), anyInit());
            assertTrue(world.displays.isEmpty(), "no display is spawned when attached");
            assertTrue(env.timers.isEmpty());
        }

        @Test
        void player_isAdaptedAsAPlayer() {
            load("");
            Player player = Entities.player(world, 0, 0, 0);

            assertNotNull(effect.playEffectEntity(player, NO_DATA));

            verify(model.renderer).getOrCreate(same(env.adapted(player, PlatformPlayer.class)), eq(TrackerModifier.DEFAULT), anyInit());
        }

        @Test
        void hideOptionIsSetInTheInitConsumerAndAgainAfterwards() {
            load("hide-entity: true");
            effect.playEffectEntity(living(), NO_DATA);
            verify(model.tracker, times(2)).hideOption(EntityHideOption.DEFAULT);
        }

        @Test
        void invalidEntity_returnsNullWithoutError() {
            load("");
            LivingEntity entity = living();
            when(entity.isValid()).thenReturn(false);

            assertNull(effect.playEffectEntity(entity, NO_DATA));
            assertTrue(env.errors.isEmpty());
            verify(model.renderer, never()).getOrCreate(any(kr.toxicity.model.api.platform.PlatformEntity.class), any(TrackerModifier.class), anyInit());
        }

        @Test
        void unknownModel_reportsAndReturnsNull() {
            load("model: nope");

            assertNull(effect.playEffectEntity(living(), NO_DATA));
            assertEquals(java.util.List.of("bettermodel effect: unknown model 'nope'."), env.errors);
        }

        @Test
        void unknownAnimation_reportsButStillReturnsTheCleanup() {
            load("animation: walk");
            model.withoutAnimations();

            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);

            assertNotNull(cleanup);
            assertEquals(java.util.List.of("bettermodel effect: model 'foo' has no animation 'walk'."), env.errors);
            verify(model.tracker, never()).close();
        }

        @Test
        void nonLivingEntity_fallsBackToAStaticDrop() {
            load("");
            Entity arrow = Entities.plain(world, 5, 6, 7);

            assertNull(effect.playEffectEntity(arrow, NO_DATA));
            assertEquals(1, world.displays.size());
            assertEquals(6, world.spawnLocations.get(0).getY());
            verify(model.renderer, never()).getOrCreate(any(kr.toxicity.model.api.platform.PlatformEntity.class), any(TrackerModifier.class), anyInit());
        }

        @Test
        void singleArgumentOverload_usesNullSpellData() {
            load("scale: 3");
            assertNotNull(effect.playEffectEntity(living()));
            verify(model.tracker, times(2)).scaler(any());
        }
    }

    @Nested
    class AttachedLifecycle {
        @Test
        void noDuration_withAnimation_closesTheTrackerWhenTheAnimationEnds() {
            load("animation: walk");
            effect.playEffectEntity(living(), NO_DATA);

            FakeModel.AnimateWithCallback animate = model.animateWithCallback("walk");
            assertEquals(AnimationIterator.Type.PLAY_ONCE, animate.modifier().type());
            assertTrue(env.syncTasks.isEmpty(), "the end callback has not fired yet");

            animate.onEnd().run();
            verify(model.tracker, never()).close();
            assertEquals(1, env.syncTasks.size());

            env.runSyncTasks();
            verify(model.tracker).close();
        }

        @Test
        void positiveDuration_doesNotListenToTheAnimationEnd_butSchedulesTheCleanup() {
            load("animation: walk\nduration: 40");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);

            model.animateModifier("walk");
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
            assertEquals(1, env.delayed.size());
            assertEquals(40, env.delayed.get(0).ticks());
            assertSame(cleanup, env.delayed.get(0).task());

            env.runDelayed();
            verify(model.tracker).close();
        }

        @Test
        void noDurationNoAnimation_livesUntilCleanupIsRunByTheCaller() {
            load("");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);

            assertTrue(env.delayed.isEmpty());
            verify(model.tracker, never()).close();
            cleanup.run();
            verify(model.tracker).close();
        }

        @Test
        void cleanup_isIdempotent() {
            load("");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);

            cleanup.run();
            cleanup.run();

            verify(model.tracker, times(1)).close();
        }

        @Test
        void cleanup_afterTurnOff_doesNotCloseTheTrackerASecondTime() {
            load("");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);

            effect.turnOff();
            cleanup.run();

            verify(model.tracker, times(1)).close();
        }

        @Test
        void delayedCleanup_afterTurnOff_doesNotCloseTheTrackerASecondTime() {
            load("duration: 40");
            effect.playEffectEntity(living(), NO_DATA);

            effect.turnOff();
            env.runDelayed();

            verify(model.tracker, times(1)).close();
        }

        @Test
        void endCallbackAfterManualCleanup_closesAgainOnlyOnce_currentBehaviour() {
            load("animation: walk");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);
            model.animateWithCallback("walk").onEnd().run();

            cleanup.run();
            env.runSyncTasks();

            verify(model.tracker, times(1)).close();
        }

        @Test
        void turnOff_closesLiveTrackersOnce_thenForgetsThem() {
            load("");
            effect.playEffectEntity(living(), NO_DATA);

            effect.turnOff();
            effect.turnOff();

            verify(model.tracker, times(1)).close();
        }

        @Test
        void turnOff_doesNotCloseTrackersThatWereCleanedUp() {
            load("");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);
            cleanup.run();

            effect.turnOff();

            verify(model.tracker, times(1)).close();
        }
    }

    @Nested
    class AttachFalseFollowDisplay {
        @Test
        void spawnsAnItemDisplayAtTheEntityAndTeleportsItEveryTick() {
            load("attach: false");
            LivingEntity entity = living();

            Runnable cleanup = effect.playEffectEntity(entity, NO_DATA);

            assertNotNull(cleanup);
            ItemDisplay display = world.onlyDisplay();
            verify(display).setPersistent(false);
            verify(display).addScoreboardTag(EntityEffect.ENTITY_TAG);
            verify(display).setTeleportDuration(1);
            assertTrue(EntityEffect.entities.contains(display));
            verify(model.renderer, never()).getOrCreate(any(kr.toxicity.model.api.platform.PlatformEntity.class), any(TrackerModifier.class), anyInit());

            assertEquals(1, env.timers.size());
            assertEquals(1, env.timers.get(0).delay());
            assertEquals(1, env.timers.get(0).period());

            env.timers.get(0).task().run();
            verify(display).teleport(any(Location.class));
        }

        @Test
        void teleportTargetIsTheEntityLocationPlusOffset() {
            load("attach: false\noffset: \"0,1,0\"");
            effect.playEffectEntity(living(), NO_DATA);
            ItemDisplay display = world.onlyDisplay();

            env.timers.get(0).task().run();

            org.mockito.ArgumentCaptor<Location> to = org.mockito.ArgumentCaptor.forClass(Location.class);
            verify(display).teleport(to.capture());
            assertEquals(65, to.getValue().getY());
            assertEquals(10, to.getValue().getX());
        }

        @Test
        void tickWhenDisplayIsGone_cancelsTheTaskOnly() {
            load("attach: false");
            effect.playEffectEntity(living(), NO_DATA);
            ItemDisplay display = world.onlyDisplay();
            when(display.isValid()).thenReturn(false);

            env.timers.get(0).task().run();

            verify(env.timers.get(0).handle()).cancel();
            verify(display, never()).remove();
            verify(display, never()).teleport(any(Location.class));
        }

        @Test
        void tickWhenEntityIsGone_cancelsTheTaskAndRemovesTheDisplay() {
            load("attach: false");
            LivingEntity entity = living();
            effect.playEffectEntity(entity, NO_DATA);
            ItemDisplay display = world.onlyDisplay();
            when(entity.isValid()).thenReturn(false);

            env.timers.get(0).task().run();

            verify(env.timers.get(0).handle()).cancel();
            verify(display).remove();
            assertFalse(EntityEffect.entities.contains(display));
            verify(display, never()).teleport(any(Location.class));
        }

        @Test
        void cleanup_removesTheDisplay_andNothingIsScheduledWithoutDuration() {
            load("attach: false");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);
            ItemDisplay display = world.onlyDisplay();

            assertTrue(env.delayed.isEmpty());
            cleanup.run();

            verify(display).remove();
            assertFalse(EntityEffect.entities.contains(display));
        }

        @Test
        void positiveDuration_schedulesTheCleanup_andSkipsTheEndCallback() {
            load("attach: false\nanimation: walk\nduration: 20");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);

            model.animateModifier("walk");
            assertEquals(1, env.delayed.size());
            assertEquals(20, env.delayed.get(0).ticks());
            assertSame(cleanup, env.delayed.get(0).task());
        }

        @Test
        void noDuration_withAnimation_removesTheDisplayWhenItEnds() {
            load("attach: false\nanimation: walk");
            effect.playEffectEntity(living(), NO_DATA);
            ItemDisplay display = world.onlyDisplay();

            model.animateWithCallback("walk").onEnd().run();
            verify(display, never()).remove();
            env.runSyncTasks();

            verify(display).remove();
        }

        @Test
        void displayModelIsCreatedNotGetOrCreated_andScaleGoesThroughTheCreateConsumer() {
            load("attach: false\nscale: 2");
            effect.playEffectEntity(living(), NO_DATA);

            verify(model.renderer).create(same(env.adapted(world.onlyDisplay(), kr.toxicity.model.api.platform.PlatformEntity.class)), eq(TrackerModifier.DEFAULT), anyInit());
            verify(model.tracker, times(1)).scaler(any());
        }

        @Test
        void invalidEntity_returnsNull() {
            load("attach: false");
            LivingEntity entity = living();
            when(entity.isValid()).thenReturn(false);

            assertNull(effect.playEffectEntity(entity, NO_DATA));
            assertTrue(world.displays.isEmpty());
            assertTrue(env.timers.isEmpty());
        }

        @Test
        void unknownModel_returnsNullAfterOneError() {
            load("attach: false\nmodel: nope");

            assertNull(effect.playEffectEntity(living(), NO_DATA));
            assertEquals(1, env.errors.size());
            assertTrue(env.timers.isEmpty());
        }

        @Test
        void nonLivingEntity_isStillAStaticDrop() {
            load("attach: false");

            assertNull(effect.playEffectEntity(Entities.plain(world, 0, 0, 0), NO_DATA));
            assertTrue(env.timers.isEmpty());
        }
    }

    @Nested
    class SharedEndRule {
        @Test
        void noLoopNoDurationWithAnimation_attached_listensForTheEnd() {
            load("animation: walk");
            effect.playEffectEntity(living(), NO_DATA);

            assertEquals(AnimationIterator.Type.PLAY_ONCE, model.animateWithCallback("walk").modifier().type());
        }

        @Test
        void loopWithoutDuration_attached_staysUntilCleanup() {
            load("animation: walk\nloop: true");
            Runnable cleanup = effect.playEffectEntity(living(), NO_DATA);

            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
            assertTrue(env.delayed.isEmpty());
            verify(model.tracker, never()).close();
            cleanup.run();
            verify(model.tracker).close();
        }

        @Test
        void loopWithoutDuration_followDisplay_hasNoEndListener() {
            load("attach: false\nanimation: walk\nloop: true");
            effect.playEffectEntity(living(), NO_DATA);

            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
            assertTrue(EntityEffect.entities.contains(world.onlyDisplay()));
        }

        @Test
        void loopWithDuration_stillRemovedAfterDuration() {
            load("attach: false\nanimation: walk\nloop: true\nduration: 25");
            effect.playEffectEntity(living(), NO_DATA);

            assertEquals(25, env.delayed.get(0).ticks());
            env.runDelayed();
            verify(world.onlyDisplay()).remove();
        }
    }

    @Nested
    class Registry {
        @Test
        void projectileDisplayTracker_isClosedOnTurnOff() {
            load("animation: fly");
            effect.playEntityEffectLocation(world.at(0, 70, 0), NO_DATA);

            effect.turnOff();

            verify(model.tracker).close();
        }

        @Test
        void locationDisplayTracker_isClosedOnTurnOff() {
            load("");
            effect.playEffectLocation(world.at(0, 70, 0), NO_DATA);

            effect.turnOff();

            verify(model.tracker).close();
        }
    }

    private static void assertSame(Object expected, Object actual) {
        org.junit.jupiter.api.Assertions.assertSame(expected, actual);
    }
}
