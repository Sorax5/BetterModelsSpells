package fr.phylisium.betterModelsSpells.effect;

import org.bukkit.Location;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.joml.Vector3f;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.function.Supplier;

import static fr.phylisium.betterModelsSpells.testsupport.Entities.living;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelEffectOffsetTest extends EffectTestBase {
    private static final double EPS = 1e-4;

    private LivingEntity entity() {
        return living(world, 10, 64, 10);
    }

    @Nested
    class FollowDisplay {
        private Location spawned() {
            return world.spawnLocations.get(0);
        }

        private Location teleported() {
            ItemDisplay display = world.onlyDisplay();
            env.timers.get(0).task().run();
            ArgumentCaptor<Location> to = ArgumentCaptor.forClass(Location.class);
            verify(display).teleport(to.capture());
            return to.getValue();
        }

        @Test
        void offsetAndHeightOffset_stillApplied() {
            load("attach: false\noffset: \"1,1,0\"\nheight-offset: 2");
            effect.playEffectEntity(entity(), NO_DATA);

            assertEquals(11, spawned().getX(), EPS);
            assertEquals(67, spawned().getY(), EPS);
        }

        @Test
        void forwardOffset_movesTheDisplayAlongTheEntityYaw_atSpawnAndEveryTick() {
            load("attach: false\nforward-offset: 2");
            effect.playEffectEntity(entity(), NO_DATA);

            assertEquals(12, spawned().getZ(), EPS);
            assertEquals(12, teleported().getZ(), EPS);
        }

        @Test
        void zOffset_isTheSidewaysRelativeComponent() {
            load("attach: false\nz-offset: 3");
            effect.playEffectEntity(entity(), NO_DATA);

            assertEquals(3, Math.abs(spawned().getX() - 10), EPS);
            assertEquals(10, spawned().getZ(), EPS);
            assertEquals(3, Math.abs(teleported().getX() - 10), EPS);
        }

        @Test
        void relativeOffset_xIsForward_appliedAtSpawnAndEveryTick() {
            load("attach: false\nrelative-offset: \"2,1,0\"");
            effect.playEffectEntity(entity(), NO_DATA);

            assertEquals(12, spawned().getZ(), EPS);
            assertEquals(65, spawned().getY(), EPS);
            assertEquals(12, teleported().getZ(), EPS);
        }

        @Test
        void noOffsets_leavesTheEntityLocation() {
            load("attach: false");
            effect.playEffectEntity(entity(), NO_DATA);

            assertEquals(10, spawned().getX(), EPS);
            assertEquals(64, spawned().getY(), EPS);
            assertEquals(10, spawned().getZ(), EPS);
        }

        @Test
        void buffFollowPath_usesTheSameOffsets() {
            load("attach: false\nforward-offset: 2\noffset: \"0,1,0\"");
            effect.playEffectWhileActiveOnEntity(entity(), e -> true, NO_DATA);

            assertEquals(12, spawned().getZ(), EPS);
            assertEquals(65, spawned().getY(), EPS);
        }
    }

    @Nested
    class AttachedBones {
        private Vector3f position() {
            ArgumentCaptor<Supplier<Vector3f>> supplier = ArgumentCaptor.forClass(Supplier.class);
            verify(model.bone, org.mockito.Mockito.atLeastOnce()).defaultPosition(supplier.capture());
            return supplier.getValue().get();
        }

        private void sourceAt(float yaw) {
            when(model.sourceEntity.passengerPosition(any())).thenAnswer(inv -> inv.<Vector3f>getArgument(0).set(0, 0, 0));
            when(model.sourceEntity.yaw()).thenReturn(yaw);
            when(model.sourceEntity.pitch()).thenReturn(0f);
        }

        @Test
        void noOffsets_neverTouchesTheBones() {
            load("");
            effect.playEffectEntity(entity(), NO_DATA);

            verify(model.tracker, never()).bones();
        }

        @Test
        void offsetAndHeightOffset_areWorldAxes() {
            sourceAt(90);
            load("offset: \"1,0,0\"\nheight-offset: 2");
            effect.playEffectEntity(entity(), NO_DATA);

            Vector3f p = position();
            assertEquals(1, p.x, EPS);
            assertEquals(2, p.y, EPS);
            assertEquals(0, p.z, EPS);
        }

        @Test
        void forwardOffset_followsTheEntityYaw() {
            sourceAt(0);
            load("forward-offset: 2");
            effect.playEffectEntity(entity(), NO_DATA);
            Vector3f south = position();
            assertEquals(0, south.x, EPS);
            assertEquals(2, south.z, EPS);
        }

        @Test
        void forwardOffset_turnsWithYaw() {
            sourceAt(90);
            load("forward-offset: 2");
            effect.playEffectEntity(entity(), NO_DATA);

            Vector3f west = position();
            assertEquals(-2, west.x, EPS);
            assertEquals(0, west.z, EPS);
        }

        @Test
        void relativeOffset_xIsForward_andZOffsetAddsToTheSidewaysComponent() {
            sourceAt(0);
            load("z-offset: 1\nrelative-offset: \"2,1,2\"");
            effect.playEffectEntity(entity(), NO_DATA);

            Vector3f p = position();
            assertEquals(2, p.z, EPS);
            assertEquals(3, Math.abs(p.x), EPS);
            assertEquals(1, p.y, EPS);
        }

        @Test
        void everyBoneGetsTheSupplier() {
            sourceAt(0);
            load("forward-offset: 1");
            effect.playEffectEntity(entity(), NO_DATA);

            verify(model.bone, org.mockito.Mockito.atLeastOnce()).defaultPosition(any());
        }
    }
}
