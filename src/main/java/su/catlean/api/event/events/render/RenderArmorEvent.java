package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class RenderArmorEvent extends Event {
   @NotNull
   public static final RenderArmorEvent INSTANCE = new RenderArmorEvent();

   private RenderArmorEvent() {
   }
}