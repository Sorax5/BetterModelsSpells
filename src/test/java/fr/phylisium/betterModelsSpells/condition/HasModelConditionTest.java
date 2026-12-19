package fr.phylisium.betterModelsSpells.condition;

import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HasModelConditionTest {
    private Env env;
    private Entities.FakeWorld world;

    @BeforeEach
    void setUp() {
        env = new Env();
        world = new Entities.FakeWorld();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private HasModelCondition condition(String var) {
        HasModelCondition condition = new HasModelCondition();
        assertTrue(condition.initialize(var), "initialize always succeeds");
        return condition;
    }

    private LivingEntity entityWith(String... models) {
        LivingEntity entity = Entities.living(world, 0, 0, 0);
        EntityTrackerRegistry registry = mock(EntityTrackerRegistry.class);
        List<EntityTracker> trackers = new java.util.ArrayList<>();
        for (String name : models) {
            EntityTracker tracker = mock(EntityTracker.class);
            trackers.add(tracker);
            when(registry.tracker(name)).thenReturn(tracker);
        }
        when(registry.trackers()).thenReturn(trackers);
        env.registry(entity, registry);
        return entity;
    }

    @Nested
    class AnyModel {
        @Test
        void blankVariable_matchesAnyModel() {
            assertTrue(condition("").check(entityWith("dragon")));
        }

        @Test
        void whitespaceOnlyVariable_isBlank() {
            assertTrue(condition("   ").check(entityWith("dragon")));
        }

        @Test
        void registryWithoutTrackers_isFalse() {
            assertFalse(condition("").check(entityWith()));
        }

        @Test
        void noRegistry_isFalse() {
            assertFalse(condition("").check(Entities.living(world, 0, 0, 0)));
        }
    }

    @Nested
    class SpecificModel {
        @Test
        void matchesTheNamedModel() {
            assertTrue(condition("dragon").check(entityWith("dragon", "wolf")));
        }

        @Test
        void otherModels_doNotMatch() {
            assertFalse(condition("dragon").check(entityWith("wolf")));
        }

        @Test
        void variableIsTrimmed() {
            assertTrue(condition("  dragon  ").check(entityWith("dragon")));
        }

        @Test
        void noRegistry_isFalse() {
            assertFalse(condition("dragon").check(Entities.living(world, 0, 0, 0)));
        }

        @Test
        void modelNameIsCaseInsensitive() {
            assertTrue(condition("Dragon").check(entityWith("dragon")));
            assertTrue(condition("  DRAGON ").check(entityWith("dragon")));
            assertFalse(condition("Wolf").check(entityWith("dragon")));
        }
    }

    @Nested
    class Overloads {
        @Test
        void casterTargetOverload_checksTheTargetNotTheCaster() {
            LivingEntity caster = entityWith("dragon");
            LivingEntity target = Entities.living(world, 0, 0, 0);

            assertFalse(condition("dragon").check(caster, target));
            assertTrue(condition("dragon").check(target, caster));
        }

        @Test
        void locationOverload_isAlwaysFalse() {
            LivingEntity entity = entityWith("dragon");
            assertFalse(condition("dragon").check(entity, new Location(world.world, 0, 0, 0)));
            assertFalse(condition("").check(entity, new Location(world.world, 0, 0, 0)));
        }
    }
}
