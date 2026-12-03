package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class LightMapUpdateEvent extends Event {
   @NotNull
   public static final LightMapUpdateEvent INSTANCE = new LightMapUpdateEvent();

   private LightMapUpdateEvent() {
   }
}