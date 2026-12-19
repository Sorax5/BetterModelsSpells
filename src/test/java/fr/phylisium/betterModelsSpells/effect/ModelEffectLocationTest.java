package fr.phylisium.betterModelsSpells.effect;

import com.nisovin.magicspells.spelleffects.effecttypes.EntityEffect;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.ModelRotator;
import kr.toxicity.model.api.tracker.ModelScaler;
import kr.toxicity.model.api.tracker.TrackerModifier;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class ModelEffectLocationTest extends EffectTestBase {
    private static Consumer<EntityTracker> anyInit() {
        return any();
    }

    private Location at() {
        return world.at(5, 70, -5);
    }

    @Nested
    class PlayEffectLocation {
        @Test
        void noDuration_noAnimation_spawnsAPersistentLookingDisplayThatLivesUntilTurnOff() {
            load("");

            Runnable result = effect.playEffectLocation(at(), NO_DATA);

            assertNull(result);
            ItemDisplay display = world.onlyDisplay();
            assertTrue(EntityEffect.entities.contains(display));
            assertTrue(env.delayed.isEmpty());
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class));

            effect.turnOff();
            verify(display).remove();
        }

        @Test
        void spawnedDisplay_isNotPersistentAndCarriesTheEntityTag() {
            load("");
            effect.playEffectLocation(at(), NO_DATA);

            ItemDisplay display = world.onlyDisplay();
            verify(display).setPersistent(false);
            verify(display).addScoreboardTag(EntityEffect.ENTITY_TAG);
            Location spawned = world.spawnLocations.get(0);
            assertEquals(5, spawned.getX());
            assertEquals(70, spawned.getY());
            assertEquals(-5, spawned.getZ());
        }

        @Test
        void modelIsBoundWithCreate_notGetOrCreate() {
            load("");
            effect.playEffectLocation(at(), NO_DATA);

            verify(model.renderer).create(same(env.adapted(world.onlyDisplay(), PlatformEntity.class)), eq(TrackerModifier.DEFAULT), anyInit());
            verify(model.renderer, never()).getOrCreate(any(PlatformEntity.class), any(TrackerModifier.class), anyInit());
        }

        @Test
        void noDuration_withAnimation_removesTheDisplayWhenTheAnimationEnds() {
            load("animation: boom");
            effect.playEffectLocation(at(), NO_DATA);
            ItemDisplay display = world.onlyDisplay();

            var animate = model.animateWithCallback("boom");
            assertEquals(AnimationIterator.Type.PLAY_ONCE, animate.modifier().type());
            animate.onEnd().run();
            verify(display, never()).remove();
            env.runSyncTasks();

            verify(display).remove();
            assertFalse(EntityEffect.entities.contains(display));
        }

        @Test
        void positiveDuration_removesLater_withoutEndListener() {
            load("animation: boom\nduration: 50");
            effect.playEffectLocation(at(), NO_DATA);
            ItemDisplay display = world.onlyDisplay();

            model.animateModifier("boom");
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
            assertEquals(1, env.delayed.size());
            assertEquals(50, env.delayed.get(0).ticks());
            assertTrue(EntityEffect.entities.contains(display));

            env.runDelayed();
            verify(display).remove();
            assertFalse(EntityEffect.entities.contains(display));
        }

        @Test
        void loopedAnimationWithoutDuration_doesNotListenForTheEnd_displayStaysUntilTurnOff() {
            load("animation: spin\nloop: true");
            effect.playEffectLocation(at(), NO_DATA);

            assertEquals(AnimationIterator.Type.LOOP, model.animateModifier("spin").type());
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
            assertTrue(EntityEffect.entities.contains(world.onlyDisplay()));
            assertTrue(env.delayed.isEmpty());
        }

        @Test
        void loopedAnimationWithoutDuration_warnsOnceAtLoad() {
            load("animation: spin\nloop: true");

            assertEquals(1, env.warnings.size());
            assertTrue(env.warnings.get(0).contains("model 'foo'"));
            assertTrue(env.warnings.get(0).contains("looping animation"));
            assertTrue(env.warnings.get(0).contains("duration"));
        }

        @Test
        void unknownModel_returnsNullAndSpawnsNothing() {
            load("model: nope");

            assertNull(effect.playEffectLocation(at(), NO_DATA));
            assertTrue(world.displays.isEmpty());
            assertEquals(List.of("bettermodel effect: unknown model 'nope'."), env.errors);
            assertTrue(EntityEffect.entities.isEmpty());
        }

        @Test
        void unknownAnimation_isReported_displayStays() {
            load("animation: nope");
            model.withoutAnimations();

            effect.playEffectLocation(at(), NO_DATA);

            assertEquals(List.of("bettermodel effect: model 'foo' has no animation 'nope'."), env.errors);
            assertTrue(EntityEffect.entities.contains(world.onlyDisplay()));
        }

        @Test
        void unknownAnimationWithDuration_stillSchedulesTheRemoval() {
            load("animation: nope\nduration: 10");
            model.withoutAnimations();

            effect.playEffectLocation(at(), NO_DATA);

            assertEquals(1, env.delayed.size());
        }
    }

    @Nested
    class SpawnOptions {
        @Test
        void scaleOne_noScaler() {
            load("");
            effect.playEffectLocation(at(), NO_DATA);
            verify(model.tracker, never()).scaler(any());
        }

        @Test
        void scaleFour_isSetOnceInTheCreateConsumer() {
            load("scale: 4");
            effect.playEffectLocation(at(), NO_DATA);

            ArgumentCaptor<ModelScaler> scaler = ArgumentCaptor.forClass(ModelScaler.class);
            verify(model.tracker, times(1)).scaler(scaler.capture());
            assertEquals(4f, scaler.getValue().scale(model.tracker));
        }

        @Test
        void orientFalse_emptyRotator() {
            load("orient: false");
            effect.playEffectLocation(at(), NO_DATA);
            verify(model.tracker).rotator(ModelRotator.EMPTY);
        }

        @Test
        void orientPitch_defaultRotator() {
            load("orient-pitch: true");
            effect.playEffectLocation(at(), NO_DATA);
            verify(model.tracker).rotator(ModelRotator.DEFAULT);
        }

        @Test
        void defaultOrient_noRotatorCall() {
            load("");
            effect.playEffectLocation(at(), NO_DATA);
            verify(model.tracker, never()).rotator(any());
        }

        @Test
        void speed_reachesTheAnimationModifier() {
            load("animation: a\nspeed: 0.5\nduration: 5");
            effect.playEffectLocation(at(), NO_DATA);
            assertEquals(0.5f, model.animateModifier("a").speedValue());
        }

        @Test
        void hideEntityIsNotUsedForDisplays() {
            load("hide-entity: true");
            effect.playEffectLocation(at(), NO_DATA);
            verify(model.tracker, never()).hideOption(any());
        }

        @Test
        void offsetOptionsAreNotUsedForDisplays() {
            load("offset: \"1,1,1\"");
            effect.playEffectLocation(at(), NO_DATA);
            verify(model.tracker, never()).bones();
            assertEquals(70, world.spawnLocations.get(0).getY());
        }

        @Test
        void lookOptionsAreForwarded() {
            load("glow: true");
            effect.playEffectLocation(at(), NO_DATA);
            verify(model.tracker).update(kr.toxicity.model.api.tracker.TrackerUpdateAction.glow(true));
        }
    }

    @Nested
    class ProjectileAndOrbit {
        @Test
        void playEntityEffectLocation_returnsTheDisplayForTheCoreToMove() {
            load("animation: fly");
            Entity returned = effect.playEntityEffectLocation(at(), NO_DATA);

            assertSame(world.onlyDisplay(), returned);
        }

        @Test
        void playEntityEffectLocation_neverRemovesOnAnimationEnd_andIsNotTracked() {
            load("animation: fly");
            effect.playEntityEffectLocation(at(), NO_DATA);

            model.animateModifier("fly");
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
            assertFalse(EntityEffect.entities.contains(world.onlyDisplay()));
            assertTrue(env.delayed.isEmpty());
        }

        @Test
        void playEntityEffectLocation_unknownModel_returnsNull() {
            load("model: nope");
            assertNull(effect.playEntityEffectLocation(at(), NO_DATA));
            assertEquals(1, env.errors.size());
        }

        @Test
        void playEntityEffectLocation_singleArgOverloadIsInheritedFromTheCore() {
            load("");
            assertNotNull(effect.playEntityEffectLocation(at(), NO_DATA));
        }
    }

    @Nested
    class TurnOff {
        @Test
        void removesEveryTrackedDisplay_andClearsTheRegistry() {
            load("");
            effect.playEffectLocation(at(), NO_DATA);
            effect.playEffectLocation(at(), NO_DATA);

            effect.turnOff();

            assertEquals(2, world.displays.size());
            world.displays.forEach(d -> verify(d).remove());
            assertTrue(EntityEffect.entities.isEmpty());
        }

        @Test
        void closesAttachedTrackers_andForgetsThem() {
            load("");
            effect.playEffectEntity(Entities.living(world, 0, 0, 0), NO_DATA);

            effect.turnOff();
            effect.turnOff();

            verify(model.tracker, times(1)).close();
        }

        @Test
        void withNothingActive_isANoOp() {
            load("");
            effect.turnOff();
            verify(model.tracker, never()).close();
        }
    }
}
