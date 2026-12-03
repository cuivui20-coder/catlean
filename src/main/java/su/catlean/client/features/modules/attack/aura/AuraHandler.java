package su.catlean.client.features.modules.attack.aura;

import su.catlean.api.data.Rotation;

public interface AuraHandler {
   void update();

   void applyMax(Rotation rotation);

   void update2();
}