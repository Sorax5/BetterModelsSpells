package fr.phylisium.betterModelsSpells.spell;

import com.nisovin.magicspells.util.SpellData;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import fr.phylisium.betterModelsSpells.testsupport.SpellFixture;
import fr.phylisium.betterModelsSpells.util.ModelDisguise;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class ModelBuffSpellTest {
    private Env env;
    private Entities.FakeWorld world;
    private FakeModel model;
    private ModelBuffSpell spell;

    @BeforeEach
    void setUp() throws Exception {
        env = new Env();
        world = new Entities.FakeWorld();
        model = new FakeModel();
        env.model("foo", model.renderer);
        spell = spell("model: foo");
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private ModelBuffSpell spell(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return SpellFixture.of(ModelBuffSpell.class, "buff")
            .set("trackers", new HashMap<>())
            .set("disguise", new ModelDisguise(config))
            .spell;
    }

    private LivingEntity living() {
        return Entities.living(world, 0, 0, 0);
    }

    private static SpellData targeting(LivingEntity target) {
        return SpellData.NULL.target(target);
    }

    @Test
    void castBuff_wearsTheModel_andRemembersTheTracker() {
        LivingEntity target = living();

        assertTrue(spell.castBuff(targeting(target)));

        assertTrue(spell.isActive(target));
        assertEquals(Set.of(target.getUniqueId()), Set.copyOf(spell.getActiveEntities()));
        model.verifyGetOrCreate(times(1));
    }

    @Test
    void castBuff_withoutTarget_returnsFalseWithoutTouchingBetterModel() {
        assertFalse(spell.castBuff(SpellData.NULL));

        assertTrue(spell.getActiveEntities().isEmpty());
        model.verifyGetOrCreate(never());
        assertTrue(env.errors.isEmpty());
    }

    @Test
    void trackerIsClosedOnReload() {
        spell.castBuff(targeting(living()));

        fr.phylisium.betterModelsSpells.util.TrackerRegistry.closeAll();

        verify(model.tracker, times(1)).close();
    }

    @Test
    void isActive_isFalseForOtherEntities() {
        spell.castBuff(targeting(living()));
        assertFalse(spell.isActive(living()));
    }

    @Test
    void castBuff_failure_returnsFalseAndStoresNothing() throws Exception {
        ModelBuffSpell broken = spell("model: nope");
        LivingEntity target = living();

        assertFalse(broken.castBuff(targeting(target)));

        assertFalse(broken.isActive(target));
        assertTrue(broken.getActiveEntities().isEmpty());
        assertEquals(List.of("ModelBuffSpell 'buff': unknown model 'nope'."), env.errors);
    }

    @Test
    void castBuff_missingModel_reportsWithTheSpellName() throws Exception {
        ModelBuffSpell broken = spell("{}");

        assertFalse(broken.castBuff(targeting(living())));
        assertEquals(List.of("ModelBuffSpell 'buff': no 'model' set."), env.errors);
    }

    @Test
    void castBuff_unknownAnimation_returnsFalse() throws Exception {
        ModelBuffSpell animated = spell("model: foo\nanimation: nope");
        model.withoutAnimations();

        assertFalse(animated.castBuff(targeting(living())));
    }

    @Test
    void turnOffBuff_closesTheTrackerAndForgetsTheEntity() {
        LivingEntity target = living();
        spell.castBuff(targeting(target));

        spell.turnOffBuff(target);

        verify(model.tracker).close();
        assertFalse(spell.isActive(target));
        assertTrue(spell.getActiveEntities().isEmpty());
    }

    @Test
    void turnOffBuff_twice_closesOnce() {
        LivingEntity target = living();
        spell.castBuff(targeting(target));

        spell.turnOffBuff(target);
        spell.turnOffBuff(target);

        verify(model.tracker, times(1)).close();
    }

    @Test
    void turnOffBuff_forAnEntityWithoutTheBuff_isANoOp() {
        spell.turnOffBuff(living());
        verify(model.tracker, never()).close();
    }

    @Test
    void severalEntitiesAreTrackedIndependently() {
        LivingEntity a = living();
        LivingEntity b = living();
        spell.castBuff(targeting(a));
        spell.castBuff(targeting(b));

        spell.turnOffBuff(a);

        assertFalse(spell.isActive(a));
        assertTrue(spell.isActive(b));
        assertEquals(Set.of(b.getUniqueId()), Set.copyOf(spell.getActiveEntities()));
    }
}
