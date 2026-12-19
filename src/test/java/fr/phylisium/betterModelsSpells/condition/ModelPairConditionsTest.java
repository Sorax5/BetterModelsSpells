package fr.phylisium.betterModelsSpells.condition;

import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.RunningAnimation;
import kr.toxicity.model.api.bone.BoneName;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelPairConditionsTest {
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

    private RenderedBone bone(String name, String animation) {
        RenderedBone bone = mock(RenderedBone.class);
        BoneName boneName = BoneName.of(name);
        RunningAnimation running = animation == null ? null : new RunningAnimation(animation, AnimationIterator.Type.LOOP);
        when(bone.name()).thenReturn(boneName);
        when(bone.runningAnimation()).thenReturn(running);
        return bone;
    }

    @SuppressWarnings("unchecked")
    private LivingEntity wearing(String model, RenderedBone... bones) {
        LivingEntity entity = Entities.living(world, 0, 0, 0);
        EntityTracker tracker = mock(EntityTracker.class);
        when(tracker.bones()).thenReturn(List.of(bones));
        when(tracker.bone(any(Predicate.class))).thenAnswer(inv -> {
            Predicate<RenderedBone> predicate = inv.getArgument(0);
            return List.of(bones).stream().filter(predicate).findFirst().orElse(null);
        });
        EntityTrackerRegistry registry = mock(EntityTrackerRegistry.class);
        when(registry.tracker(model)).thenReturn(tracker);
        when(registry.trackers()).thenReturn(List.of(tracker));
        env.registry(entity, registry);
        return entity;
    }

    private static ModelAnimationCondition animation(String var) {
        ModelAnimationCondition condition = new ModelAnimationCondition();
        assertTrue(condition.initialize(var));
        return condition;
    }

    private static HasBoneCondition bone(String var) {
        HasBoneCondition condition = new HasBoneCondition();
        assertTrue(condition.initialize(var));
        return condition;
    }

    @Nested
    class ModelAnimation {
        @Test
        void trueWhileThatAnimationRuns() {
            LivingEntity golem = wearing("golem", bone("b_core", null), bone("h_head", "roar"));
            assertTrue(animation("golem:roar").check(golem));
        }

        @Test
        void falseForAnotherAnimation_orNoAnimation() {
            assertFalse(animation("golem:walk").check(wearing("golem", bone("h_head", "roar"))));
            assertFalse(animation("golem:roar").check(wearing("golem", bone("h_head", null))));
        }

        @Test
        void falseWhenTheModelIsNotWorn() {
            assertFalse(animation("wolf:roar").check(wearing("golem", bone("h_head", "roar"))));
            assertFalse(animation("golem:roar").check(Entities.living(world, 0, 0, 0)));
        }

        @Test
        void caseInsensitive_andTrimmed() {
            LivingEntity golem = wearing("golem", bone("h_head", "Roar"));
            assertTrue(animation(" GOLEM : ROAR ").check(golem));
        }

        @Test
        void casterTargetOverload_checksTheTarget() {
            LivingEntity golem = wearing("golem", bone("h_head", "roar"));
            LivingEntity other = Entities.living(world, 0, 0, 0);
            assertTrue(animation("golem:roar").check(other, golem));
            assertFalse(animation("golem:roar").check(golem, other));
        }

        @Test
        void locationOverload_isFalse() {
            assertFalse(animation("golem:roar").check(wearing("golem", bone("h_head", "roar")), new Location(world.world, 0, 0, 0)));
        }

        @Test
        void malformedVariable_isRejectedWithAnError() {
            for (String bad : List.of("", "golem", "golem:", ":roar")) {
                assertFalse(new ModelAnimationCondition().initialize(bad), bad);
            }
            assertEquals("modelanimation: expected <model>:<name>, got 'golem'.", env.errors.get(1));
        }
    }

    @Nested
    class HasBone {
        @Test
        void trueWhenTheModelHasTheBone_withOrWithoutPrefix() {
            LivingEntity golem = wearing("golem", bone("b_core", null), bone("p_seat", null));
            assertTrue(bone("golem:core").check(golem));
            assertTrue(bone("golem:b_core").check(golem));
            assertTrue(bone("golem:seat").check(golem));
        }

        @Test
        void falseForAnotherBoneOrAnotherModel() {
            LivingEntity golem = wearing("golem", bone("b_core", null));
            assertFalse(bone("golem:wing").check(golem));
            assertFalse(bone("wolf:core").check(golem));
            assertFalse(bone("golem:core").check(Entities.living(world, 0, 0, 0)));
        }

        @Test
        void caseInsensitive() {
            assertTrue(bone("GOLEM:B_Core").check(wearing("golem", bone("b_core", null))));
        }

        @Test
        void casterTargetAndLocationOverloads() {
            LivingEntity golem = wearing("golem", bone("b_core", null));
            LivingEntity other = Entities.living(world, 0, 0, 0);
            assertTrue(bone("golem:core").check(other, golem));
            assertFalse(bone("golem:core").check(golem, other));
            assertFalse(bone("golem:core").check(golem, new Location(world.world, 0, 0, 0)));
        }

        @Test
        void malformedVariable_isRejectedWithAnError() {
            assertFalse(new HasBoneCondition().initialize("golem"));
            assertEquals(List.of("hasbone: expected <model>:<name>, got 'golem'."), env.errors);
        }
    }

    @Test
    void namesAreRegistered() {
        assertEquals("modelanimation", ModelAnimationCondition.class.getAnnotation(com.nisovin.magicspells.util.Name.class).value());
        assertEquals("hasbone", HasBoneCondition.class.getAnnotation(com.nisovin.magicspells.util.Name.class).value());
    }
}
