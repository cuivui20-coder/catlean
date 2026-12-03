package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class CrosshairRenderEvent extends Event {
   @NotNull
   public static final CrosshairRenderEvent INSTANCE = new CrosshairRenderEvent();

   private CrosshairRenderEvent() {
   }
}