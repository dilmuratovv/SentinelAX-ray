package uz.sentinel.xray;

import uz.sentinel.common.Msg;
import uz.sentinel.common.Sched;
import uz.sentinel.common.SentinelCommand;
import uz.sentinel.common.config.ConfigMigration;

import java.util.Set;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * SentinelAX-ray: configures Paper's native anti-xray engine correctly for every world (it rewrites chunk packets
 * before they leave the server) and analyses mining to catch players who bypass obfuscation.
 */
public final class SentinelAXray extends JavaPlugin {
    private MiningMonitor monitor;
    private uz.sentinel.xray.los.OreLayer layer;
    private volatile long ticks;
    private final Msg msg = new Msg("SentinelAX-ray");
    private final java.util.Map<java.util.UUID, Sched.Task> playerTasks = new java.util.concurrent.ConcurrentHashMap<>();

    @Override public void onEnable() {
        ConfigMigration.run(this, java.util.Map.of("los.debug", "debug"), java.util.Set.of("detection.valuable"),
                java.util.Map.of("los.max-micros-per-tick", 2000));
        uz.sentinel.common.chunk.ChunkFilter.expect(getServer().getMinecraftVersion());
        monitor = new MiningMonitor(this);
        layer = new uz.sentinel.xray.los.OreLayer(this);
        uz.sentinel.xray.los.OreLayer.setChunkWarning(getLogger()::warning);
        monitor.layer(layer);
        reloadSettings();
        ConfigurationSection los = getConfig().getConfigurationSection("los");
        if (layer.configure(los == null ? new YamlConfiguration() : los, getLogger()::warning) && layer.start(getLogger()::warning)) {
            getLogger().info("Line-of-sight ore hiding on: valuable ores in caves and above the engine's height are only sent"
                    + " once in sight (works without a restart).");
        }
        getServer().getPluginManager().registerEvents(monitor, this);
        getServer().getPluginManager().registerEvents(new LayerEvents(), this);
        if (Sched.folia()) {
            Sched.globalTimer(this, () -> ticks++, 1L, 1L);
            for (Player p : getServer().getOnlinePlayers()) startPlayer(p);
        } else {
            Sched.globalTimer(this, () -> layer.tick(++ticks), 1L, 1L);
        }
        Sched.globalTimer(this, monitor::cleanup, 20L * 300, 20L * 300);
        new SentinelCommand(this, "ax", msg, this::reload, this::stats)
                .sub("status", "status", "status", "engine va qatlam holati", (s, l, a) -> status(s))
                .sub("apply", "apply", "apply [--dry-run]", "paper-world.yml ga sozlamalarni yozish",
                        (s, l, a) -> applyAll(a.length > 0 && a[0].equalsIgnoreCase("--dry-run")).forEach(line -> msg.raw(s, "&7" + line)),
                        (s, a) -> a.length == 1 ? List.of("--dry-run") : List.of())
                .sub("stats", "stats", "stats <o'yinchi>", "o'yinchining qazish statistikasi", this::stats, SentinelCommand.firstPlayer())
                .sub("testflag", "testflag", "testflag <o'yinchi>", "sinov flagi (jazosiz)", this::testFlag, SentinelCommand.firstPlayer())
                .register("sax");
        // The 1.0.0 jar was called SentinelXray; both together double every alert and fight over paper-world.yml.
        for (String old : List.of("SentinelXray", "SentinelX-ray")) {
            if (getServer().getPluginManager().getPlugin(old) != null) {
                getLogger().severe("The old " + old + " plugin is also installed. Delete its jar from plugins/ and restart;"
                        + " running both duplicates alerts and both rewrite paper-world.yml.");
            }
        }
        if (getConfig().getBoolean("engine.auto-apply", true)) {
            List<String> lines = applyAll(false);
            lines.forEach(getLogger()::info);
        }
        pending.clear();
        for (World w : getServer().getWorlds()) {
            if (!eligible(w)) continue;
            String line = worldStatus(w);
            if (needsAction(line)) { pending.add(line); getLogger().warning("Anti-xray NOT active: " + line); }
            else getLogger().info(line);
        }
        if (!pending.isEmpty()) {
            boolean noEngine = pending.stream().anyMatch(l -> l.contains(NO_ENGINE));
            getLogger().warning((layer.active() ? "Ores outside los.blocks are" : "Ores are") + " still sent to x-ray clients. "
                    + (noEngine ? "Update Paper; a restart alone does not help." : getConfig().getBoolean("engine.auto-apply", true) ? "Restart Paper once to activate the engine."
                    : "Run /sax apply, then restart Paper."));
            getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener() {
                @org.bukkit.event.EventHandler public void join(org.bukkit.event.player.PlayerJoinEvent e) {
                    if (pending.isEmpty() || !e.getPlayer().hasPermission("sentinel.ax.status")) return;
                    msg.send(e.getPlayer(), "&cAnti-xray hali faol emas: &f" + String.join(" | ", pending) + "&c. /sax status");
                }
            }, this);
        }
    }

    @Override public void onDisable() {
        if (layer != null) layer.releaseAll();
        playerTasks.values().forEach(Sched.Task::cancel);
        playerTasks.clear();
        Sched.cancelAll(this);
    }

    /** Folia: each player's ores are handled on its own region thread, with an equal share of the budget. */
    private void startPlayer(Player p) {
        Sched.Task old = playerTasks.put(p.getUniqueId(), Sched.entityTimer(this, p, () -> {
            int n = Math.max(1, getServer().getOnlinePlayers().size());
            layer.tickPlayer(p, ticks, System.nanoTime() + Math.max(30_000L, layer.microsPerTick() * 1000L / n));
        }, 1L, 1L));
        if (old != null) old.cancel();
    }

    /** Hooks players into the line-of-sight layer and keeps its view in step with their chunks and worlds. */
    private final class LayerEvents implements org.bukkit.event.Listener {
        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
        public void join(org.bukkit.event.player.PlayerJoinEvent e) {
            layer.inject(e.getPlayer());
            if (Sched.folia()) startPlayer(e.getPlayer());
        }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void quit(org.bukkit.event.player.PlayerQuitEvent e) {
            Sched.Task t = playerTasks.remove(e.getPlayer().getUniqueId());
            if (t != null) t.cancel();
            layer.remove(e.getPlayer());
        }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void unload(io.papermc.paper.event.packet.PlayerChunkUnloadEvent e) {
            layer.chunkUnloaded(e.getPlayer(), e.getChunk().getX(), e.getChunk().getZ());
        }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void world(org.bukkit.event.player.PlayerChangedWorldEvent e) { layer.resetView(e.getPlayer()); }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void respawn(org.bukkit.event.player.PlayerRespawnEvent e) { layer.resetView(e.getPlayer()); }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
        public void broken(org.bukkit.event.block.BlockBreakEvent e) { layer.broken(e.getBlock()); }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
        public void placed(org.bukkit.event.block.BlockPlaceEvent e) { layer.placed(e.getBlockPlaced(), e.getPlayer()); }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
        public void exploded(org.bukkit.event.entity.EntityExplodeEvent e) { for (var b : e.blockList()) layer.broken(b); }

        /** Worlds loaded later (Multiverse...) get the engine settings too; they apply at the next restart. */
        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void worldLoad(org.bukkit.event.world.WorldLoadEvent e) {
            if (!eligible(e.getWorld()) || !getConfig().getBoolean("engine.auto-apply", true)) return;
            try {
                Path path = EngineProbe.configFile(e.getWorld());
                if (WorldConfigWriter.apply(path, desired(e.getWorld()), featureSeeds(), false) != WorldConfigWriter.Result.UNCHANGED) {
                    getLogger().info(e.getWorld().getName() + ": engine settings written to " + path + " (active after a restart;"
                            + " the line-of-sight layer already protects it)");
                }
            } catch (IOException | InvalidConfigurationException | RuntimeException ex) {
                getLogger().warning("Cannot configure " + e.getWorld().getName() + ": " + ex);
            }
        }
    }

    /** Worlds whose engine is not running as configured, as status lines (shown to admins on join). */
    private final List<String> pending = new ArrayList<>();

    static final String NO_ENGINE = "this Paper build has no working anti-xray engine, update Paper to a stable build";

    static boolean needsAction(String statusLine) {
        return statusLine.contains(NO_ENGINE) || statusLine.contains("not applied") || statusLine.contains("restart Paper") || statusLine.contains("unreadable");
    }

    private void reloadSettings() {
        reloadConfig();
        msg.load(getConfig().getConfigurationSection("messages"));
        var bundled = getResource("config.yml");
        if (bundled != null) {
            getConfig().setDefaults(YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(bundled, java.nio.charset.StandardCharsets.UTF_8)));
        }
        ConfigurationSection d = getConfig().getConfigurationSection("detection");
        monitor.configure(d == null ? new YamlConfiguration() : d, getLogger()::warning);
    }

    private void reload() {
        reloadSettings();
        ConfigurationSection los = getConfig().getConfigurationSection("los");
        layer.reload(los == null ? new YamlConfiguration() : los, getLogger()::warning);
    }

    private java.util.Map<String, Object> stats() {
        java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("Ko'rish chizig'i qatlami", layer.active() ? "yoqilgan" : "o'chiq");
        out.put("Kuzatilayotgan o'yinchilar", monitor.tracked());
        out.put("Flaglar", monitor.flags());
        return out;
    }

    static boolean eligible(World w) {
        return w.getEnvironment() == World.Environment.NORMAL || w.getEnvironment() == World.Environment.NETHER;
    }

    private EngineSettings desired(World w) {
        return desired(w.getEnvironment() == World.Environment.NETHER ? "nether" : "overworld");
    }

    /**
     * With the line-of-sight layer on, the engine runs in mode 1: it hides ores that touch no air and the layer hides
     * the rest, so an x-ray client sees no valuable ore at all. Modes 2/3 would add fake ores by the thousand, which
     * the layer would then have to track one by one.
     */
    private EngineSettings desired(String dimension) {
        ConfigurationSection engine = getConfig().getConfigurationSection("engine");
        if (engine == null) engine = new YamlConfiguration();
        EngineSettings s = EngineSettings.from(engine, dimension, getLogger()::warning);
        if (layer != null && layer.active() && s.mode() != 1) {
            s = new EngineSettings(1, s.maxBlockHeight(), s.updateRadius(), s.lavaObscures(), s.usePermission(), s.hiddenBlocks(), s.replacementBlocks());
        }
        return s;
    }

    private Boolean featureSeeds() {
        String v = getConfig().getString("engine.random-feature-seeds", "unchanged");
        return switch (v.toLowerCase(Locale.ROOT)) {
            case "true" -> Boolean.TRUE;
            case "false" -> Boolean.FALSE;
            default -> null;
        };
    }

    /** One line per eligible world: running engine, file state, whether a restart is pending. */
    String worldStatus(World w) {
        EngineProbe.Running run = EngineProbe.running(w);
        EngineSettings want = desired(w);
        String file;
        try {
            Path path = EngineProbe.configFile(w);
            boolean ok = WorldConfigWriter.matches(path, want, featureSeeds());
            boolean live = run.mode() == want.mode() && (run.maxBlockHeight() < 0 || run.maxBlockHeight() == want.maxBlockHeight());
            file = run.mode() == EngineProbe.MISSING ? NO_ENGINE
                    : !ok ? "config not applied (/sax apply)"
                    : run.mode() < 0 ? "config applied (running engine could not be read on this Paper build)"
                    : live ? "config applied" : "config applied, restart Paper to activate";
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            file = "config unreadable: " + e.getMessage();
        }
        return w.getName() + ": running " + run.detail()
                + (run.maxBlockHeight() > 0 ? " up to y=" + run.maxBlockHeight() : "") + "; " + file;
    }

    /** Read-only status for SentinelGuard. */
    public String getProtectionStatus() {
        List<String> parts = new ArrayList<>();
        for (World w : getServer().getWorlds()) {
            if (!eligible(w)) continue;
            EngineProbe.Running run = EngineProbe.running(w);
            parts.add(w.getName() + "=" + (run.active() ? "mode " + run.mode() : run.mode() == 0 ? "off"
                    : run.mode() == EngineProbe.MISSING ? "no engine in this Paper build" : "unknown"));
        }
        return String.join(", ", parts) + "; " + layer.status() + "; mining analysis " + (monitor.enabled() ? "on" : "off")
                + " (" + monitor.flags() + " flags)";
    }

    private List<String> applyAll(boolean dryRun) {
        List<String> out = new ArrayList<>();
        // Defaults for every world without its own setting: worlds created later and Multiverse worlds.
        try {
            Path defaults = Path.of("config", "paper-world-defaults.yml");
            if (java.nio.file.Files.isRegularFile(defaults)) {
                WorldConfigWriter.Result r = WorldConfigWriter.apply(defaults, desired("overworld"), featureSeeds(), dryRun);
                out.add("defaults: " + (r == WorldConfigWriter.Result.UNCHANGED ? "already up to date"
                        : dryRun ? "would change " + defaults : "written to " + defaults + " (restart Paper to activate)"));
            }
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            out.add("defaults: failed - " + e.getMessage());
        }
        for (World w : getServer().getWorlds()) {
            if (!eligible(w)) continue;
            try {
                Path path = EngineProbe.configFile(w);
                WorldConfigWriter.Result r = WorldConfigWriter.apply(path, desired(w), featureSeeds(), dryRun);
                out.add(w.getName() + ": " + (r == WorldConfigWriter.Result.UNCHANGED ? "already up to date"
                        : dryRun ? "would change " + path : "written to " + path + " (restart Paper to activate)"));
            } catch (IOException | InvalidConfigurationException | RuntimeException e) {
                out.add(w.getName() + ": failed - " + e.getMessage());
                getLogger().warning("Cannot configure " + w.getName() + ": " + e);
            }
        }
        return out;
    }

    private void status(CommandSender sender) {
        pending.clear();
        for (World w : getServer().getWorlds()) {
            if (!eligible(w)) continue;
            String line = worldStatus(w);
            if (needsAction(line)) pending.add(line);
            msg.raw(sender, (needsAction(line) ? "&c" : "&7") + line);
        }
        msg.raw(sender, "&7" + layer.status());
        msg.raw(sender, "&7mining analysis: &f" + (monitor.enabled() ? "on" : "off") + "&7, players tracked: &f"
                + monitor.tracked() + "&7, flags: &f" + monitor.flags());
    }

    private void stats(CommandSender sender, String label, String[] args) {
        if (args.length != 1) { msg.key(sender, "usage", "label", label, "usage", "stats <o'yinchi>"); return; }
        // Only players who mined here have stats, so they are online or in the user cache. getOfflinePlayer(name)
        // could ask Mojang for an unknown name and freeze the server thread.
        Player online = Bukkit.getPlayerExact(args[0]);
        var target = online != null ? online : Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) { msg.key(sender, "player-not-found"); return; }
        msg.send(sender, "&f" + args[0] + "&7: " + monitor.stats(target.getUniqueId()));
    }

    private void testFlag(CommandSender sender, String label, String[] args) {
        Player p = args.length == 1 ? Bukkit.getPlayerExact(args[0]) : null;
        if (p == null) { msg.key(sender, "usage", "label", label, "usage", "testflag <o'yinchi>"); return; }
        monitor.report(p, 50, "test flag from " + sender.getName(), true);
        msg.send(sender, "&7Sinov flagi yuborildi: &f" + p.getName());
    }
}
