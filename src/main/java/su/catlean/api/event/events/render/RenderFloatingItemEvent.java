package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class RenderFloatingItemEvent extends Event {
   @NotNull
   public static final RenderFloatingItemEvent INSTANCE = new RenderFloatingItemEvent();

   private RenderFloatingItemEvent() {
   }
}