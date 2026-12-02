package com.mstw.misterwind.calendar;

import com.mstw.misterwind.model.Event;
import java.util.*;

/** Interval partitioning, including transitive overlap clusters and more than three lanes. */
public final class EventLanes {
    private EventLanes() { }
    public static Map<Event, int[]> arrange(List<Event> events) {
        List<Event> sorted = new ArrayList<>(events);
        sorted.sort(Comparator.comparingLong((Event e) -> e.startAt).thenComparingLong(e -> -e.endAt));
        Map<Event, int[]> result = new IdentityHashMap<>();
        List<Event> cluster = new ArrayList<>();
        List<Long> ends = new ArrayList<>();
        long clusterEnd = Long.MIN_VALUE;
        for (Event event : sorted) {
            if (!cluster.isEmpty() && event.startAt >= clusterEnd) {
                finish(cluster, ends.size(), result);
                cluster.clear(); ends.clear();
            }
            int lane = 0;
            while (lane < ends.size() && ends.get(lane) > event.startAt) lane++;
            long end = Math.max(event.startAt + 1, event.endAt);
            if (lane == ends.size()) ends.add(end); else ends.set(lane, end);
            result.put(event, new int[]{lane, 1});
            cluster.add(event);
            clusterEnd = cluster.size() == 1 ? end : Math.max(clusterEnd, end);
        }
        finish(cluster, ends.size(), result);
        return result;
    }
    private static void finish(List<Event> cluster, int lanes, Map<Event, int[]> result) {
        for (Event event : cluster) result.get(event)[1] = Math.max(1, lanes);
    }
}
