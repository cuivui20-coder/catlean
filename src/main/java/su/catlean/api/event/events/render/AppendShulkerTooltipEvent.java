package su.catlean.api.event.events.render;

import org.jetbrains.annotations.NotNull;
import su.catlean.api.event.Event;

public final class AppendShulkerTooltipEvent extends Event {
   @NotNull
   public static final AppendShulkerTooltipEvent INSTANCE = new AppendShulkerTooltipEvent();

   private AppendShulkerTooltipEvent() {
   }
}