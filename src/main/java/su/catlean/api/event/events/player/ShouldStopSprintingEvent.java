package su.catlean.api.event.events.player;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class ShouldStopSprintingEvent extends Event {
   @NotNull
   public static final ShouldStopSprintingEvent INSTANCE = new ShouldStopSprintingEvent();

   private ShouldStopSprintingEvent() {
   }
}