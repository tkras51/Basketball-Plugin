package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Sends the basketball resource pack to players, when the server has one configured.
 *
 * <p>The pack is what turns the ball from a magma cube into an actual basketball. Server owners can
 * either set {@code resource-pack.url} here so players get it automatically, or hand out the
 * download link with {@code /bb pack}. An empty URL means the plugin never touches resource packs.
 *
 * <p>Sending happens on the joining player's scheduler, because that is the only thread Folia lets
 * you touch a player from.
 */
public final class ResourcePacks implements Listener {

    private final Basketball plugin;

    ResourcePacks(Basketball plugin) {
        this.plugin = plugin;
    }

    String url() {
        String configured = plugin.settings().resourcePackUrl();
        return configured == null || configured.isBlank() ? Basketball.RESOURCE_PACK_URL : configured.trim();
    }

    boolean configured() {
        String configured = plugin.settings().resourcePackUrl();
        return configured != null && !configured.isBlank();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (!configured()) return;

        Player player = event.getPlayer();
        String url = url();
        boolean force = plugin.settings().resourcePackForce();

        Sched.onEntity(plugin, player, () -> {
            player.setResourcePack(url, null, force,
                    Component.text("Basketball — ball textures", NamedTextColor.GOLD));
            player.sendMessage(Basketball.prefix().append(Component.text(
                    "This server uses the basketball resource pack so the ball is not a magma cube.",
                    NamedTextColor.GRAY)));
        });
    }
}
