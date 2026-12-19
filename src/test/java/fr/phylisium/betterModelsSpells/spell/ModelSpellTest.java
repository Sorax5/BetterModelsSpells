package fr.phylisium.betterModelsSpells.spell;

import com.nisovin.magicspells.Spell;
import com.nisovin.magicspells.util.CastResult;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.TargetInfo;
import com.nisovin.magicspells.util.config.ConfigDataUtil;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import fr.phylisium.betterModelsSpells.testsupport.SpellFixture;
import fr.phylisium.betterModelsSpells.util.ModelDisguise;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.mount.MountController;
import kr.toxicity.model.api.nms.HitBox;
import kr.toxicity.model.api.platform.PlatformPlayer;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelSpellTest {
    private Env env;
    private Entities.FakeWorld world;
    private FakeModel model;
    private SpellFixture<ModelSpell> fixture;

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

    private ModelSpell spell(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        fixture = SpellFixture.of(ModelSpell.class, "test");
        fixture.set("duration", ConfigDataUtil.getInteger(config, "duration", 0))
            .set("remove", ConfigDataUtil.getBoolean(config, "remove", false))
            .set("mount", ConfigDataUtil.getBoolean(config, "mount", false))
            .set("disguise", new ModelDisguise(config))
            .targetSelf(ConfigDataUtil.getBoolean(config, "target-self", false));
        return fixture.spell;
    }

    private LivingEntity living() {
        return Entities.living(world, 0, 0, 0);
    }

    private static SpellData data(LivingEntity caster, LivingEntity target) {
        SpellData data = SpellData.NULL;
        if (caster != null) data = data.caster(caster);
        if (target != null) data = data.target(target);
        return data;
    }

    private static void assertSuccess(CastResult result, LivingEntity expectedTarget) {
        assertEquals(Spell.PostCastAction.HANDLE_NORMALLY, result.action());
        assertSame(expectedTarget, result.data().target());
    }

    private void assertNoTarget(CastResult result) {
        assertEquals(SpellFixture.NO_TARGET, result.action());
        assertEquals(1, fixture.noTargetCalls.size());
        assertTrue(fixture.effectCalls.isEmpty(), "no spell effects on failure");
    }

    @Nested
    class Cast {
        @Test
        void foundTarget_isDisguisedAndEffectsPlay() throws Exception {
            ModelSpell spell = spell("model: foo");
            LivingEntity caster = living();
            LivingEntity target = living();
            fixture.targeting = d -> new TargetInfo<>(target, d.target(target), false);

            CastResult result = spell.cast(data(caster, null));

            assertSuccess(result, target);
            assertEquals(1, fixture.effectCalls.size());
            model.verifyGetOrCreate(org.mockito.Mockito.times(1));
        }

        @Test
        void noTarget_withTargetSelfInValidTargets_fallsBackToTheCaster() throws Exception {
            ModelSpell spell = spell("model: foo");
            when(fixture.validTargets.canTargetSelf()).thenReturn(true);
            LivingEntity caster = living();

            CastResult result = spell.cast(data(caster, null));

            assertSuccess(result, caster);
        }

        @Test
        void noTarget_withTargetSelfOption_fallsBackToTheCaster() throws Exception {
            ModelSpell spell = spell("model: foo\ntarget-self: true");
            LivingEntity caster = living();

            assertSuccess(spell.cast(data(caster, null)), caster);
        }

        @Test
        void noTarget_noSelfTargeting_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo");

            assertNoTarget(spell.cast(data(living(), null)));
        }

        @Test
        void noTarget_noCasterEvenWithTargetSelf_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\ntarget-self: true");
            when(fixture.validTargets.canTargetSelf()).thenReturn(true);

            assertNoTarget(spell.cast(SpellData.NULL));
        }
    }

    @Nested
    class CastAtEntityApply {
        @Test
        void disguisesTheTarget_andReturnsHandleNormally() throws Exception {
            ModelSpell spell = spell("model: foo");
            LivingEntity target = living();

            CastResult result = spell.castAtEntity(data(living(), target));

            assertSuccess(result, target);
            assertEquals(List.of(result.data()), fixture.effectCalls);
        }

        @Test
        void withoutTarget_andNoSelfTargeting_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo");

            assertNoTarget(spell.castAtEntity(data(living(), null)));
            model.verifyGetOrCreate(never());
        }

        @Test
        void withoutTarget_withSelfTargeting_usesTheCasterAsTarget() throws Exception {
            ModelSpell spell = spell("model: foo\ntarget-self: true");
            LivingEntity caster = living();

            CastResult result = spell.castAtEntity(data(caster, null));

            assertSuccess(result, caster);
            assertSame(caster, fixture.effectCalls.get(0).target());
        }

        @Test
        void withoutTarget_validTargetListSelf_usesTheCasterAsTarget() throws Exception {
            ModelSpell spell = spell("model: foo");
            when(fixture.validTargets.canTargetSelf()).thenReturn(true);
            LivingEntity caster = living();

            assertSuccess(spell.castAtEntity(data(caster, null)), caster);
        }

        @Test
        void withoutTargetAndCaster_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\ntarget-self: true");

            assertNoTarget(spell.castAtEntity(SpellData.NULL));
        }

        @Test
        void applyFailure_unknownModel_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: nope");

            assertNoTarget(spell.castAtEntity(data(living(), living())));
            assertEquals(List.of("ModelSpell 'test': unknown model 'nope'."), env.errors);
        }

        @Test
        void applyFailure_missingModel_isNoTarget() throws Exception {
            ModelSpell spell = spell("{}");

            assertNoTarget(spell.castAtEntity(data(living(), living())));
            assertEquals(List.of("ModelSpell 'test': no 'model' set."), env.errors);
        }

        @Test
        void applyFailure_unknownAnimation_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nanimation: nope");
            model.withoutAnimations();

            assertNoTarget(spell.castAtEntity(data(living(), living())));
        }

        @Test
        void noDuration_schedulesNothing() throws Exception {
            ModelSpell spell = spell("model: foo");
            spell.castAtEntity(data(living(), living()));

            assertTrue(env.delayed.isEmpty());
            verify(model.tracker, never()).close();
        }

        @Test
        void positiveDuration_closesTheTrackerAfterwards() throws Exception {
            ModelSpell spell = spell("model: foo\nduration: 100");
            spell.castAtEntity(data(living(), living()));

            assertEquals(1, env.delayed.size());
            assertEquals(100, env.delayed.get(0).ticks());
            verify(model.tracker, never()).close();

            env.runDelayed();
            verify(model.tracker).close();
        }

        @Test
        void failedApply_schedulesNothingEvenWithDuration() throws Exception {
            ModelSpell spell = spell("model: nope\nduration: 100");
            spell.castAtEntity(data(living(), living()));
            assertTrue(env.delayed.isEmpty());
        }

        @Test
        void animationOptionsReachTheTracker() throws Exception {
            ModelSpell spell = spell("model: foo\nanimation: dance\nloop: true");
            spell.castAtEntity(data(living(), living()));

            model.animateModifier("dance");
        }
    }

    @Nested
    class Remove {
        private EntityTrackerRegistry registryFor(LivingEntity target) {
            EntityTrackerRegistry registry = mock(EntityTrackerRegistry.class);
            env.registry(target, registry);
            return registry;
        }

        @Test
        void removesTheModelFromTheTargetsRegistry() throws Exception {
            ModelSpell spell = spell("model: foo\nremove: true");
            LivingEntity target = living();
            EntityTrackerRegistry registry = registryFor(target);
            when(registry.remove("foo")).thenReturn(true);

            CastResult result = spell.castAtEntity(data(living(), target));

            assertSuccess(result, target);
            verify(registry).remove("foo");
            model.verifyGetOrCreate(never());
        }

        @Test
        void registryReportsNothingRemoved_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nremove: true");
            LivingEntity target = living();
            registryFor(target);

            assertNoTarget(spell.castAtEntity(data(living(), target)));
        }

        @Test
        void noRegistry_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nremove: true");

            assertNoTarget(spell.castAtEntity(data(living(), living())));
        }

        @Test
        void noModelConfigured_isNoTarget_andReported() throws Exception {
            ModelSpell spell = spell("remove: true");
            LivingEntity target = living();
            EntityTrackerRegistry registry = registryFor(target);

            assertNoTarget(spell.castAtEntity(data(living(), target)));
            assertEquals(List.of("ModelSpell 'test': no 'model' set."), env.errors);
            verify(registry, never()).remove(anyString());
        }

        @Test
        void removeWinsOverMount() throws Exception {
            ModelSpell spell = spell("model: foo\nremove: true\nmount: true");
            LivingEntity target = living();
            EntityTrackerRegistry registry = registryFor(target);
            when(registry.remove("foo")).thenReturn(true);

            assertSuccess(spell.castAtEntity(data(living(), target)), target);
            verify(registry, never()).tracker(anyString());
        }
    }

    @Test
    void disguiseTrackerIsClosedOnReload() throws Exception {
        ModelSpell spell = spell("model: foo");
        spell.castAtEntity(data(living(), living()));

        fr.phylisium.betterModelsSpells.util.TrackerRegistry.closeAll();

        verify(model.tracker, times(1)).close();
    }

    @Test
    void disguiseDurationAfterReload_doesNotCloseTwice() throws Exception {
        ModelSpell spell = spell("model: foo\nduration: 40");
        spell.castAtEntity(data(living(), living()));

        fr.phylisium.betterModelsSpells.util.TrackerRegistry.closeAll();
        env.runDelayed();

        verify(model.tracker, times(1)).close();
    }

    @Nested
    class Mount {
        private final RenderedBone noHitBox = mock(RenderedBone.class);
        private final RenderedBone cannotMount = mock(RenderedBone.class);
        private final RenderedBone firstSeat = mock(RenderedBone.class);
        private final RenderedBone secondSeat = mock(RenderedBone.class);
        private final HitBox cannotMountBox = mock(HitBox.class);
        private final HitBox firstSeatBox = mock(HitBox.class);
        private final HitBox secondSeatBox = mock(HitBox.class);

        private EntityTrackerRegistry registryWithSeats(LivingEntity target, boolean withSeats) {
            MountController no = mock(MountController.class);
            MountController yes = mock(MountController.class);
            when(no.canMount()).thenReturn(false);
            when(yes.canMount()).thenReturn(true);
            when(cannotMountBox.mountController()).thenReturn(no);
            when(firstSeatBox.mountController()).thenReturn(yes);
            when(secondSeatBox.mountController()).thenReturn(yes);
            when(cannotMount.getHitBox()).thenReturn(cannotMountBox);
            when(firstSeat.getHitBox()).thenReturn(firstSeatBox);
            when(secondSeat.getHitBox()).thenReturn(secondSeatBox);

            List<RenderedBone> bones = withSeats
                ? List.of(noHitBox, cannotMount, firstSeat, secondSeat)
                : List.of(noHitBox, cannotMount);
            when(model.tracker.bone(org.mockito.ArgumentMatchers.<Predicate<RenderedBone>>any())).thenAnswer(inv ->
                bones.stream().filter(inv.<Predicate<RenderedBone>>getArgument(0)).findFirst().orElse(null));

            EntityTrackerRegistry registry = mock(EntityTrackerRegistry.class);
            when(registry.tracker("foo")).thenReturn(model.tracker);
            env.registry(target, registry);
            return registry;
        }

        @Test
        void seatsTheCasterOnTheFirstBoneThatCanMount() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true");
            Player caster = Entities.player(world, 0, 0, 0);
            LivingEntity target = living();
            registryWithSeats(target, true);

            CastResult result = spell.castAtEntity(data(caster, target));

            assertSuccess(result, target);
            verify(firstSeatBox).mount(env.adapted(caster, PlatformPlayer.class));
            verify(secondSeatBox, never()).mount(any());
            verify(cannotMountBox, never()).mount(any());
            assertEquals(1, fixture.effectCalls.size());
        }

        @Test
        void noSeat_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true");
            LivingEntity target = living();
            registryWithSeats(target, false);

            assertNoTarget(spell.castAtEntity(data(living(), target)));
        }

        @Test
        void noTrackerForTheModel_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true");
            LivingEntity target = living();
            env.registry(target, mock(EntityTrackerRegistry.class));

            assertNoTarget(spell.castAtEntity(data(living(), target)));
        }

        @Test
        void noRegistry_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true");

            assertNoTarget(spell.castAtEntity(data(living(), living())));
        }

        @Test
        void casterMountingOnItself_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true\ntarget-self: true");
            LivingEntity caster = living();
            registryWithSeats(caster, true);

            assertNoTarget(spell.castAtEntity(data(caster, caster)));
            verify(firstSeatBox, never()).mount(any());
        }

        @Test
        void withoutCaster_isNoTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true");
            LivingEntity target = living();
            registryWithSeats(target, true);

            assertNoTarget(spell.castAtEntity(data(null, target)));
            verify(firstSeatBox, never()).mount(any());
        }

        @Test
        void missingModel_isNoTarget_andReported() throws Exception {
            ModelSpell spell = spell("mount: true");
            LivingEntity target = living();
            registryWithSeats(target, true);

            assertNoTarget(spell.castAtEntity(data(living(), target)));
            assertEquals(List.of("ModelSpell 'test': no 'model' set."), env.errors);
        }

        @Test
        void mountDoesNotDisguiseTheTarget() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true");
            LivingEntity target = living();
            registryWithSeats(target, true);

            spell.castAtEntity(data(living(), target));

            model.verifyGetOrCreate(never());
            assertTrue(env.delayed.isEmpty(), "no duration: nothing scheduled");
        }

        @Test
        void positiveDuration_dismountsTheCasterAndRemovesTheModelAtTheDeadline() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true\nduration: 80");
            Player caster = Entities.player(world, 0, 0, 0);
            LivingEntity target = living();
            registryWithSeats(target, true);

            spell.castAtEntity(data(caster, target));

            assertEquals(1, env.delayed.size());
            assertEquals(80, env.delayed.get(0).ticks());
            verify(firstSeatBox, never()).dismount(any());
            verify(model.tracker, never()).close();

            env.runDelayed();

            verify(firstSeatBox).dismount(env.adapted(caster, PlatformPlayer.class));
            verify(model.tracker).close();
        }

        @Test
        void positiveDuration_doesNotCloseATrackerAlreadyClosed() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true\nduration: 80");
            LivingEntity target = living();
            registryWithSeats(target, true);
            spell.castAtEntity(data(Entities.player(world, 0, 0, 0), target));
            when(model.tracker.isClosed()).thenReturn(true);

            env.runDelayed();

            verify(model.tracker, never()).close();
        }

        @Test
        void noDuration_neverSchedulesAnything() throws Exception {
            ModelSpell spell = spell("model: foo\nmount: true");
            LivingEntity target = living();
            registryWithSeats(target, true);

            spell.castAtEntity(data(living(), target));

            assertTrue(env.delayed.isEmpty());
        }
    }
}
