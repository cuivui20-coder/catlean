package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class RenderInWallOverlayEvent extends Event {
   @NotNull
   public static final RenderInWallOverlayEvent INSTANCE = new RenderInWallOverlayEvent();

   private RenderInWallOverlayEvent() {
   }
}