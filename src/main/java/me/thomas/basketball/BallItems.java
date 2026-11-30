package me.thomas.basketball;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/**
 * Basketball items are identified by a persistent data tag, never by display name, so renamed
 * items cannot fake a ball and a resource pack cannot break scoring.
 */
public final class BallItems {

    private final Basketball plugin;
    private final NamespacedKey ballKey;
    private final NamespacedKey shooterKey;

    BallItems(Basketball plugin) {
        this.plugin = plugin;
        this.ballKey = new NamespacedKey(plugin, "basketball");
        this.shooterKey = new NamespacedKey(plugin, "shooter");
    }

    public ItemStack create() {
        ItemStack item = new ItemStack(plugin.settings().ballMaterial(), 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("Basketball", NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Right-click: start your shot meter", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Right-click again: release in the GREEN", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Sneak + right-click: pump fake", NamedTextColor.DARK_GRAY)
                            .decoration(TextDecoration.ITALIC, false)));
            meta.getPersistentDataContainer().set(ballKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isBall(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(ballKey, PersistentDataType.BYTE);
    }

    public NamespacedKey ballKey() {
        return ballKey;
    }

    public NamespacedKey shooterKey() {
        return shooterKey;
    }
}
