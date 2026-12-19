package fr.phylisium.betterModelsSpells.effect;

import com.nisovin.magicspells.spelleffects.SpellEffect.SpellEffectActiveChecker;
import com.nisovin.magicspells.spelleffects.effecttypes.EntityEffect;
import com.nisovin.magicspells.spelleffects.trackers.BuffTracker;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.tracker.TrackerModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelEffectBuffTest extends EffectTestBase {
    private final AtomicBoolean active = new AtomicBoolean(true);
    private final SpellEffectActiveChecker checker = entity -> active.get();

    private LivingEntity living() {
        return Entities.living(world, 10, 64, 10);
    }

    private void assertBuffTaskCancelled() {
        assertTrue(env.cancelledTasks.contains(Env.REPEATING_TASK_ID), "MagicSpells repeating task must be cancelled");
    }

    @Nested
    class Attached {
        @Test
        void returnsATrackerRegisteredOnTheMagicSpellsRepeatingTask() {
            load("animation: walk");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            assertNotNull(tracker);
            assertEquals(1, env.repeating.size());
            assertSame(tracker, env.repeating.get(0));
            verify(model.renderer).getOrCreate(any(PlatformEntity.class), any(TrackerModifier.class), any());
        }

        @Test
        void twoArgumentOverload_usesNullSpellData() {
            load("");
            assertNotNull(effect.playEffectWhileActiveOnEntity(living(), checker));
        }

        @Test
        void stop_closesTheTrackerAndCancelsTheTask_once() {
            load("");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            tracker.stop();
            tracker.stop();

            verify(model.tracker, times(1)).close();
            assertBuffTaskCancelled();
            assertEquals(1, env.cancelledTasks.size());
        }

        @Test
        void stop_unregistersTheTracker_soTurnOffDoesNotCloseItAgain() {
            load("");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);
            tracker.stop();

            effect.turnOff();

            verify(model.tracker, times(1)).close();
        }

        @Test
        void turnOff_closesTheTrackerOfARunningBuff() {
            load("");
            effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            effect.turnOff();

            verify(model.tracker).close();
        }

        @Test
        void run_whenCheckerSaysInactive_stops() {
            load("");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);
            active.set(false);

            tracker.run();

            verify(model.tracker).close();
            assertBuffTaskCancelled();
        }

        @Test
        void run_whileActiveAndValid_doesNothing() {
            load("");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            tracker.run();

            verify(model.tracker, never()).close();
            assertTrue(env.cancelledTasks.isEmpty());
        }

        @Test
        void run_whenEntityInvalid_stops() {
            load("");
            LivingEntity entity = living();
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(entity, checker, NO_DATA);
            when(entity.isValid()).thenReturn(false);

            tracker.run();

            verify(model.tracker).close();
        }

        @Test
        void run_whenPlayerInvalid_keepsTheTracker() {
            load("");
            Player player = Entities.player(world, 0, 0, 0);
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(player, checker, NO_DATA);
            when(player.isValid()).thenReturn(false);

            tracker.run();

            verify(model.tracker, never()).close();
        }

        @Test
        void invalidEntity_returnsNull() {
            load("");
            LivingEntity entity = living();
            when(entity.isValid()).thenReturn(false);

            assertNull(effect.playEffectWhileActiveOnEntity(entity, checker, NO_DATA));
            assertTrue(env.repeating.isEmpty());
        }

        @Test
        void unknownModel_returnsNull() {
            load("model: nope");
            assertNull(effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA));
            assertEquals(1, env.errors.size());
        }

        @Test
        void nonLivingEntity_usesTheDefaultMagicSpellsTracker() {
            load("");
            Entity arrow = Entities.plain(world, 0, 0, 0);

            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(arrow, checker, NO_DATA);

            assertNotNull(tracker);
            assertEquals(BuffTracker.class, tracker.getClass());
            verify(model.renderer, never()).getOrCreate(any(PlatformEntity.class), any(TrackerModifier.class), any());
        }
    }

    @Nested
    class RemoveOnAnimationEnd {
        @Test
        void noDurationNoLoopWithAnimation_stopsTheBuffWhenTheAnimationEnds() {
            load("animation: walk");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            var animate = model.animateWithCallback("walk");
            assertEquals(AnimationIterator.Type.PLAY_ONCE, animate.modifier().type());
            animate.onEnd().run();
            verify(model.tracker, never()).close();
            env.runSyncTasks();

            verify(model.tracker).close();
            assertBuffTaskCancelled();
            assertNotNull(tracker);
        }

        @Test
        void loopTrue_doesNotListenToTheEnd_unlikePlayEffectEntity() {
            load("animation: walk\nloop: true");
            effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            assertEquals(AnimationIterator.Type.LOOP, model.animateModifier("walk").type());
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
        }

        @Test
        void withoutAnimation_noEndListener() {
            load("");
            effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class));
        }

        @Test
        void positiveDuration_schedulesStop_andSkipsTheEndListener() {
            load("animation: walk\nduration: 60");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            model.animateModifier("walk");
            assertEquals(1, env.delayed.size());
            assertEquals(60, env.delayed.get(0).ticks());

            env.runDelayed();
            verify(model.tracker).close();
            assertNotNull(tracker);
        }

        @Test
        void animationFailure_isReportedButTheBuffRuns() {
            load("animation: walk");
            model.withoutAnimations();

            assertNotNull(effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA));
            assertEquals(1, env.errors.size());
        }
    }

    @Nested
    class FollowDisplay {
        @Test
        void attachFalse_spawnsADisplayAndReturnsAFollowTracker() {
            load("attach: false");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            assertNotNull(tracker);
            ItemDisplay display = world.onlyDisplay();
            assertEquals(1, env.timers.size(), "per-tick teleport task");
            assertTrue(EntityEffect.entities.contains(display));
            verify(model.renderer, never()).getOrCreate(any(PlatformEntity.class), any(TrackerModifier.class), any());
        }

        @Test
        void stop_removesTheDisplayOnce() {
            load("attach: false");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);
            ItemDisplay display = world.onlyDisplay();

            tracker.stop();
            tracker.stop();

            verify(display, times(1)).remove();
            assertFalse(EntityEffect.entities.contains(display));
            assertBuffTaskCancelled();
        }

        @Test
        void run_whenCheckerInactive_stops() {
            load("attach: false");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);
            ItemDisplay display = world.onlyDisplay();
            active.set(false);

            tracker.run();

            verify(display).remove();
        }

        @Test
        void run_whenTheDisplayIsGone_stops() {
            load("attach: false");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);
            ItemDisplay display = world.onlyDisplay();
            when(display.isValid()).thenReturn(false);

            tracker.run();

            assertBuffTaskCancelled();
            verify(display, times(1)).remove();
        }

        @Test
        void run_whileEverythingIsFine_doesNothing() {
            load("attach: false");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            tracker.run();

            verify(world.onlyDisplay(), never()).remove();
        }

        @Test
        void noDurationNoLoopWithAnimation_removesTheDisplayWhenTheAnimationEnds() {
            load("attach: false\nanimation: walk");
            effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            model.animateWithCallback("walk").onEnd().run();
            env.runSyncTasks();

            verify(world.onlyDisplay()).remove();
        }

        @Test
        void loopTrue_hasNoEndListener() {
            load("attach: false\nanimation: walk\nloop: true");
            effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            model.animateModifier("walk");
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
        }

        @Test
        void positiveDuration_schedulesStop() {
            load("attach: false\nduration: 15");
            BuffTracker tracker = effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            assertEquals(1, env.delayed.size());
            assertEquals(15, env.delayed.get(0).ticks());
            env.runDelayed();

            verify(world.onlyDisplay()).remove();
            assertNotNull(tracker);
        }

        @Test
        void followFalse_isIgnoredByBuffs_theModelStillFollows() {
            load("follow: false\nattach: false");
            effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            assertEquals(1, env.timers.size());
        }

        @Test
        void followFalse_withAttach_stillAttachesATracker() {
            load("follow: false");
            effect.playEffectWhileActiveOnEntity(living(), checker, NO_DATA);

            verify(model.renderer).getOrCreate(any(PlatformEntity.class), any(TrackerModifier.class), any());
            assertTrue(world.displays.isEmpty());
        }

        @Test
        void invalidEntity_returnsNull() {
            load("attach: false");
            LivingEntity entity = living();
            when(entity.isValid()).thenReturn(false);

            assertNull(effect.playEffectWhileActiveOnEntity(entity, checker, NO_DATA));
        }
    }
}
