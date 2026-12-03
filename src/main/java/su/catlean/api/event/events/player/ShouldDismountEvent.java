package su.catlean.api.event.events.player;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class ShouldDismountEvent extends Event {
   @NotNull
   public static final ShouldDismountEvent INSTANCE = new ShouldDismountEvent();

   private ShouldDismountEvent() {
   }
}