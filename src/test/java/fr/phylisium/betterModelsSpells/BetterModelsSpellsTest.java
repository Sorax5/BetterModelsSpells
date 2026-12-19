package fr.phylisium.betterModelsSpells;

import com.nisovin.magicspells.events.ConditionsLoadingEvent;
import com.nisovin.magicspells.events.PassiveListenersLoadingEvent;
import com.nisovin.magicspells.events.SpellEffectsLoadingEvent;
import com.nisovin.magicspells.util.managers.ConditionManager;
import com.nisovin.magicspells.util.managers.PassiveManager;
import com.nisovin.magicspells.util.managers.SpellEffectManager;
import fr.phylisium.betterModelsSpells.condition.HasBoneCondition;
import fr.phylisium.betterModelsSpells.condition.HasModelCondition;
import fr.phylisium.betterModelsSpells.condition.ModelAnimationCondition;
import fr.phylisium.betterModelsSpells.util.TrackerRegistry;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.mockito.ArgumentCaptor;
import fr.phylisium.betterModelsSpells.effect.ModelEffect;
import fr.phylisium.betterModelsSpells.effect.PlayerAnimationEffect;
import fr.phylisium.betterModelsSpells.passive.ModelHitBoxListener;
import org.bukkit.Server;
import org.bukkit.event.EventHandler;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class BetterModelsSpellsTest {
    private BetterModelsSpells plugin;

    @BeforeEach
    void setUp() {
        plugin = mock(BetterModelsSpells.class, withSettings().defaultAnswer(org.mockito.Mockito.CALLS_REAL_METHODS));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void onEnable_registersTheListener_thePermission_andTheCommand() {
        Server server = mock(Server.class);
        PluginManager pluginManager = mock(PluginManager.class);
        when(server.getPluginManager()).thenReturn(pluginManager);
        doReturn(server).when(plugin).getServer();

        org.mockito.Mockito.doNothing().when(plugin).registerCommands();

        plugin.onEnable();

        verify(pluginManager).registerEvents(plugin, plugin);
        ArgumentCaptor<Permission> permission = ArgumentCaptor.forClass(Permission.class);
        verify(pluginManager).addPermission(permission.capture());
        assertEquals("bettermodelsspells.admin", permission.getValue().getName());
        assertEquals(PermissionDefault.OP, permission.getValue().getDefault());
        verify(plugin).registerCommands();
    }

    @Test
    void onDisable_closesEveryTracker() {
        try (var env = new fr.phylisium.betterModelsSpells.testsupport.Env()) {
            kr.toxicity.model.api.tracker.EntityTracker tracker = mock(kr.toxicity.model.api.tracker.EntityTracker.class);
            TrackerRegistry.track(tracker);

            plugin.onDisable();

            verify(tracker).close();
        }
    }

    @Test
    void spellEffectsLoad_registersBothEffects_inOrder() {
        SpellEffectManager manager = mock(SpellEffectManager.class);
        SpellEffectsLoadingEvent event = mock(SpellEffectsLoadingEvent.class);
        when(event.getSpellEffectManager()).thenReturn(manager);

        plugin.onSpellEffectsLoad(event);

        var order = inOrder(manager);
        order.verify(manager).addSpellEffect(ModelEffect.class);
        order.verify(manager).addSpellEffect(PlayerAnimationEffect.class);
        verifyNoMoreInteractions(manager);
    }

    @Test
    void conditionsLoad_registersTheThreeConditions() {
        ConditionManager manager = mock(ConditionManager.class);
        ConditionsLoadingEvent event = mock(ConditionsLoadingEvent.class);
        when(event.getConditionManager()).thenReturn(manager);

        plugin.onConditionsLoad(event);

        verify(manager).addCondition(HasModelCondition.class);
        verify(manager).addCondition(ModelAnimationCondition.class);
        verify(manager).addCondition(HasBoneCondition.class);
        verifyNoMoreInteractions(manager);
    }

    @Test
    void passiveListenersLoad_registersHitAndInteract() {
        PassiveManager manager = mock(PassiveManager.class);
        PassiveListenersLoadingEvent event = mock(PassiveListenersLoadingEvent.class);
        when(event.getPassiveManager()).thenReturn(manager);

        plugin.onPassiveListenersLoad(event);

        var order = inOrder(manager);
        order.verify(manager).addListener(ModelHitBoxListener.Hit.class);
        order.verify(manager).addListener(ModelHitBoxListener.Interact.class);
        verifyNoMoreInteractions(manager);
    }

    @Test
    void exactlyTheThreeLoadingEventsAreHandled() {
        Set<String> handled = Arrays.stream(BetterModelsSpells.class.getDeclaredMethods())
            .filter(m -> m.isAnnotationPresent(EventHandler.class))
            .map(Method::getParameterTypes)
            .map(types -> types[0].getSimpleName())
            .collect(Collectors.toSet());

        assertEquals(Set.of("SpellEffectsLoadingEvent", "ConditionsLoadingEvent", "PassiveListenersLoadingEvent"), handled);
    }
}
