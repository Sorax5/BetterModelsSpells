package fr.phylisium.betterModelsSpells.effect;

import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.platform.PlatformPlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class PlayerAnimationEffectTest {
    private Env env;
    private Entities.FakeWorld world;
    private FakeModel limb;
    private PlayerAnimationEffect effect;

    @BeforeEach
    void setUp() {
        env = new Env();
        world = new Entities.FakeWorld();
        limb = new FakeModel();
        env.limb("steve", limb.renderer);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private PlayerAnimationEffect load(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        effect = new PlayerAnimationEffect();
        effect.loadFromConfiguration(config);
        return effect;
    }

    private Player player() {
        return Entities.player(world, 0, 0, 0);
    }

    @Nested
    class Targets {
        @Test
        void nonPlayerLivingEntity_isIgnoredSilently() throws Exception {
            load("animation: wave");
            LivingEntity zombie = Entities.living(world, 0, 0, 0);

            assertNull(effect.playEffectEntity(zombie, com.nisovin.magicspells.util.SpellData.NULL));

            assertTrue(env.errors.isEmpty());
            verify(limb.renderer, never()).getOrCreate(any(kr.toxicity.model.api.platform.PlatformEntity.class));
        }

        @Test
        void nonLivingEntity_isIgnoredSilently() throws Exception {
            load("animation: wave");
            Entity arrow = Entities.plain(world, 0, 0, 0);

            assertNull(effect.playEffectEntity(arrow, com.nisovin.magicspells.util.SpellData.NULL));
            assertTrue(env.errors.isEmpty());
        }
    }

    @Nested
    class Playing {
        @Test
        void defaults_useTheSteveLimbModel_playOnce_speedOne() throws Exception {
            load("animation: wave");
            Player player = player();

            assertNull(effect.playEffectEntity(player, com.nisovin.magicspells.util.SpellData.NULL));

            verify(limb.renderer).getOrCreate(same(env.adapted(player, PlatformPlayer.class)));
            var animate = limb.animateWithCallback("wave");
            assertEquals(AnimationIterator.Type.PLAY_ONCE, animate.modifier().type());
            assertEquals(1f, animate.modifier().speedValue());
            assertTrue(env.errors.isEmpty());
        }

        @Test
        void customModelAndSpeed() throws Exception {
            FakeModel alex = new FakeModel();
            env.limb("alex", alex.renderer);
            load("model: alex\nanimation: wave\nspeed: 3");

            effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL);

            assertEquals(3f, alex.animateWithCallback("wave").modifier().speedValue());
            verify(limb.renderer, never()).getOrCreate(any(kr.toxicity.model.api.platform.PlatformEntity.class));
        }

        @Test
        void theEndCallbackClosesTheTrackerOnTheMainThread() throws Exception {
            load("animation: wave");
            effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL);

            verify(limb.tracker, never()).close();
            limb.animateWithCallback("wave").onEnd().run();
            verify(limb.tracker, never()).close();
            assertEquals(1, env.syncTasks.size(), "close is hopped to the main thread");

            env.runSyncTasks();
            verify(limb.tracker).close();
        }

        @Test
        void trackerIsClosedOnReload() throws Exception {
            load("animation: wave");
            effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL);

            fr.phylisium.betterModelsSpells.util.TrackerRegistry.closeAll();

            verify(limb.tracker).close();
        }

        @Test
        void endCallbackAfterReload_doesNotCloseTwice() throws Exception {
            load("animation: wave");
            effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL);
            fr.phylisium.betterModelsSpells.util.TrackerRegistry.closeAll();

            limb.animateWithCallback("wave").onEnd().run();
            env.runSyncTasks();

            verify(limb.tracker, org.mockito.Mockito.times(1)).close();
        }

        @Test
        void alwaysReturnsNoCleanup() throws Exception {
            load("animation: wave");
            assertNull(effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL));
        }
    }

    @Nested
    class Failures {
        @Test
        void unknownLimbModel_reportsAndDoesNothing() throws Exception {
            load("model: ghost\nanimation: wave");

            assertNull(effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL));

            assertEquals(List.of("playeranimation effect: unknown player model 'ghost' (plugins/BetterModel/players, module.player-animation)."), env.errors);
            verify(limb.renderer, never()).getOrCreate(any(kr.toxicity.model.api.platform.PlatformEntity.class));
        }

        @Test
        void missingAnimationKey_reportsAndClosesTheTracker() throws Exception {
            load("model: steve");

            effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL);

            assertEquals(List.of("playeranimation effect: player model 'steve' has no animation 'null'."), env.errors);
            verify(limb.tracker).close();
            verify(limb.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
        }

        @Test
        void unknownAnimation_reportsAndClosesTheTracker() throws Exception {
            load("animation: nope");
            limb.withoutAnimations();

            effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL);

            assertEquals(List.of("playeranimation effect: player model 'steve' has no animation 'nope'."), env.errors);
            verify(limb.tracker).close();
        }
    }

    @Test
    void animateIsGivenTheTrackerCloseCallback() throws Exception {
        load("animation: wave");
        effect.playEffectEntity(player(), com.nisovin.magicspells.util.SpellData.NULL);

        ArgumentCaptor<Runnable> callback = ArgumentCaptor.forClass(Runnable.class);
        verify(limb.tracker).animate(eq("wave"), any(AnimationModifier.class), callback.capture());
        callback.getValue().run();
        env.runSyncTasks();
        verify(limb.tracker).close();
    }
}
