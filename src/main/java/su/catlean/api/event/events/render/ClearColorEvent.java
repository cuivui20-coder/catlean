package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class ClearColorEvent extends Event {
   @NotNull
   public static final ClearColorEvent INSTANCE = new ClearColorEvent();

   private ClearColorEvent() {
   }
}