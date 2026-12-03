package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class RenderHandEvent extends Event {
   @NotNull
   public static final RenderHandEvent INSTANCE = new RenderHandEvent();

   private RenderHandEvent() {
   }
}