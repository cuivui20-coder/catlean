package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class SetupTerrainEvent extends Event {
   @NotNull
   public static final SetupTerrainEvent INSTANCE = new SetupTerrainEvent();

   private SetupTerrainEvent() {
   }
}