package fr.phylisium.betterModelsSpells.util;

import com.nisovin.magicspells.MagicSpells;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.config.ConfigData;
import fr.phylisium.betterModelsSpells.BetterModelsSpells;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.event.PluginEndReloadEvent;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class LoadChecks {
    private static final List<Runnable> pending = new ArrayList<>();
    private static boolean flushScheduled;
    private static boolean waitingForBetterModel;
    private static Consumer<Runnable> scheduler = LoadChecks::runNextTick;

    private LoadChecks() {}

    private static void runNextTick(Runnable task) {
        Bukkit.getScheduler().runTask(MagicSpells.getInstance(), task);
    }

    public static synchronized void scheduler(Consumer<Runnable> scheduler) {
        LoadChecks.scheduler = scheduler;
    }

    public static synchronized void reset() {
        pending.clear();
        flushScheduled = false;
        waitingForBetterModel = false;
        scheduler = LoadChecks::runNextTick;
    }

    public static @Nullable String constant(@Nullable ConfigData<String> data) {
        return data != null && data.isConstant() ? data.get(SpellData.NULL) : null;
    }

    public static void check(String owner, @Nullable String model, @Nullable String animation, @Nullable String bone, boolean limb) {
        if (model == null) return;
        Runnable check = () -> run(owner, model, animation, bone, limb);
        Consumer<Runnable> schedule;
        synchronized (LoadChecks.class) {
            pending.add(check);
            if (flushScheduled) return;
            flushScheduled = true;
            schedule = scheduler;
        }
        schedule.accept(LoadChecks::flush);
    }

    private static void flush() {
        synchronized (LoadChecks.class) {
            flushScheduled = false;
            if (BetterModel.modelKeys().isEmpty() && BetterModel.limbKeys().isEmpty()) {
                waitForBetterModel();
                return;
            }
        }
        runPending();
    }

    private static void waitForBetterModel() {
        if (waitingForBetterModel) return;
        waitingForBetterModel = true;
        JavaPlugin plugin = JavaPlugin.getPlugin(BetterModelsSpells.class);
        BetterModel.eventBus().subscribe(plugin::isEnabled, PluginEndReloadEvent.class, event -> {
            synchronized (LoadChecks.class) {
                waitingForBetterModel = false;
            }
            runPending();
        });
    }

    private static void runPending() {
        List<Runnable> copy;
        synchronized (LoadChecks.class) {
            copy = new ArrayList<>(pending);
            pending.clear();
        }
        copy.forEach(Runnable::run);
    }

    private static void run(String owner, @Nullable String model, @Nullable String animation, @Nullable String bone, boolean limb) {
        if (model == null) return;
        ModelRenderer renderer = limb ? BetterModel.limbOrNull(model) : BetterModel.modelOrNull(model);
        if (renderer == null) {
            Log.warn(owner + ": unknown model '" + model + "'.");
            return;
        }
        if (animation != null && !renderer.animations().containsKey(animation)) {
            Log.warn(owner + ": model '" + model + "' has no animation '" + animation + "'.");
        }
        if (bone != null && renderer.flatten().noneMatch(group -> ModelNames.boneMatches(group.name(), bone))) {
            Log.warn(owner + ": model '" + model + "' has no bone '" + bone + "'.");
        }
    }
}
