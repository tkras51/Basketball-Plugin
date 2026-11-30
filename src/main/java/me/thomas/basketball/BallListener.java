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
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

public final class BallListener implements Listener {

    private final Basketball plugin;

    BallListener(Basketball plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!plugin.ballItems().isBall(hand)) return;

        event.setCancelled(true);

        if (!player.hasPermission("basketball.use")) {
            player.sendActionBar(Component.text("You cannot use basketballs.", NamedTextColor.RED));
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

        player.sendActionBar(Component.text("Basketball — right-click to start a shot",
                NamedTextColor.GOLD));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.4f);
    }
}
