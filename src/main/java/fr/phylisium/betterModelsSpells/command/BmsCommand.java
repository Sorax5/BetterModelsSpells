package fr.phylisium.betterModelsSpells.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import fr.phylisium.betterModelsSpells.BetterModelsSpells;
import fr.phylisium.betterModelsSpells.util.TrackerRegistry;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.TrackerModifier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public final class BmsCommand {
    public static final String PERMISSION = "bettermodelsspells.admin";
    public static final long TEST_TICKS = 100;

    private BmsCommand() {}

    public static LiteralCommandNode<CommandSourceStack> node() {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("bms")
            .requires(source -> source.getSender().hasPermission(PERMISSION));

        root.then(Commands.literal("list").executes(BmsCommand::list));
        root.then(Commands.literal("version").executes(BmsCommand::version));
        root.then(Commands.literal("clear")
            .executes(context -> clear(context, -1))
            .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0))
                .executes(context -> clear(context, DoubleArgumentType.getDouble(context, "radius")))));
        root.then(Commands.literal("test")
            .then(Commands.argument("model", StringArgumentType.word())
                .suggests(modelSuggestions())
                .executes(context -> test(context, null))
                .then(Commands.argument("animation", StringArgumentType.word())
                    .suggests(animationSuggestions())
                    .executes(context -> test(context, StringArgumentType.getString(context, "animation"))))));
        return root.build();
    }

    private static SuggestionProvider<CommandSourceStack> modelSuggestions() {
        return (context, builder) -> {
            String typed = builder.getRemainingLowerCase();
            BetterModel.modelKeys().stream().sorted().filter(key -> key.toLowerCase(Locale.ROOT).startsWith(typed)).forEach(builder::suggest);
            return builder.buildFuture();
        };
    }

    private static SuggestionProvider<CommandSourceStack> animationSuggestions() {
        return (context, builder) -> {
            String typed = builder.getRemainingLowerCase();
            ModelRenderer renderer = BetterModel.modelOrNull(StringArgumentType.getString(context, "model").toLowerCase(Locale.ROOT));
            if (renderer != null) {
                renderer.animations().keySet().stream().sorted().filter(key -> key.toLowerCase(Locale.ROOT).startsWith(typed)).forEach(builder::suggest);
            }
            return builder.buildFuture();
        };
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        List<EntityTracker> trackers = TrackerRegistry.snapshot();
        sender.sendMessage(Component.text(trackers.size() + " tracked tracker(s).", NamedTextColor.GOLD));
        for (EntityTracker tracker : trackers) {
            sender.sendMessage(Component.text(" - " + describe(tracker), NamedTextColor.GRAY));
        }
        return trackers.size();
    }

    private static String describe(EntityTracker tracker) {
        UUID uuid = tracker.sourceEntity().uuid();
        Entity entity = Bukkit.getEntity(uuid);
        if (entity == null) return tracker.name() + " | entity " + uuid + " (not loaded)";
        Location at = entity.getLocation();
        return String.format(Locale.ROOT, "%s | %s %s | %s | %.1f %.1f %.1f", tracker.name(), entity.getType().name().toLowerCase(Locale.ROOT),
            uuid.toString().substring(0, 8), at.getWorld() == null ? "?" : at.getWorld().getName(), at.getX(), at.getY(), at.getZ());
    }

    private static int clear(CommandContext<CommandSourceStack> context, double radius) {
        CommandSourceStack source = context.getSource();
        int closed;
        if (radius < 0) {
            closed = TrackerRegistry.closeWhere(tracker -> true);
        } else {
            Location origin = source.getLocation();
            closed = TrackerRegistry.closeWhere(tracker -> {
                Entity entity = Bukkit.getEntity(tracker.sourceEntity().uuid());
                if (entity == null || origin == null || !entity.getWorld().equals(origin.getWorld())) return false;
                return entity.getLocation().distanceSquared(origin) <= radius * radius;
            });
        }
        source.getSender().sendMessage(Component.text("Closed " + closed + " tracker(s).", NamedTextColor.GREEN));
        return closed;
    }

    private static int test(CommandContext<CommandSourceStack> context, String animation) {
        CommandSourceStack source = context.getSource();
        CommandSender sender = source.getSender();
        String modelName = StringArgumentType.getString(context, "model").toLowerCase(Locale.ROOT);
        ModelRenderer renderer = BetterModel.modelOrNull(modelName);
        if (renderer == null) {
            sender.sendMessage(Component.text("Unknown model '" + modelName + "'.", NamedTextColor.RED));
            return 0;
        }
        Location at = source.getLocation();
        if (at == null || at.getWorld() == null) {
            sender.sendMessage(Component.text("No position to spawn the model at.", NamedTextColor.RED));
            return 0;
        }
        if (animation != null && !renderer.animations().containsKey(animation)) {
            sender.sendMessage(Component.text("Model '" + modelName + "' has no animation '" + animation + "'.", NamedTextColor.RED));
            return 0;
        }

        JavaPlugin plugin = JavaPlugin.getPlugin(BetterModelsSpells.class);
        ItemDisplay display = at.getWorld().spawn(at, ItemDisplay.class, spawned -> spawned.setPersistent(false));
        EntityTracker tracker = renderer.create(BukkitAdapter.adapt(display), TrackerModifier.DEFAULT, created -> {});
        TrackerRegistry.track(tracker);

        AtomicBoolean removed = new AtomicBoolean();
        Runnable cleanup = () -> {
            if (!removed.compareAndSet(false, true)) return;
            TrackerRegistry.close(tracker);
            display.remove();
        };
        if (animation != null) {
            AnimationModifier modifier = AnimationModifier.builder().type(AnimationIterator.Type.PLAY_ONCE).build();

            boolean played = tracker.animate(animation, modifier, () -> Bukkit.getScheduler().runTask(plugin, cleanup));
            if (!played) {
                sender.sendMessage(Component.text("Model '" + modelName + "' has no animation '" + animation + "'.", NamedTextColor.RED));
                cleanup.run();
                return 0;
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, cleanup, TEST_TICKS);
        sender.sendMessage(Component.text("Showing '" + modelName + "'" + (animation == null ? "" : " playing '" + animation + "'")
            + ", removed at the end of the animation or after " + TEST_TICKS + " ticks.", NamedTextColor.GREEN));
        return 1;
    }

    private static int version(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        JavaPlugin self = JavaPlugin.getPlugin(BetterModelsSpells.class);
        sender.sendMessage(Component.text("BetterModelsSpells " + self.getPluginMeta().getVersion()
            + " | BetterModel " + versionOf("BetterModel")
            + " | MagicSpells " + versionOf("MagicSpells"), NamedTextColor.GOLD));
        return 1;
    }

    private static String versionOf(String pluginName) {
        PluginManager manager = Bukkit.getPluginManager();
        Plugin plugin = manager == null ? null : manager.getPlugin(pluginName);
        return plugin == null ? "not installed" : plugin.getPluginMeta().getVersion();
    }
}
