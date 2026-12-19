package fr.phylisium.betterModelsSpells.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import fr.phylisium.betterModelsSpells.util.TrackerRegistry;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.data.blueprint.BlueprintAnimation;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BmsCommandTest {
    private Env env;
    private Entities.FakeWorld world;
    private FakeModel model;
    private CommandDispatcher<CommandSourceStack> dispatcher;
    private CommandSender sender;
    private CommandSourceStack source;
    private Location senderAt;

    @BeforeEach
    void setUp() {
        env = new Env();
        world = new Entities.FakeWorld();
        when(world.world.getName()).thenReturn("world");
        model = new FakeModel();
        env.model("foo", model.renderer);

        dispatcher = new CommandDispatcher<>();
        dispatcher.getRoot().addChild(BmsCommand.node());
        sender = mock(CommandSender.class);
        when(sender.hasPermission(BmsCommand.PERMISSION)).thenReturn(true);
        senderAt = world.at(0, 64, 0);
        source = mock(CommandSourceStack.class);
        when(source.getSender()).thenReturn(sender);
        when(source.getLocation()).thenReturn(senderAt);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private int run(String command) throws CommandSyntaxException {
        return dispatcher.execute(command, source);
    }

    private List<String> messages() {
        ArgumentCaptor<Component> captor = ArgumentCaptor.forClass(Component.class);
        verify(sender, atLeast(0)).sendMessage(captor.capture());
        List<String> texts = new ArrayList<>();
        for (Component component : captor.getAllValues()) texts.add(((TextComponent) component).content());
        return texts;
    }

    private EntityTracker tracked(String modelName, double x, double y, double z) {
        LivingEntity entity = Entities.living(world, x, y, z);
        when(entity.getType()).thenReturn(EntityType.ZOMBIE);
        when(entity.getWorld()).thenReturn(world.world);
        env.worldEntity(entity.getUniqueId(), entity);
        EntityTracker tracker = mock(EntityTracker.class);
        BaseEntity source = mock(BaseEntity.class);
        UUID uuid = entity.getUniqueId();
        when(source.uuid()).thenReturn(uuid);
        when(tracker.sourceEntity()).thenReturn(source);
        when(tracker.name()).thenReturn(modelName);
        TrackerRegistry.track(tracker);
        return tracker;
    }

    @Nested
    class Permission {
        @Test
        void withoutThePermission_theCommandDoesNotExistForTheSender() {
            when(sender.hasPermission(BmsCommand.PERMISSION)).thenReturn(false);

            assertThrows(CommandSyntaxException.class, () -> run("bms list"));
            assertThrows(CommandSyntaxException.class, () -> run("bms version"));
        }

        @Test
        void permissionName() {
            assertEquals("bettermodelsspells.admin", BmsCommand.PERMISSION);
        }
    }

    @Nested
    class ListTrackers {
        @Test
        void empty() throws Exception {
            assertEquals(0, run("bms list"));
            assertEquals(List.of("0 tracked tracker(s)."), messages());
        }

        @Test
        void showsModelEntityWorldAndPosition() throws Exception {
            tracked("golem", 12.5, 64, -3);

            assertEquals(1, run("bms list"));

            List<String> messages = messages();
            assertEquals("1 tracked tracker(s).", messages.get(0));
            assertTrue(messages.get(1).contains("golem"), messages.get(1));
            assertTrue(messages.get(1).contains("zombie"), messages.get(1));
            assertTrue(messages.get(1).contains("world"), messages.get(1));
            assertTrue(messages.get(1).contains("12.5 64.0 -3.0"), messages.get(1));
        }

        @Test
        void entityNotLoaded_isStillListed() throws Exception {
            EntityTracker tracker = tracked("golem", 0, 0, 0);
            env.worldEntities.clear();

            run("bms list");

            assertTrue(messages().get(1).contains("golem") && messages().get(1).contains("not loaded"), messages().get(1));
            assertTrue(TrackerRegistry.isTracked(tracker));
        }
    }

    @Nested
    class Clear {
        @Test
        void withoutRadius_closesEverything() throws Exception {
            EntityTracker near = tracked("golem", 1, 64, 0);
            EntityTracker far = tracked("golem", 500, 64, 0);

            assertEquals(2, run("bms clear"));

            verify(near).close();
            verify(far).close();
            assertEquals(List.of("Closed 2 tracker(s)."), messages());
        }

        @Test
        void withRadius_closesOnlyTheTrackersAroundTheSender() throws Exception {
            EntityTracker near = tracked("golem", 3, 64, 0);
            EntityTracker far = tracked("golem", 50, 64, 0);

            assertEquals(1, run("bms clear 10"));

            verify(near).close();
            verify(far, never()).close();
            assertTrue(TrackerRegistry.isTracked(far));
            assertEquals(List.of("Closed 1 tracker(s)."), messages());
        }

        @Test
        void negativeRadius_isRejected() {
            assertThrows(CommandSyntaxException.class, () -> run("bms clear -1"));
        }

        @Test
        void nothingToClose() throws Exception {
            assertEquals(0, run("bms clear"));
            assertEquals(List.of("Closed 0 tracker(s)."), messages());
        }
    }

    @Nested
    class Test_ {
        private void animations(String... names) {
            Map<String, BlueprintAnimation> map = new java.util.HashMap<>();
            for (String name : names) map.put(name, mock(BlueprintAnimation.class));
            when(model.renderer.animations()).thenReturn(map);
        }

        @Test
        void unknownModel() throws Exception {
            assertEquals(0, run("bms test nope"));
            assertEquals(List.of("Unknown model 'nope'."), messages());
            assertTrue(world.displays.isEmpty());
        }

        @Test
        void withoutAnimation_showsTheModelAtTheSender_removedAfter100Ticks() throws Exception {
            assertEquals(1, run("bms test FOO"));

            ItemDisplay display = world.onlyDisplay();
            assertEquals(0, world.spawnLocations.get(0).getX());
            assertEquals(64, world.spawnLocations.get(0).getY());
            verify(display).setPersistent(false);
            verify(model.tracker, never()).animate(anyString(), any(AnimationModifier.class), any(Runnable.class));
            assertTrue(TrackerRegistry.isTracked(model.tracker));
            assertEquals(1, env.laterTasks.size());
            assertEquals(100, env.laterTasks.get(0).ticks());

            verify(display, never()).remove();
            env.laterTasks.get(0).task().run();

            verify(display).remove();
            verify(model.tracker).close();
            assertTrue(messages().get(0).contains("after 100 ticks"));
        }

        @Test
        void withAnimation_isRemovedWhenItEnds_andOnlyOnce() throws Exception {
            animations("boom");

            assertEquals(1, run("bms test foo boom"));

            ItemDisplay display = world.onlyDisplay();
            var animate = model.animateWithCallback("boom");
            animate.onEnd().run();
            verify(display, never()).remove();
            assertEquals(1, env.syncTasks.size());
            env.runSyncTasks();
            verify(display).remove();
            verify(model.tracker).close();

            env.laterTasks.get(0).task().run();
            verify(display, org.mockito.Mockito.times(1)).remove();
            verify(model.tracker, org.mockito.Mockito.times(1)).close();
        }

        @Test
        void unknownAnimation() throws Exception {
            animations("boom");

            assertEquals(0, run("bms test foo nope"));

            assertEquals(List.of("Model 'foo' has no animation 'nope'."), messages());
            assertTrue(world.displays.isEmpty());
        }

        @Test
        void animationRefusedByTheTracker_cleansUp() throws Exception {
            animations("boom");
            model.withoutAnimations();

            assertEquals(0, run("bms test foo boom"));

            verify(world.onlyDisplay()).remove();
            verify(model.tracker).close();
            assertTrue(env.laterTasks.isEmpty());
        }

        @Test
        void modelArgumentIsRequired() {
            assertThrows(CommandSyntaxException.class, () -> run("bms test"));
        }

        @Test
        void suggestsModelNames_thenAnimationNames() throws Exception {
            env.model("golem", new FakeModel().renderer);
            animations("attack", "idle");

            var models = dispatcher.getCompletionSuggestions(dispatcher.parse("bms test g", source)).get();
            assertEquals(List.of("golem"), models.getList().stream().map(s -> s.getText()).toList());

            var all = dispatcher.getCompletionSuggestions(dispatcher.parse("bms test ", source)).get();
            assertEquals(List.of("foo", "golem"), all.getList().stream().map(s -> s.getText()).toList());

            var anims = dispatcher.getCompletionSuggestions(dispatcher.parse("bms test foo a", source)).get();
            assertEquals(List.of("attack"), anims.getList().stream().map(s -> s.getText()).toList());
        }
    }

    @Nested
    class Version {
        @Test
        void showsThePluginAndItsDependencies() throws Exception {
            PluginMeta ours = mock(PluginMeta.class);
            when(ours.getVersion()).thenReturn("1.2.3");
            when(env.plugin.getPluginMeta()).thenReturn(ours);
            Plugin betterModel = mock(Plugin.class);
            PluginMeta betterModelMeta = mock(PluginMeta.class);
            when(betterModelMeta.getVersion()).thenReturn("3.6.0");
            when(betterModel.getPluginMeta()).thenReturn(betterModelMeta);
            when(env.pluginManager.getPlugin("BetterModel")).thenReturn(betterModel);

            assertEquals(1, run("bms version"));

            assertEquals(List.of("BetterModelsSpells 1.2.3 | BetterModel 3.6.0 | MagicSpells not installed"), messages());
        }
    }
}
