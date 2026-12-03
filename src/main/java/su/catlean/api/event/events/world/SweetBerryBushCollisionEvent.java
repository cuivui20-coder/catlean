package su.catlean.api.event.events.world;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class SweetBerryBushCollisionEvent extends Event {
   @NotNull
   public static final SweetBerryBushCollisionEvent INSTANCE = new SweetBerryBushCollisionEvent();

   private SweetBerryBushCollisionEvent() {
   }
}