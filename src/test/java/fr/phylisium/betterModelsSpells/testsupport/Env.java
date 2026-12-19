package fr.phylisium.betterModelsSpells.testsupport;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.spelleffects.effecttypes.EntityEffect;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.BetterModelConfig;
import kr.toxicity.model.api.BetterModelEventBus;
import kr.toxicity.model.api.BetterModelPlatform;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.event.ModelEventApplication;
import kr.toxicity.model.api.event.ModelEventListener;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class Env implements AutoCloseable {
    public record Delayed(Runnable task, long ticks) {}

    public record Timer(Runnable task, long delay, long period, BukkitTask handle) {}

    public record Subscription(Class<?> eventClass, Consumer<?> handler, ModelEventApplication application, ModelEventListener listener) {
        @SuppressWarnings("unchecked")
        public <T> void fire(T event) {
            ((Consumer<T>) handler).accept(event);
        }
    }

    public final List<String> errors = new ArrayList<>();

    public final List<String> warnings = new ArrayList<>();
    public final List<Delayed> delayed = new ArrayList<>();
    public static final int REPEATING_TASK_ID = 4242;

    public final List<Runnable> repeating = new ArrayList<>();
    public final List<Integer> cancelledTasks = new ArrayList<>();
    public final List<Runnable> syncTasks = new ArrayList<>();

    public final List<Delayed> laterTasks = new ArrayList<>();

    public final List<Runnable> loadCheckTicks = new ArrayList<>();
    public final org.bukkit.plugin.PluginManager pluginManager = mock(org.bukkit.plugin.PluginManager.class);
    public final List<Timer> timers = new ArrayList<>();
    public final List<Subscription> subscriptions = new ArrayList<>();

    public final MagicSpells magicSpellsPlugin = mock(MagicSpells.class);
    public final BukkitScheduler scheduler;
    public final Map<String, ModelRenderer> models = new HashMap<>();
    public final Map<String, ModelRenderer> limbs = new HashMap<>();
    public final Map<UUID, EntityTrackerRegistry> registries = new HashMap<>();
    public final Map<UUID, Entity> worldEntities = new HashMap<>();
    public final JavaPlugin plugin = mock(fr.phylisium.betterModelsSpells.BetterModelsSpells.class);

    private final Map<Object, Object> adapted = new IdentityHashMap<>();
    private final MockedStatic<MagicSpells> magicSpells;
    private final MockedStatic<BetterModel> betterModel;
    private final MockedStatic<BukkitAdapter> bukkitAdapter;
    private final MockedStatic<Bukkit> bukkit;
    private final MockedStatic<JavaPlugin> javaPlugin;

    public Env() {
        scheduler = mock(BukkitScheduler.class, inv -> switch (inv.getMethod().getName()) {
            case "runTask" -> {
                syncTasks.add(inv.getArgument(1, Runnable.class));
                yield mock(BukkitTask.class);
            }
            case "runTaskLater" -> {
                laterTasks.add(new Delayed(inv.getArgument(1, Runnable.class), inv.getArgument(2, Long.class)));
                yield mock(BukkitTask.class);
            }
            case "runTaskTimer" -> {
                BukkitTask handle = mock(BukkitTask.class);
                timers.add(new Timer(inv.getArgument(1, Runnable.class), inv.getArgument(2, Long.class), inv.getArgument(3, Long.class), handle));
                yield handle;
            }
            default -> Mockito.RETURNS_DEFAULTS.answer(inv);
        });

        magicSpells = Mockito.mockStatic(MagicSpells.class, inv -> switch (inv.getMethod().getName()) {
            case "error" -> {
                errors.add(inv.getArgument(0));
                yield null;
            }
            case "scheduleDelayedTask" -> {
                delayed.add(new Delayed(inv.getArgument(0), inv.getArgument(1, Long.class)));
                yield delayed.size();
            }
            case "scheduleRepeatingTask" -> {
                repeating.add(inv.getArgument(0, Runnable.class));
                yield REPEATING_TASK_ID;
            }
            case "cancelTask" -> {
                cancelledTasks.add(inv.getArgument(0, Integer.class));
                yield null;
            }
            case "getInstance" -> magicSpellsPlugin;
            default -> Mockito.RETURNS_DEFAULTS.answer(inv);
        });

        betterModel = Mockito.mockStatic(BetterModel.class);

        betterModel.when(BetterModel::platform).thenReturn(mock(BetterModelPlatform.class, Mockito.RETURNS_DEEP_STUBS));
        betterModel.when(BetterModel::config).thenReturn(mock(BetterModelConfig.class, Mockito.RETURNS_DEEP_STUBS));
        betterModel.when(() -> BetterModel.modelOrNull(anyString())).thenAnswer(inv -> models.get(inv.<String>getArgument(0)));
        betterModel.when(() -> BetterModel.limbOrNull(anyString())).thenAnswer(inv -> limbs.get(inv.<String>getArgument(0)));
        betterModel.when(BetterModel::modelKeys).thenAnswer(inv -> java.util.Set.copyOf(models.keySet()));
        betterModel.when(BetterModel::limbKeys).thenAnswer(inv -> java.util.Set.copyOf(limbs.keySet()));
        fr.phylisium.betterModelsSpells.util.LoadChecks.reset();
        fr.phylisium.betterModelsSpells.util.LoadChecks.scheduler(loadCheckTicks::add);
        betterModel.when(() -> BetterModel.registryOrNull(any(UUID.class))).thenAnswer(inv -> registries.get(inv.<UUID>getArgument(0)));
        BetterModelEventBus bus = mock(BetterModelEventBus.class);
        when(bus.subscribe(any(), any(), any())).thenAnswer(inv -> {
            ModelEventListener listener = mock(ModelEventListener.class);
            subscriptions.add(new Subscription(inv.getArgument(1), inv.getArgument(2), inv.getArgument(0), listener));
            return listener;
        });
        betterModel.when(BetterModel::eventBus).thenReturn(bus);

        bukkitAdapter = Mockito.mockStatic(BukkitAdapter.class, inv -> {
            if (inv.getMethod().getName().equals("adapt") && inv.getArguments().length == 1 && inv.getArgument(0) instanceof Entity entity) {
                return adapted.computeIfAbsent(entity, k -> mock(inv.getMethod().getReturnType()));
            }
            return Mockito.RETURNS_DEFAULTS.answer(inv);
        });

        bukkit = Mockito.mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
        bukkit.when(() -> Bukkit.getEntity(any(UUID.class))).thenAnswer(inv -> worldEntities.get(inv.<UUID>getArgument(0)));

        javaPlugin = Mockito.mockStatic(JavaPlugin.class);
        javaPlugin.when(() -> JavaPlugin.getPlugin(eq(fr.phylisium.betterModelsSpells.BetterModelsSpells.class))).thenReturn(plugin);
        when(plugin.isEnabled()).thenReturn(true);
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) warnings.add(record.getMessage());
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        });
        when(plugin.getLogger()).thenReturn(logger);

        EntityEffect.entities.clear();
    }

    @SuppressWarnings("unchecked")
    public <T> T adapted(Entity entity, Class<T> type) {
        return (T) adapted.computeIfAbsent(entity, k -> mock(type));
    }

    public Env model(String name, ModelRenderer renderer) {
        models.put(name, renderer);
        return this;
    }

    public Env limb(String name, ModelRenderer renderer) {
        limbs.put(name, renderer);
        return this;
    }

    public Env registry(Entity entity, EntityTrackerRegistry registry) {
        registries.put(entity.getUniqueId(), registry);
        return this;
    }

    public Env worldEntity(UUID uuid, Entity entity) {
        worldEntities.put(uuid, entity);
        return this;
    }

    public void runSyncTasks() {
        List<Runnable> copy = new ArrayList<>(syncTasks);
        syncTasks.clear();
        copy.forEach(Runnable::run);
    }

    public void runDelayed() {
        List<Delayed> copy = new ArrayList<>(delayed);
        delayed.clear();
        copy.forEach(d -> d.task().run());
    }

    @Override
    public void close() {
        fr.phylisium.betterModelsSpells.util.TrackerRegistry.closeAll();
        fr.phylisium.betterModelsSpells.util.LoadChecks.reset();
        EntityEffect.entities.clear();
        javaPlugin.close();
        bukkit.close();
        bukkitAdapter.close();
        betterModel.close();
        magicSpells.close();
    }
}
