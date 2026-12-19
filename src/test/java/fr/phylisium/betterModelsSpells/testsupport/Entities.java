package fr.phylisium.betterModelsSpells.testsupport;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class Entities {
    private Entities() {}

    public static final class FakeWorld {
        public final World world = mock(World.class);
        public final List<ItemDisplay> displays = new ArrayList<>();
        public final List<Location> spawnLocations = new ArrayList<>();

        @SuppressWarnings("unchecked")
        public FakeWorld() {
            when(world.spawn(any(Location.class), eq(ItemDisplay.class), org.mockito.ArgumentMatchers.<Consumer<ItemDisplay>>any()))
                .thenAnswer(inv -> {
                    ItemDisplay display = mock(ItemDisplay.class);
                    when(display.isValid()).thenReturn(true);
                    when(display.getUniqueId()).thenReturn(UUID.randomUUID());
                    inv.<Consumer<ItemDisplay>>getArgument(2).accept(display);
                    displays.add(display);
                    spawnLocations.add(inv.getArgument(0, Location.class).clone());
                    return display;
                });
        }

        public Location at(double x, double y, double z) {
            return new Location(world, x, y, z);
        }

        public ItemDisplay onlyDisplay() {
            if (displays.size() != 1) throw new AssertionError("expected exactly 1 spawned display, got " + displays.size());
            return displays.get(0);
        }
    }

    public static LivingEntity living(FakeWorld world, double x, double y, double z) {
        return stub(mock(LivingEntity.class), world, x, y, z);
    }

    public static Player player(FakeWorld world, double x, double y, double z) {
        return stub(mock(Player.class), world, x, y, z);
    }

    public static Entity plain(FakeWorld world, double x, double y, double z) {
        return stub(mock(Entity.class), world, x, y, z);
    }

    private static <T extends Entity> T stub(T entity, FakeWorld world, double x, double y, double z) {
        UUID uuid = UUID.randomUUID();
        when(entity.getUniqueId()).thenReturn(uuid);
        when(entity.isValid()).thenReturn(true);
        when(entity.getLocation()).thenAnswer(inv -> world.at(x, y, z));
        return entity;
    }
}
