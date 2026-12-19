package fr.phylisium.betterModelsSpells.util;

import com.nisovin.magicspells.util.SpellData;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.platform.PlatformLivingEntity;
import kr.toxicity.model.api.platform.PlatformPlayer;
import kr.toxicity.model.api.tracker.EntityHideOption;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.TrackerModifier;
import kr.toxicity.model.api.tracker.TrackerUpdateAction;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

class ModelDisguiseTest {
    private static final String OWNER = "Spell 'x'";

    private Env env;
    private Entities.FakeWorld world;
    private FakeModel model;

    @BeforeEach
    void setUp() {
        env = new Env();
        world = new Entities.FakeWorld();
        model = new FakeModel();
        env.model("foo", model.renderer);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private ModelDisguise disguise(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return new ModelDisguise(config);
    }

    private LivingEntity target() {
        return Entities.living(world, 0, 0, 0);
    }

    @Nested
    class ModelName {
        @Test
        void set_isReturnedWithoutError() throws Exception {
            assertEquals("foo", disguise("model: foo").model(SpellData.NULL, OWNER));
            assertTrue(env.errors.isEmpty());
        }

        @Test
        void missing_reportsWithTheOwnerAndReturnsNull() throws Exception {
            assertNull(disguise("{}").model(SpellData.NULL, OWNER));
            assertEquals(List.of("Spell 'x': no 'model' set."), env.errors);
        }
    }

    @Nested
    class Apply {
        @Test
        void missingModel_returnsNull() throws Exception {
            assertNull(disguise("{}").apply(target(), SpellData.NULL, OWNER));
            assertEquals(List.of("Spell 'x': no 'model' set."), env.errors);
        }

        @Test
        void unknownModel_reportsAndReturnsNull() throws Exception {
            assertNull(disguise("model: nope").apply(target(), SpellData.NULL, OWNER));
            assertEquals(List.of("Spell 'x': unknown model 'nope'."), env.errors);
        }

        @Test
        void livingEntity_getsATrackerViaGetOrCreate() throws Exception {
            LivingEntity entity = target();

            EntityTracker tracker = disguise("model: foo").apply(entity, SpellData.NULL, OWNER);

            assertSame(model.tracker, tracker);
            verify(model.renderer).getOrCreate(same(env.adapted(entity, PlatformLivingEntity.class)), eq(TrackerModifier.DEFAULT), any());
        }

        @Test
        void player_isAdaptedAsAPlayer() throws Exception {
            Player player = Entities.player(world, 0, 0, 0);

            disguise("model: foo").apply(player, SpellData.NULL, OWNER);

            verify(model.renderer).getOrCreate(same(env.adapted(player, PlatformPlayer.class)), eq(TrackerModifier.DEFAULT), any());
        }

        @Test
        void noAnimation_returnsTheTrackerWithoutAnimating() throws Exception {
            assertSame(model.tracker, disguise("model: foo").apply(target(), SpellData.NULL, OWNER));
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class));
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
        }

        @Test
        void lookIsApplied() throws Exception {
            disguise("model: foo\nglow: true").apply(target(), SpellData.NULL, OWNER);
            verify(model.tracker).update(TrackerUpdateAction.glow(true));
        }
    }

    @Nested
    class HidingTheEntity {
        @Test
        void defaults_disguiseAndHideTrue_leaveTheHideOptionAlone() throws Exception {
            disguise("model: foo").apply(target(), SpellData.NULL, OWNER);
            verify(model.tracker, never()).hideOption(any());
        }

        @Test
        void disguiseFalse_keepsTheEntityVisible_setOnInitAndAfterwards() throws Exception {
            disguise("model: foo\ndisguise: false").apply(target(), SpellData.NULL, OWNER);
            verify(model.tracker, times(2)).hideOption(EntityHideOption.FALSE);
        }

        @Test
        void hideFalse_keepsTheEntityVisible() throws Exception {
            disguise("model: foo\nhide: false").apply(target(), SpellData.NULL, OWNER);
            verify(model.tracker, times(2)).hideOption(EntityHideOption.FALSE);
        }

        @Test
        void bothFalse_keepsTheEntityVisible() throws Exception {
            disguise("model: foo\nhide: false\ndisguise: false").apply(target(), SpellData.NULL, OWNER);
            verify(model.tracker, times(2)).hideOption(EntityHideOption.FALSE);
        }

        @Test
        void hideOptionNeverBecomesDefaultExplicitly() throws Exception {
            disguise("model: foo\nhide: true\ndisguise: true").apply(target(), SpellData.NULL, OWNER);
            verify(model.tracker, never()).hideOption(EntityHideOption.DEFAULT);
        }
    }

    @Nested
    class Animating {
        @Test
        void playsOnceAtSpeedOneByDefault_withoutEndCallback() throws Exception {
            EntityTracker tracker = disguise("model: foo\nanimation: dance").apply(target(), SpellData.NULL, OWNER);

            assertSame(model.tracker, tracker);
            AnimationModifier modifier = model.animateModifier("dance");
            assertEquals(AnimationIterator.Type.PLAY_ONCE, modifier.type());
            assertEquals(1f, modifier.speedValue());
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
        }

        @Test
        void loopAndSpeed() throws Exception {
            disguise("model: foo\nanimation: dance\nloop: true\nspeed: 1.5").apply(target(), SpellData.NULL, OWNER);

            AnimationModifier modifier = model.animateModifier("dance");
            assertEquals(AnimationIterator.Type.LOOP, modifier.type());
            assertEquals(1.5f, modifier.speedValue());
        }

        @Test
        void unknownAnimation_reportsReturnsNull_andClosesTheTracker() throws Exception {
            model.withoutAnimations();

            assertNull(disguise("model: foo\nanimation: nope").apply(target(), SpellData.NULL, OWNER));

            assertEquals(List.of("Spell 'x': model 'foo' has no animation 'nope'."), env.errors);
            verify(model.tracker, times(1)).close();
        }

        @Test
        void successfulApply_keepsTheTrackerOpenAndRegistered() throws Exception {
            EntityTracker tracker = disguise("model: foo\nanimation: dance").apply(target(), SpellData.NULL, OWNER);

            verify(model.tracker, never()).close();
            assertTrue(fr.phylisium.betterModelsSpells.util.TrackerRegistry.isTracked(tracker));
        }
    }

    @Nested
    class Adapt {
        @Test
        void player_usesThePlayerOverload() {
            Player player = Entities.player(world, 0, 0, 0);
            PlatformEntity adapted = ModelDisguise.adapt(player);
            assertSame(env.adapted(player, PlatformPlayer.class), adapted);
        }

        @Test
        void otherLivingEntity_usesTheLivingEntityOverload() {
            LivingEntity entity = target();
            PlatformEntity adapted = ModelDisguise.adapt(entity);
            assertSame(env.adapted(entity, PlatformLivingEntity.class), adapted);
        }
    }
}
