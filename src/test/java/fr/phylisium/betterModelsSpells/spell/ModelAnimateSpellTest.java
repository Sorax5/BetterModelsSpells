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
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelAnimateSpellTest {
    private Env env;
    private Entities.FakeWorld world;
    private FakeModel model;
    private SpellFixture<ModelAnimateSpell> fixture;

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

    private ModelAnimateSpell spell(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        fixture = SpellFixture.of(ModelAnimateSpell.class, "anim");
        fixture.set("animation", ConfigDataUtil.getString(config, "animation", null))
            .set("model", ConfigDataUtil.getString(config, "model", null))
            .set("speed", ConfigDataUtil.getFloat(config, "speed", 1))
            .set("loop", ConfigDataUtil.getBoolean(config, "loop", false))
            .set("stop", ConfigDataUtil.getBoolean(config, "stop", false))
            .targetSelf(ConfigDataUtil.getBoolean(config, "target-self", false));
        return fixture.spell;
    }

    private LivingEntity wearing(EntityTracker... trackers) {
        LivingEntity target = Entities.living(world, 0, 0, 0);
        EntityTrackerRegistry registry = mock(EntityTrackerRegistry.class);
        when(registry.trackers()).thenReturn(List.of(trackers));
        if (trackers.length > 0) when(registry.tracker("foo")).thenReturn(trackers[0]);
        env.registry(target, registry);
        return target;
    }

    private static SpellData data(LivingEntity caster, LivingEntity target) {
        SpellData data = SpellData.NULL;
        if (caster != null) data = data.caster(caster);
        if (target != null) data = data.target(target);
        return data;
    }

    private void assertSuccess(CastResult result) {
        assertEquals(Spell.PostCastAction.HANDLE_NORMALLY, result.action());
        assertEquals(1, fixture.effectCalls.size());
    }

    private void assertNoTarget(CastResult result) {
        assertEquals(SpellFixture.NO_TARGET, result.action());
        assertEquals(1, fixture.noTargetCalls.size());
        assertTrue(fixture.effectCalls.isEmpty());
    }

    @Test
    void playsTheAnimationOncePlayOnceAtSpeedOne_byDefault() throws Exception {
        ModelAnimateSpell spell = spell("animation: attack");

        assertSuccess(spell.castAtEntity(data(Entities.living(world, 0, 0, 0), wearing(model.tracker))));

        AnimationModifier modifier = model.animateModifier("attack");
        assertEquals(AnimationIterator.Type.PLAY_ONCE, modifier.type());
        assertEquals(1f, modifier.speedValue());
    }

    @Test
    void loopAndSpeed() throws Exception {
        ModelAnimateSpell spell = spell("animation: idle\nloop: true\nspeed: 2");

        spell.castAtEntity(data(null, wearing(model.tracker)));

        AnimationModifier modifier = model.animateModifier("idle");
        assertEquals(AnimationIterator.Type.LOOP, modifier.type());
        assertEquals(2f, modifier.speedValue());
    }

    @Test
    void withoutModelFilter_everyTrackerOnTheEntityPlays() throws Exception {
        FakeModel other = new FakeModel();
        ModelAnimateSpell spell = spell("animation: attack");

        assertSuccess(spell.castAtEntity(data(null, wearing(model.tracker, other.tracker))));

        verify(model.tracker).animate(anyString(), any(AnimationModifier.class));
        verify(other.tracker).animate(anyString(), any(AnimationModifier.class));
    }

    @Test
    void modelFilter_plays_onThatModelOnly_caseInsensitively() throws Exception {
        FakeModel other = new FakeModel();
        ModelAnimateSpell spell = spell("animation: attack\nmodel: FOO");

        assertSuccess(spell.castAtEntity(data(null, wearing(model.tracker, other.tracker))));

        verify(other.tracker, never()).animate(anyString(), any(AnimationModifier.class));
        verify(model.tracker).animate(anyString(), any(AnimationModifier.class));
    }

    @Test
    void modelFilter_notWorn_isNoTarget() throws Exception {
        ModelAnimateSpell spell = spell("animation: attack\nmodel: nope");

        assertNoTarget(spell.castAtEntity(data(null, wearing(model.tracker))));
        verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class));
    }

    @Test
    void noModelOnTheTarget_isNoTarget() throws Exception {
        ModelAnimateSpell spell = spell("animation: attack");

        assertNoTarget(spell.castAtEntity(data(null, Entities.living(world, 0, 0, 0))));
    }

    @Test
    void animationUnknownToTheModel_isNoTarget() throws Exception {
        model.withoutAnimations();
        ModelAnimateSpell spell = spell("animation: nope");

        assertNoTarget(spell.castAtEntity(data(null, wearing(model.tracker))));
    }

    @Test
    void stop_stopsThatAnimationInsteadOfPlaying() throws Exception {
        when(model.tracker.stopAnimation("attack")).thenReturn(true);
        ModelAnimateSpell spell = spell("animation: attack\nstop: true");

        assertSuccess(spell.castAtEntity(data(null, wearing(model.tracker))));

        verify(model.tracker).stopAnimation("attack");
        verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class));
    }

    @Test
    void stop_whenNothingRuns_isNoTarget() throws Exception {
        ModelAnimateSpell spell = spell("animation: attack\nstop: true");

        assertNoTarget(spell.castAtEntity(data(null, wearing(model.tracker))));
    }

    @Test
    void missingAnimationKey_isReportedAndNoTarget() throws Exception {
        ModelAnimateSpell spell = spell("model: foo");

        assertNoTarget(spell.castAtEntity(data(null, wearing(model.tracker))));
        assertEquals(List.of("ModelAnimateSpell 'anim': no 'animation' set."), env.errors);
    }

    @Test
    void cast_usesTheTargetedEntity() throws Exception {
        ModelAnimateSpell spell = spell("animation: attack");
        LivingEntity target = wearing(model.tracker);
        fixture.targeting = d -> new TargetInfo<>(target, d.target(target), false);

        CastResult result = spell.cast(data(Entities.living(world, 0, 0, 0), null));

        assertSuccess(result);
        assertSame(target, result.data().target());
    }

    @Test
    void cast_withoutTarget_isNoTarget() throws Exception {
        ModelAnimateSpell spell = spell("animation: attack");

        assertNoTarget(spell.cast(data(Entities.living(world, 0, 0, 0), null)));
    }

    @Test
    void targetSelf_fallsBackToTheCaster() throws Exception {
        ModelAnimateSpell spell = spell("animation: attack\ntarget-self: true");
        LivingEntity caster = wearing(model.tracker);

        CastResult result = spell.cast(data(caster, null));

        assertSuccess(result);
        assertSame(caster, result.data().target());
    }

    @Test
    void castAtEntity_withoutTarget_isNoTarget() throws Exception {
        ModelAnimateSpell spell = spell("animation: attack");

        assertNoTarget(spell.castAtEntity(data(Entities.living(world, 0, 0, 0), null)));
    }
}
