package su.catlean.api.event.events.client;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class CloseEvent extends Event {
   @NotNull
   public static final CloseEvent INSTANCE = new CloseEvent();

   private CloseEvent() {
   }
}