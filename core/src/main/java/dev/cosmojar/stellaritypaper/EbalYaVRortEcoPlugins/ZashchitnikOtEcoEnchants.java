package dev.cosmojar.stellaritypaper.EbalYaVRortEcoPlugins;

import com.willfp.eco.core.display.DisplayContext;
import com.willfp.eco.core.display.DisplayModule;
import com.willfp.eco.core.display.DisplayProperties;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * A protective class for Eco modules (EnchantDisplay, ItemFlagDisplay и др.).
 * Intercepts display/revert calls and blocks incompatible modules for all Stellarity items,
 * while safely allowing ReforgesDisplay and protecting Stellarity's itemName/TranslatableComponent lore.
 */
@SuppressWarnings("UnstableApiUsage")
public final class ZashchitnikOtEcoEnchants extends DisplayModule {

    private final DisplayModule delegat;
    private final boolean allowForStellarity;

    public ZashchitnikOtEcoEnchants(final DisplayModule delegat) {
        super(delegat.getPlugin(), delegat.getWeight());
        this.delegat = delegat;
        this.allowForStellarity = isReforgesModule(delegat);
    }

    private static boolean isReforgesModule(final DisplayModule mod) {
        if (mod == null) {
            return false;
        }
        if (mod.getClass().getName().startsWith("com.willfp.reforges.")) {
            return true;
        }
        try {
            return "Reforges".equalsIgnoreCase(mod.getPluginName());
        } catch (final Throwable ignored) {
            return false;
        }
    }

    /**
     * Modern Eco display method (2026.39+).
     */
    @Override
    public void display(final DisplayContext context) {
        if (context == null) {
            return;
        }
        final ItemStack item = context.getItemStack();
        if (!ecohook.etoPredmetStellarity(item)) {
            delegat.display(context);
            return;
        }
        if (!allowForStellarity) {
            return;
        }

        final Component baseItemName = captureBaseItemNameIfNoCustomName(item);
        delegat.display(context);
        preserveItemNameInDisplay(item, baseItemName);
    }

    /**
     * Legacy Eco display method without player context (scheduled for removal in 2027.39).
     */
    @Override
    @SuppressWarnings({"deprecation", "removal"})
    public void display(final ItemStack item, final Object... args) {
        if (!ecohook.etoPredmetStellarity(item)) {
            delegat.display(item, args);
            return;
        }
        if (!allowForStellarity) {
            return;
        }

        final Component baseItemName = captureBaseItemNameIfNoCustomName(item);
        delegat.display(item, args);
        preserveItemNameInDisplay(item, baseItemName);
        ecohook.pochiniLoreKeepForeign(item);
    }

    /**
     * Legacy Eco display method with player context (scheduled for removal in 2027.39).
     */
    @Override
    @SuppressWarnings({"deprecation", "removal"})
    public void display(final ItemStack item, final Player player, final Object... args) {
        if (!ecohook.etoPredmetStellarity(item)) {
            delegat.display(item, player, args);
            return;
        }
        if (!allowForStellarity) {
            return;
        }

        final Component baseItemName = captureBaseItemNameIfNoCustomName(item);
        delegat.display(item, player, args);
        preserveItemNameInDisplay(item, baseItemName);
        ecohook.pochiniLoreKeepForeign(item);
    }

    /**
     * Legacy Eco display method with player context and properties (scheduled for removal in 2027.39).
     */
    @Override
    @SuppressWarnings({"deprecation", "removal"})
    public void display(final ItemStack item, final Player player, final DisplayProperties props, final Object... args) {
        if (!ecohook.etoPredmetStellarity(item)) {
            delegat.display(item, player, props, args);
            return;
        }
        if (!allowForStellarity) {
            return;
        }

        final Component baseItemName = captureBaseItemNameIfNoCustomName(item);
        delegat.display(item, player, props, args);
        preserveItemNameInDisplay(item, baseItemName);
        ecohook.pochiniLoreKeepForeign(item);
    }

    /**
     * Legacy Eco revert method (scheduled for removal in 2027.39).
     */
    @Override
    @SuppressWarnings({"deprecation", "removal"})
    public void revert(final ItemStack item) {
        if (!ecohook.etoPredmetStellarity(item)) {
            delegat.revert(item);
            return;
        }
        if (!allowForStellarity) {
            return;
        }

        delegat.revert(item);
        cleanupRevertedCustomName(item);
    }

    @Override
    public Object[] generateVarArgs(final ItemStack item) {
        if (!ecohook.etoPredmetStellarity(item)) {
            return delegat.generateVarArgs(item);
        }
        if (allowForStellarity) {
            return delegat.generateVarArgs(item);
        }
        return null;
    }

    private static Component captureBaseItemNameIfNoCustomName(final ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        final ItemMeta meta = item.getItemMeta();
        if (meta == null || meta.hasDisplayName() || !meta.hasItemName()) {
            return null;
        }
        return meta.itemName();
    }

    private static void preserveItemNameInDisplay(final ItemStack item, final Component baseItemName) {
        if (baseItemName == null || item == null || !item.hasItemMeta()) {
            return;
        }
        final ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return;
        }
        final Component displayName = meta.displayName();
        if (displayName == null) {
            return;
        }
        final Component fixed = replaceMinecraftItemFallback(displayName, baseItemName);
        if (fixed != displayName) {
            meta.displayName(fixed.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            item.setItemMeta(meta);
        }
    }

    private static void cleanupRevertedCustomName(final ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return;
        }
        final ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasItemName() || !meta.hasDisplayName()) {
            return;
        }
        final Component displayName = meta.displayName();
        final Component itemName = meta.itemName();
        if (displayName != null && isRevertedDefaultName(displayName, itemName)) {
            meta.displayName(null);
            item.setItemMeta(meta);
        }
    }

    private static Component replaceMinecraftItemFallback(final Component component, final Component baseItemName) {
        if (component instanceof TranslatableComponent tc && tc.key().startsWith("item.minecraft.")) {
            return baseItemName;
        }
        final List<Component> children = component.children();
        if (children.isEmpty()) {
            return component;
        }
        boolean changed = false;
        final List<Component> updated = new ArrayList<>(children.size());
        for (final Component child : children) {
            final Component replaced = replaceMinecraftItemFallback(child, baseItemName);
            if (replaced != child) {
                changed = true;
            }
            updated.add(replaced);
        }
        return changed ? component.children(updated) : component;
    }

    private static boolean isRevertedDefaultName(final Component displayName, final Component itemName) {
        if (displayName.equals(itemName)) {
            return true;
        }
        Component current = displayName;
        while (current instanceof TextComponent tc && tc.content().isEmpty() && current.children().size() == 1) {
            current = current.children().get(0);
            if (current.equals(itemName)) {
                return true;
            }
        }
        if (current instanceof TranslatableComponent tc) {
            final String key = tc.key();
            return key.startsWith("item.minecraft.") || key.startsWith("item.stellarity.");
        }
        return false;
    }

    @Override
    public boolean equals(final Object obj) {
        if (this == obj) return true;
        if (obj == delegat) return true;
        if (obj instanceof ZashchitnikOtEcoEnchants other) {
            return delegat.equals(other.delegat);
        }
        return delegat.equals(obj);
    }

    @Override
    public int hashCode() {
        return delegat.hashCode();
    }
}
