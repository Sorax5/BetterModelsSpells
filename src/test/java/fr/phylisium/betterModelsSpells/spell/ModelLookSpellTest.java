package fr.phylisium.betterModelsSpells.spell;

import com.nisovin.magicspells.Spell;
import com.nisovin.magicspells.util.CastResult;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.config.ConfigDataUtil;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import fr.phylisium.betterModelsSpells.testsupport.SpellFixture;
import fr.phylisium.betterModelsSpells.util.ModelLook;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import kr.toxicity.model.api.tracker.TrackerUpdateAction;
import kr.toxicity.model.api.util.function.BonePredicate;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelLookSpellTest {
    private Env env;
    private Entities.FakeWorld world;
    private FakeModel model;
    private SpellFixture<ModelLookSpell> fixture;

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

    private ModelLookSpell spell(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        fixture = SpellFixture.of(ModelLookSpell.class, "look");
        fixture.set("model", ConfigDataUtil.getString(config, "model", null))
            .set("duration", ConfigDataUtil.getInteger(config, "duration", 0))
            .set("look", new ModelLook(config))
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

    private static SpellData data(LivingEntity target) {
        return SpellData.NULL.target(target);
    }

    @Test
    void appliesTheLookToTheModelOnTheTarget() throws Exception {
        ModelLookSpell spell = spell("glow: true\nenchant: true\ntint: \"#ff0000\"");

        CastResult result = spell.castAtEntity(data(wearing(model.tracker)));

        assertEquals(Spell.PostCastAction.HANDLE_NORMALLY, result.action());
        assertEquals(1, fixture.effectCalls.size());
        verify(model.tracker).update(TrackerUpdateAction.glow(true));
        verify(model.tracker).update(TrackerUpdateAction.enchant(true));
        verify(model.tracker).update(TrackerUpdateAction.tint(0xff0000));
        assertTrue(env.delayed.isEmpty(), "permanent without duration");
    }

    @Test
    void brightnessAndGlowColorAndHideBones() throws Exception {
        ModelLookSpell spell = spell("glow: true\nglow-color: \"#00ff00\"\nbrightness: 7\nhide-bones: [h_head]");

        spell.castAtEntity(data(wearing(model.tracker)));

        verify(model.tracker).update(TrackerUpdateAction.glowColor(0x00ff00));
        verify(model.tracker).update(TrackerUpdateAction.brightness(7, 7));
        verify(model.tracker).update(org.mockito.ArgumentMatchers.eq(TrackerUpdateAction.togglePart(false)), any(BonePredicate.class));
    }

    @Test
    void modelFilter_touchesOnlyThatModel() throws Exception {
        FakeModel other = new FakeModel();
        ModelLookSpell spell = spell("model: foo\nglow: true");

        spell.castAtEntity(data(wearing(model.tracker, other.tracker)));

        verify(model.tracker).update(TrackerUpdateAction.glow(true));
        verify(other.tracker, never()).update(any(TrackerUpdateAction.class));
    }

    @Test
    void withoutFilter_everyModelOnTheTargetChanges() throws Exception {
        FakeModel other = new FakeModel();
        ModelLookSpell spell = spell("glow: true");

        spell.castAtEntity(data(wearing(model.tracker, other.tracker)));

        verify(model.tracker).update(TrackerUpdateAction.glow(true));
        verify(other.tracker).update(TrackerUpdateAction.glow(true));
    }

    @Test
    void noMatchingModel_isNoTarget() throws Exception {
        ModelLookSpell spell = spell("model: nope\nglow: true");

        CastResult result = spell.castAtEntity(data(wearing(model.tracker)));

        assertEquals(SpellFixture.NO_TARGET, result.action());
        assertTrue(fixture.effectCalls.isEmpty());
        verify(model.tracker, never()).update(any(TrackerUpdateAction.class));
    }

    @Test
    void noModelAtAll_isNoTarget() throws Exception {
        ModelLookSpell spell = spell("glow: true");

        assertEquals(SpellFixture.NO_TARGET, spell.castAtEntity(data(Entities.living(world, 0, 0, 0))).action());
    }

    @Test
    void duration_restoresTheLookLater() throws Exception {
        ModelLookSpell spell = spell("glow: true\nenchant: true\ntint: \"#ff0000\"\nhide-bones: [h_head]\nduration: 60");
        spell.castAtEntity(data(wearing(model.tracker)));

        assertEquals(1, env.delayed.size());
        assertEquals(60, env.delayed.get(0).ticks());
        verify(model.tracker, never()).update(TrackerUpdateAction.previousTint());

        env.runDelayed();

        verify(model.tracker).update(TrackerUpdateAction.previousTint());
        verify(model.tracker).update(TrackerUpdateAction.glow(false));
        verify(model.tracker).update(TrackerUpdateAction.enchant(false));
        verify(model.tracker).update(org.mockito.ArgumentMatchers.eq(TrackerUpdateAction.togglePart(true)), any(BonePredicate.class));
    }

    @Test
    void restore_onlyUndoesWhatWasApplied() throws Exception {
        ModelLookSpell spell = spell("glow: true\nduration: 10");
        spell.castAtEntity(data(wearing(model.tracker)));

        env.runDelayed();

        verify(model.tracker).update(TrackerUpdateAction.glow(false));
        verify(model.tracker, never()).update(TrackerUpdateAction.previousTint());
        verify(model.tracker, never()).update(TrackerUpdateAction.enchant(false));
    }

    @Test
    void restore_skipsAClosedTracker() throws Exception {
        ModelLookSpell spell = spell("glow: true\nduration: 10");
        spell.castAtEntity(data(wearing(model.tracker)));
        when(model.tracker.isClosed()).thenReturn(true);

        env.runDelayed();

        verify(model.tracker, never()).update(TrackerUpdateAction.glow(false));
    }

    @Test
    void restore_leavesBrightnessAlone() throws Exception {
        ModelLookSpell spell = spell("brightness: 5\nduration: 10");
        spell.castAtEntity(data(wearing(model.tracker)));

        env.runDelayed();

        verify(model.tracker).update(TrackerUpdateAction.brightness(5, 5));
    }

    @Test
    void cast_withTheTargetedEntity() throws Exception {
        ModelLookSpell spell = spell("glow: true");
        LivingEntity target = wearing(model.tracker);
        fixture.targeting = d -> new com.nisovin.magicspells.util.TargetInfo<>(target, d.target(target), false);

        CastResult result = spell.cast(SpellData.NULL.caster(Entities.living(world, 0, 0, 0)));

        assertEquals(Spell.PostCastAction.HANDLE_NORMALLY, result.action());
        verify(model.tracker).update(TrackerUpdateAction.glow(true));
    }
}
