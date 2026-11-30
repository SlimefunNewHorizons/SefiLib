package dev.sefiraat.sefilib.entity.display;

import dev.sefiraat.sefilib.persistence.StringListDataType;
import com.github.drakescraft_labs.slimefun4.libraries.dough.data.persistent.PersistentDataAPI;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Interaction;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

public class DisplayGroup {

    // todo Don't like this - can we offload key to the plugin
    private static final NamespacedKey KEY_LIST = new NamespacedKey("sefilib", "child_display_list");
    private static final NamespacedKey KEY_NAMES = new NamespacedKey("sefilib", "child_display_names");
    @Nonnull
    private final Interaction parentDisplay;
    private final Map<String, Display> displays = new HashMap<>();

    public DisplayGroup(@Nonnull Location location) {
        this(location, 1, 1);
    }

    public DisplayGroup(@Nonnull Location location, float height, float width) {
        parentDisplay = (Interaction) location.getWorld().spawnEntity(location, EntityType.INTERACTION);
        parentDisplay.setInteractionHeight(height);
        parentDisplay.setInteractionWidth(width);
        applyLists(new ArrayList<>(), new ArrayList<>());
    }

    public DisplayGroup(@Nonnull Interaction textDisplay) {
        parentDisplay = textDisplay;

        final List<String> childList = getChildList();
        final List<String> childNames = getChildNames();

        if (childList == null || childNames == null) {
            throw new IllegalArgumentException("This display was never part of a group");
        }
        if (childList.size() != childNames.size()) {
            throw new IllegalStateException("This display's memory has been borked");
        }

        // Older builds appended an entry on every addDisplay/removeDisplay, so a group could carry
        // thousands of stale entries that every load resolved again. Compact them once and save.
        if (pruneStaleRepeats(childList, childNames, uuid -> resolveChild(uuid) != null)) {
            applyLists(childList, childNames);
        }

        for (int i = 0; i < childList.size(); i++) {
            if (resolveChild(childList.get(i)) instanceof Display display) {
                this.displays.put(childNames.get(i), display);
            }
        }
    }

    @Nullable
    private Entity resolveChild(@Nonnull String rawUuid) {
        final UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException exception) {
            return null;
        }
        // Children sit next to their parent, so a world lookup avoids scanning every world.
        final Entity entity = parentDisplay.getWorld().getEntity(uuid);
        return entity == null || entity.isDead() ? null : entity;
    }

    /**
     * Drops the dead entries of every name that appears more than once, keeping at least one
     * entry per name. Names that appear once are never touched: their child may only be in a
     * chunk that is not loaded yet. Both lists stay index-aligned.
     *
     * @return {@code true} if any entry was removed
     */
    static boolean pruneStaleRepeats(@Nonnull List<String> childList,
                                     @Nonnull List<String> childNames,
                                     @Nonnull Predicate<String> isAlive
    ) {
        final Map<String, Integer> counts = new HashMap<>();
        for (String name : childNames) {
            counts.merge(name, 1, Integer::sum);
        }
        if (counts.size() == childNames.size()) {
            return false;
        }
        boolean pruned = false;
        for (int i = childNames.size() - 1; i >= 0; i--) {
            final String name = childNames.get(i);
            if (counts.get(name) > 1 && !isAlive.test(childList.get(i))) {
                childList.remove(i);
                childNames.remove(i);
                counts.merge(name, -1, Integer::sum);
                pruned = true;
            }
        }
        return pruned;
    }

    /**
     * Removes every entry registered under {@code name}. Both lists stay index-aligned.
     */
    static void removeName(@Nonnull List<String> childList,
                           @Nonnull List<String> childNames,
                           @Nonnull String name
    ) {
        for (int i = childNames.size() - 1; i >= 0; i--) {
            if (name.equals(childNames.get(i))) {
                childList.remove(i);
                childNames.remove(i);
            }
        }
    }

    @Nonnull
    public Interaction getParentDisplay() {
        return parentDisplay;
    }

    public UUID getParentUUID() {
        return parentDisplay.getUniqueId();
    }

    public Location getLocation() {
        return parentDisplay.getLocation();
    }

    public Map<String, Display> getDisplays() {
        return Collections.unmodifiableMap(displays);
    }

    public void addDisplay(@Nonnull String name, @Nonnull Display display) {
        final List<String> childList = getChildList();
        final List<String> childNames = getChildNames();
        if (childList == null || childNames == null) {
            throw new IllegalArgumentException("This display doesn't appear to have a group");
        }
        // A name is one slot: re-adding it replaces the previous child instead of stacking entries.
        removeName(childList, childNames, name);
        childList.add(display.getUniqueId().toString());
        childNames.add(name);
        applyLists(childList, childNames);

        final Display previous = this.displays.put(name, display);
        if (previous != null && !previous.getUniqueId().equals(display.getUniqueId())) {
            previous.remove();
        }
    }

    @Nullable
    public Display removeDisplay(@Nonnull String name) {
        final Display display = this.displays.remove(name);
        if (display == null) {
            return display;
        }
        final List<String> childList = getChildList();
        final List<String> childNames = getChildNames();
        if (childList == null || childNames == null) {
            throw new IllegalArgumentException("This display doesn't appear to have a group");
        }
        // This used to append the entry again, so both lists grew on every removal.
        removeName(childList, childNames, name);
        applyLists(childList, childNames);
        return display;
    }

    public void killDisplay(@Nonnull String name) {
        Display display = removeDisplay(name);
        if (display != null) {
            display.remove();
        }
    }

    public void remove() {
        displays.forEach((s, display) -> display.remove());
        parentDisplay.remove();
    }

    public void teleport(@Nonnull Location location) {
        this.displays.forEach((s, display) -> {
            final Location offset = getParentDisplay().getLocation().subtract(display.getLocation());
            display.teleport(location.clone().add(offset));
        });
        this.getParentDisplay().teleport(location);
    }

    @Nullable
    private List<String> getChildList() {
        return PersistentDataAPI.get(parentDisplay, KEY_LIST, StringListDataType.TYPE);
    }

    @Nullable
    private List<String> getChildNames() {
        return PersistentDataAPI.get(parentDisplay, KEY_NAMES, StringListDataType.TYPE);
    }

    private void applyLists(@Nonnull List<String> childList, @Nonnull List<String> childNames) {
        PersistentDataAPI.set(parentDisplay, KEY_LIST, StringListDataType.TYPE, childList);
        PersistentDataAPI.set(parentDisplay, KEY_NAMES, StringListDataType.TYPE, childNames);
    }

    @Nullable
    public static DisplayGroup fromUUID(@Nonnull UUID uuid) {
        Entity entity = Bukkit.getEntity(uuid);
        if (entity == null || entity.isDead() || !(entity instanceof Interaction display)) {
            return null;
        }
        return fromInteraction(display);
    }

    @Nullable
    public static DisplayGroup fromInteraction(@Nonnull Interaction interaction) {
        if (PersistentDataAPI.has(interaction, KEY_LIST, StringListDataType.TYPE)) {
            return new DisplayGroup(interaction);
        } else {
            return null;
        }
    }
}
