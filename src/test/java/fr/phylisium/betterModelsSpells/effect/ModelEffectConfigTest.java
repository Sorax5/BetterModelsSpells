package fr.phylisium.betterModelsSpells.effect;

import fr.phylisium.betterModelsSpells.testsupport.Entities;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.tracker.EntityHideOption;
import kr.toxicity.model.api.tracker.ModelRotator;
import kr.toxicity.model.api.tracker.ModelScaler;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelEffectConfigTest extends EffectTestBase {
    private LivingEntity target() {
        return Entities.living(world, 10, 64, 10);
    }

    @Nested
    class Defaults {
        @Test
        void minimalConfig_attachesWithoutAnyOptionalCall() {
            load("");
            LivingEntity living = target();

            Runnable cleanup = effect.playEffectEntity(living, NO_DATA);

            assertNotNull(cleanup);
            verify(model.tracker, atLeastOnce()).hideOption(EntityHideOption.FALSE);
            verify(model.tracker, never()).hideOption(EntityHideOption.DEFAULT);
            verify(model.tracker, never()).scaler(any());
            verify(model.tracker, never()).rotator(any());
            verify(model.tracker, never()).animate(any(String.class), any(AnimationModifier.class));
            verify(model.tracker, never()).bones();
            assertTrue(env.errors.isEmpty());
        }

        @Test
        void missingModel_reportsUnknownModelNull() {
            effect = new ModelEffect();
            org.bukkit.configuration.file.YamlConfiguration cfg = new org.bukkit.configuration.file.YamlConfiguration();
            cfg.set("animation", "walk");
            effect.loadFromConfiguration(cfg);

            Runnable cleanup = effect.playEffectEntity(target(), NO_DATA);

            assertNull(cleanup);
            assertEquals(List.of("bettermodel effect: unknown model 'null'."), env.errors);
        }
    }

    @Nested
    class Scale {
        @Test
        void scaleOne_neverTouchesScaler() {
            load("scale: 1");
            effect.playEffectEntity(target(), NO_DATA);
            verify(model.tracker, never()).scaler(any());
        }

        @Test
        void scaleTwo_setsValueScalerOnInitAndAfterwards() {
            load("scale: 2");
            effect.playEffectEntity(target(), NO_DATA);

            ArgumentCaptor<ModelScaler> scaler = ArgumentCaptor.forClass(ModelScaler.class);
            verify(model.tracker, times(2)).scaler(scaler.capture());
            for (ModelScaler captured : scaler.getAllValues()) assertEquals(2f, captured.scale(model.tracker));
        }
    }

    @Nested
    class Orientation {
        @Test
        void orientDefault_leavesRotatorAlone() {
            load("");
            effect.playEffectEntity(target(), NO_DATA);
            verify(model.tracker, never()).rotator(any());
        }

        @Test
        void orientFalse_usesEmptyRotator() {
            load("orient: false");
            effect.playEffectEntity(target(), NO_DATA);
            verify(model.tracker).rotator(ModelRotator.EMPTY);
        }

        @Test
        void orientPitch_usesDefaultRotator() {
            load("orient-pitch: true");
            effect.playEffectEntity(target(), NO_DATA);
            verify(model.tracker).rotator(ModelRotator.DEFAULT);
        }

        @Test
        void orientFalse_winsOverOrientPitch() {
            load("orient: false\norient-pitch: true");
            effect.playEffectEntity(target(), NO_DATA);
            verify(model.tracker).rotator(ModelRotator.EMPTY);
            verify(model.tracker, never()).rotator(ModelRotator.DEFAULT);
        }
    }

    @Nested
    class Animation {
        @Test
        void loopFalse_playsOnceAtSpeedOne() {
            load("animation: walk");
            effect.playEffectEntity(target(), NO_DATA);

            AnimationModifier modifier = model.animateWithCallback("walk").modifier();
            assertEquals(AnimationIterator.Type.PLAY_ONCE, modifier.type());
            assertEquals(1f, modifier.speedValue());
        }

        @Test
        void loopTrue_usesLoopTypeAndCustomSpeed_currentBehaviour() {
            load("animation: walk\nloop: true\nspeed: 2.5\nduration: 40");
            effect.playEffectEntity(target(), NO_DATA);

            AnimationModifier modifier = model.animateModifier("walk");
            assertEquals(AnimationIterator.Type.LOOP, modifier.type());
            assertEquals(2.5f, modifier.speedValue());
        }

        @Test
        void loopTrueWithoutDuration_doesNotListenForTheEnd() {
            load("animation: walk\nloop: true");
            effect.playEffectEntity(target(), NO_DATA);

            assertEquals(AnimationIterator.Type.LOOP, model.animateModifier("walk").type());
            verify(model.tracker, never()).animate(any(String.class), any(AnimationModifier.class), any(Runnable.class));
        }
    }

    @Nested
    class NeverRemovedWarning {
        @Test
        void noAnimationNoDuration_warnsOnce_withModelAndAdvice() {
            load("");

            assertEquals(1, env.warnings.size());
            String warning = env.warnings.get(0);
            assertTrue(warning.contains("model 'foo'"), warning);
            assertTrue(warning.contains("no animation"), warning);
            assertTrue(warning.contains("Set 'duration'"), warning);
            assertTrue(env.errors.isEmpty());
        }

        @Test
        void loopWithoutDuration_warns() {
            load("animation: walk\nloop: true");
            assertEquals(1, env.warnings.size());
        }

        @Test
        void oneShotAnimation_doesNotWarn() {
            load("animation: walk");
            assertTrue(env.warnings.isEmpty());
        }

        @Test
        void positiveDuration_doesNotWarn() {
            load("loop: true\nduration: 20");
            assertTrue(env.warnings.isEmpty());
            load("duration: 20");
            assertTrue(env.warnings.isEmpty());
        }

        @Test
        void selfRemovingPositions_doNotWarn() {
            for (String position : List.of("buff", "projectile", "orbit", "cooldown", "BUFF")) {
                load("position: " + position);
            }
            assertTrue(env.warnings.isEmpty());
        }

        @Test
        void otherPositions_warn() {
            load("position: caster");
            assertEquals(1, env.warnings.size());
        }
    }

    @Nested
    class HideEntityAliases {
        private void assertHides(String yaml, boolean hidden) {
            load(yaml);
            effect.playEffectEntity(target(), NO_DATA);
            verify(model.tracker, atLeastOnce()).hideOption(hidden ? EntityHideOption.DEFAULT : EntityHideOption.FALSE);
            verify(model.tracker, never()).hideOption(hidden ? EntityHideOption.FALSE : EntityHideOption.DEFAULT);
        }

        @Test
        void noKey_doesNotHide() {
            assertHides("", false);
        }

        @Test
        void hideEntity_true() {
            assertHides("hide-entity: true", true);
        }

        @Test
        void hide_isAnAlias() {
            assertHides("hide: true", true);
        }

        @Test
        void disguise_isAnAlias() {
            assertHides("disguise: true", true);
        }

        @Test
        void hideEntity_winsOverHideAndDisguise() {
            assertHides("hide-entity: false\nhide: true\ndisguise: true", false);
        }

        @Test
        void hide_winsOverDisguise() {
            assertHides("hide: false\ndisguise: true", false);
        }

        @Test
        void keyPresenceDecidesNotValue_hideFalseBlocksHideEntityTrueFallback() {
            assertHides("hide: false\ndisguise: true", false);
        }
    }

    @Nested
    class OffsetParsing {
        private Location spawnedAt(String yaml) {
            load("attach: false\n" + yaml);
            effect.playEffectEntity(target(), NO_DATA);
            return world.spawnLocations.get(0);
        }

        @Test
        void noOffset_spawnsOnTheEntity() {
            Location at = spawnedAt("");
            assertEquals(10, at.getX());
            assertEquals(64, at.getY());
            assertEquals(10, at.getZ());
        }

        @Test
        void xyzOffset_isAddedToTheEntityLocation() {
            Location at = spawnedAt("offset: \"1,2,3\"");
            assertEquals(11, at.getX());
            assertEquals(66, at.getY());
            assertEquals(13, at.getZ());
        }

        @Test
        void offsetParts_areTrimmed() {
            Location at = spawnedAt("offset: \" 1 , 2.5 ,  -3 \"");
            assertEquals(11, at.getX());
            assertEquals(66.5, at.getY());
            assertEquals(7, at.getZ());
        }

        @Test
        void heightOffset_isAddedToOffsetY() {
            Location at = spawnedAt("offset: \"1,2,3\"\nheight-offset: 0.5");
            assertEquals(11, at.getX());
            assertEquals(66.5, at.getY());
            assertEquals(13, at.getZ());
        }

        @Test
        void heightOffsetAlone_shiftsOnlyY() {
            Location at = spawnedAt("height-offset: 2");
            assertEquals(10, at.getX());
            assertEquals(66, at.getY());
            assertEquals(10, at.getZ());
        }

        @Test
        void wrongPartCount_reportsAndFallsBackToZero() {
            Location at = spawnedAt("offset: \"1,2\"");
            assertEquals(64, at.getY());
            assertEquals(List.of("bettermodel effect: invalid offset '1,2', expected x,y,z."), env.errors);
        }

        @Test
        void nonNumeric_reportsAndFallsBackToZero() {
            Location at = spawnedAt("offset: \"a,b,c\"");
            assertEquals(10, at.getX());
            assertEquals(List.of("bettermodel effect: invalid offset 'a,b,c', expected x,y,z."), env.errors);
        }

        @Test
        void invalidOffset_stillAddsHeightOffset() {
            Location at = spawnedAt("offset: \"oops\"\nheight-offset: 1");
            assertEquals(65, at.getY());
            assertEquals(1, env.errors.size());
        }

        @Test
        void attachedModel_appliesOffsetOnlyWhenNonZero() {
            load("offset: \"0,0,0\"");
            effect.playEffectEntity(target(), NO_DATA);
            verify(model.tracker, never()).sourceEntity();

            org.mockito.Mockito.clearInvocations(model.tracker);
            load("offset: \"0,1,0\"");
            effect.playEffectEntity(target(), NO_DATA);

            verify(model.bone, times(2)).defaultPosition(any());
        }

        @Test
        void attachedModel_bonePositionIsOffsetMinusPassengerPosition() {
            when(model.sourceEntity.passengerPosition(any(org.joml.Vector3f.class)))
                .thenAnswer(inv -> inv.<org.joml.Vector3f>getArgument(0).set(0f, 2f, 0f));
            load("offset: \"1,0.5,-1\"");
            effect.playEffectEntity(target(), NO_DATA);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<java.util.function.Supplier<org.joml.Vector3f>> position = ArgumentCaptor.forClass(java.util.function.Supplier.class);
            verify(model.bone, atLeastOnce()).defaultPosition(position.capture());

            org.joml.Vector3f value = position.getValue().get();
            assertEquals(1f, value.x());
            assertEquals(-1.5f, value.y());
            assertEquals(-1f, value.z());
        }

        @Test
        void attachedModel_appliesOffsetBeforeTheFirstUpdate() {
            load("hide: true\noffset: \"0,1,0\"");
            effect.playEffectEntity(target(), NO_DATA);

            org.mockito.InOrder order = org.mockito.Mockito.inOrder(model.tracker, model.bone);
            order.verify(model.tracker).hideOption(EntityHideOption.DEFAULT);
            order.verify(model.bone).defaultPosition(any());
            order.verify(model.tracker).hideOption(EntityHideOption.DEFAULT);
        }
    }
}
