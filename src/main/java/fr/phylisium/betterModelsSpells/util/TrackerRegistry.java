package fr.phylisium.betterModelsSpells.util;

import kr.toxicity.model.api.tracker.EntityTracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class TrackerRegistry {
    private static final Set<EntityTracker> trackers = ConcurrentHashMap.newKeySet();

    private TrackerRegistry() {}

    public static void track(EntityTracker tracker) {
        if (tracker == null) return;
        if (trackers.add(tracker)) tracker.handleCloseEvent((t, reason) -> trackers.remove(t));
    }

    public static boolean isTracked(EntityTracker tracker) {
        return trackers.contains(tracker);
    }

    public static void close(EntityTracker tracker) {
        if (tracker == null) return;
        if (trackers.remove(tracker) && !tracker.isClosed()) tracker.close();
    }

    public static List<EntityTracker> snapshot() {
        return new ArrayList<>(trackers);
    }

    public static int closeWhere(Predicate<EntityTracker> filter) {
        int closed = 0;
        for (EntityTracker tracker : snapshot()) {
            if (!filter.test(tracker)) continue;
            close(tracker);
            closed++;
        }
        return closed;
    }

    public static void closeAll() {
        for (EntityTracker tracker : new ArrayList<>(trackers)) close(tracker);
    }
}
