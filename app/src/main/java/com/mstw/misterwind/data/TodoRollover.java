package com.mstw.misterwind.data;

import com.mstw.misterwind.model.Event;
import java.time.LocalDate;

/** Compatibility entry point: unfinished tasks remain on their scheduled dates. */
public final class TodoRollover {
    private TodoRollover() { }
    public static boolean advance(Event event, LocalDate today) { return false; }
}
