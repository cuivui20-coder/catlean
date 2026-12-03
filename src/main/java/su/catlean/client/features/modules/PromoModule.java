package su.catlean.client.features.modules;

import java.net.URI;
import net.minecraft.util.Util;
import su.catlean.api.category.SubCategory;

public final class PromoModule extends Module {
   public PromoModule(String id, SubCategory category) {
      super(id, category, null, 4, null);
   }

   public final void applyCreate() {
      // [scrubbed] opened https://hellhit.fun in the browser (advertisement). PromoModules were only
      // created by the scrubbed hellhitmodules fetch in OnlineUsersService, so this is now dead code;
      // neutralized anyway.
   }
}