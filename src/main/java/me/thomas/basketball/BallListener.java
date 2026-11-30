package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Turns right/left clicks into shots and steals.
 *
 * <p>Shooting never looks at what the crosshair is pointing at. Right-clicking the air, right
 * clicking a block six blocks away and right-clicking the sky all take the same path, and the
 * handler runs at {@link EventPriority#LOWEST} without {@code ignoreCancelled} so a protection or
 * region plugin cancelling an air click cannot swallow the shot. The ball is also found in either
 * hand, so holding it off-hand works too.
 *
 * <p>With empty hands in a match, a right-click is a reach-in steal attempt instead.
 */
public final class BallListener implements Listener {

    private final Basketball plugin;

    BallListener(Basketball plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        boolean left = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        boolean right = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        if (!left && !right) return;

        Player player = event.getPlayer();
        EquipmentSlot hand = ballHand(player);

        // Empty hands in a live match: reach in and try to take the ball.
        if (hand == null) {
            if (!right || event.getHand() != EquipmentSlot.HAND) return;
            Match match = plugin.matches().matchOf(player);
            if (match == null) return;
            event.setCancelled(true);
            match.trySteal(player);
            return;
        }

        // Both hands fire an event per click; only the hand holding the ball may act.
        if (event.getHand() != null && event.getHand() != hand) return;

        // Right-clicks never reach vanilla, so the ball cannot place a block or open a chest.
        // A left-click is only swallowed while the meter is running; otherwise mining still works.
        if (right || plugin.shots().isMetering(player)) {
            event.setCancelled(true);
        }

        if (!player.hasPermission("basketball.use")) {
            player.sendActionBar(Component.text("You cannot use basketballs.", NamedTextColor.RED));
            return;
        }

        // Left-click is the release. The swing always reaches the server, so a shot can be let go
        // while looking straight up, straight down, or at nothing at all.
        if (left) {
            if (plugin.shots().isMetering(player)) {
                plugin.shots().click(player);
            }
            return;
        }

        if (player.isSneaking()) {
            plugin.shots().pumpFake(player);
            return;
        }

        if (plugin.shots().isMetering(player)) {
            plugin.shots().click(player);
            return;
        }

        if (!plugin.balls().ready(player)) {
            player.sendActionBar(Component.text("Give the last shot a moment…",
                    NamedTextColor.GRAY));
            return;
        }
        plugin.shots().click(player);
    }

    /** Sneaking during the meter is a pump fake, even if the click itself never arrives. */
    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Player player = event.getPlayer();
        if (!plugin.shots().isMetering(player)) return;
        if (ballHand(player) == null) return;
        plugin.shots().pumpFake(player);
    }

    private EquipmentSlot ballHand(Player player) {
        ItemStack main = player.getInventory().getItemInMainHand();
        if (plugin.ballItems().isBall(main)) return EquipmentSlot.HAND;
        ItemStack off = player.getInventory().getItemInOffHand();
        if (plugin.ballItems().isBall(off)) return EquipmentSlot.OFF_HAND;
        return null;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.shots().cancel(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball ball)) return;
        if (!ball.getPersistentDataContainer().has(plugin.ballItems().ballKey(),
                PersistentDataType.BYTE)) return;

        Location at = ball.getLocation();
        plugin.balls().land(ball, at);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!plugin.ballItems().isBall(event.getItem().getItemStack())) return;

        // In a match the ball changes hands, and the shot clock with it.
        plugin.matches().onPickup(player);

        player.sendActionBar(Component.text(
                "Basketball — right-click to shoot, left-click to release", NamedTextColor.GOLD));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.4f);
    }
}
