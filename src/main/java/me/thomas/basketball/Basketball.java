package me.thomas.basketball;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.TimeUnit;

/**
 * Basketball for Folia.
 *
 * <p>Threading rules this plugin follows, because Folia owns four different kinds of thread:
 * <ul>
 *   <li>Ball flight is ticked by the scheduler attached to the ball entity itself, so position and
 *       velocity are only ever read by the thread that owns that region.</li>
 *   <li>Match state is only mutated on the global region thread, which serialises every score,
 *       timer tick and match transition.</li>
 *   <li>Players are only teleported, given items and have their scoreboard touched from their own
 *       entity scheduler.</li>
 *   <li>Court block changes, particles and sounds are dispatched to the owning region.</li>
 * </ul>
 * Nothing here reads an entity it does not own, and nothing uses the legacy
 * {@code BukkitScheduler}, which does not exist on Folia.
 */
public final class Basketball extends JavaPlugin {

    /** Where the ready-made basketball resource pack lives, if the server has not hosted its own. */
    public static final String RESOURCE_PACK_URL =
            "https://github.com/tkras51/Basketball-Plugin/raw/main/Basketball-ResourcePack.zip";

    private volatile Settings settings;
    private BallItems ballItems;
    private HoopManager hoops;
    private CourtManager courts;
    private BallManager balls;
    private MatchManager matches;
    private StatsStore stats;
    private ShotManager shots;
    private Animations animations;
    private HoopVisuals visuals;
    private ResourcePacks resourcePacks;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.read(getConfig());

        ballItems = new BallItems(this);
        hoops = new HoopManager(this);
        courts = new CourtManager(this);
        stats = new StatsStore(this);
        matches = new MatchManager(this);
        balls = new BallManager(this);
        animations = new Animations(this);
        shots = new ShotManager(this);
        visuals = new HoopVisuals(this);
        resourcePacks = new ResourcePacks(this);

        hoops.load();
        courts.load();
        stats.load();

        // A crash mid-match can leave the invisible court wall behind; clear any that is left.
        for (Court court : courts.all()) CourtLock.cleanStale(this, court);

        getServer().getPluginManager().registerEvents(new BallListener(this), this);
        getServer().getPluginManager().registerEvents(new GuiListener(), this);
        getServer().getPluginManager().registerEvents(resourcePacks, this);
        visuals.restart();

        PluginCommand command = getCommand("basketball");
        if (command == null) {
            getLogger().severe("Command 'basketball' is missing from plugin.yml; disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        BasketballCommand handler = new BasketballCommand(this);
        command.setExecutor(handler);
        command.setTabCompleter(handler);

        // Stats are written from an async thread from a snapshot, so no region thread blocks on IO.
        Bukkit.getAsyncScheduler().runAtFixedRate(this, task -> stats.save(), 5L, 5L, TimeUnit.MINUTES);

        getLogger().info("Basketball enabled: " + hoops.all().size() + " hoop(s), "
                + courts.all().size() + " court(s).");
    }

    @Override
    public void onDisable() {
        if (balls != null) balls.stop();
        if (shots != null) shots.stop();
        if (visuals != null) visuals.stop();
        if (matches != null) matches.shutdown();
        if (stats != null) stats.save();
    }

    /** Must be called on the global region thread. */
    void reloadAll() {
        reloadConfig();
        settings = Settings.read(getConfig());
        hoops.load();
        courts.load();
        visuals.restart();
    }

    Settings settings() {
        Settings current = settings;
        return current == null ? Settings.read(getConfig()) : current;
    }

    BallItems ballItems() {
        return ballItems;
    }

    HoopManager hoops() {
        return hoops;
    }

    CourtManager courts() {
        return courts;
    }

    BallManager balls() {
        return balls;
    }

    MatchManager matches() {
        return matches;
    }

    StatsStore stats() {
        return stats;
    }

    ShotManager shots() {
        return shots;
    }

    Animations animations() {
        return animations;
    }

    HoopVisuals visuals() {
        return visuals;
    }

    ResourcePacks resourcePacks() {
        return resourcePacks;
    }

    static net.kyori.adventure.text.Component prefix() {
        return net.kyori.adventure.text.Component.text("[Basketball] ",
                net.kyori.adventure.text.format.NamedTextColor.GOLD);
    }
}
