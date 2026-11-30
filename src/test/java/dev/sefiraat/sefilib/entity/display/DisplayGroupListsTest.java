package dev.sefiraat.sefilib.entity.display;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisplayGroupListsTest {

    @Test
    void removeNameDropsEverySlotWithThatNameAndKeepsListsAligned() {
        List<String> ids = new ArrayList<>(List.of("a", "b", "c", "d"));
        List<String> names = new ArrayList<>(List.of("drop_1", "plant", "drop_1", "drop_2"));

        DisplayGroup.removeName(ids, names, "drop_1");

        assertEquals(List.of("b", "d"), ids);
        assertEquals(List.of("plant", "drop_2"), names);
    }

    @Test
    void addRemoveCycleNoLongerGrowsTheLists() {
        List<String> ids = new ArrayList<>(List.of("plant-id"));
        List<String> names = new ArrayList<>(List.of("plant"));

        for (int cycle = 0; cycle < 100; cycle++) {
            // addDisplay: replace the slot, then append
            DisplayGroup.removeName(ids, names, "drop_1");
            ids.add("drop-" + cycle);
            names.add("drop_1");
            // removeDisplay
            DisplayGroup.removeName(ids, names, "drop_1");
        }

        assertEquals(List.of("plant-id"), ids);
        assertEquals(List.of("plant"), names);
    }

    @Test
    void pruneDropsDeadRepeatsButKeepsLiveAndSingleNames() {
        // Legacy shape: every add and remove appended, so drop_1 holds stale copies.
        List<String> ids = new ArrayList<>(List.of("p", "old", "old", "live", "far"));
        List<String> names = new ArrayList<>(List.of("plant", "drop_1", "drop_1", "drop_1", "name"));
        Set<String> alive = Set.of("p", "live");

        assertTrue(DisplayGroup.pruneStaleRepeats(ids, names, alive::contains));

        // "far" is dead (unloaded) but unique, so it is kept.
        assertEquals(List.of("p", "live", "far"), ids);
        assertEquals(List.of("plant", "drop_1", "name"), names);
    }

    @Test
    void pruneKeepsOneEntryWhenEveryRepeatIsDead() {
        List<String> ids = new ArrayList<>(List.of("x", "y", "z"));
        List<String> names = new ArrayList<>(List.of("drop_1", "drop_1", "drop_1"));

        assertTrue(DisplayGroup.pruneStaleRepeats(ids, names, id -> false));

        assertEquals(1, ids.size());
        assertEquals(List.of("drop_1"), names);
    }

    @Test
    void pruneIsANoOpWithoutRepeatedNames() {
        List<String> ids = new ArrayList<>(List.of("a", "b"));
        List<String> names = new ArrayList<>(List.of("plant", "drop_1"));

        assertFalse(DisplayGroup.pruneStaleRepeats(ids, names, id -> false));
        assertEquals(List.of("a", "b"), ids);
    }
}
