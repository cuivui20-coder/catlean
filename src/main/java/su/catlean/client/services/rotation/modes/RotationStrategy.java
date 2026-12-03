package su.catlean.client.services.rotation.modes;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import su.catlean.api.data.Rotation;
import su.catlean.client.features.modules.attack.Aura;
import su.catlean.client.services.InteractionManager;
import su.catlean.utils.MinecraftHolder;
import su.catlean.utils.render.Render2D;
import su.catlean.utils.world.EntityPositionUtil;
import su.catlean.utils.world.WorldUtil;

import java.util.ArrayList;
import java.util.List;

public abstract class RotationStrategy {
   @NotNull
   private Vec3 vec3 = Vec3.ZERO;

   public RotationStrategy() {
   }

   @NotNull
   public abstract Rotation fetchBoundingBox(Entity entity, Rotation rotation, boolean flag);

   @NotNull
   public Vec3 fetchEyePosition(Entity target) {
      if (MinecraftHolder.getLocalPlayer().isFallFlying()) {
         return target.getEyePosition();
      } else {
         if (MinecraftHolder.getLocalPlayer().tickCount % 100 == 0) {
            double amount = Render2D.INSTANCE.computeAmount(-0.1, 0.1, Math.random()) * 0.1;
            this.vec3 = new Vec3(amount, amount, amount);
         }

         return EntityPositionUtil.computeVec3(target).add(this.vec3.x, target.getBbHeight() / 2.0 + this.vec3.y, this.vec3.z);
      }
   }

   public boolean isFlag3() {
      return true;
   }

   public boolean isFlag4() {
      return true;
   }

   @NotNull
   protected final Vec3 fetchOscillatingEyePosition(Entity target) {
      if (MinecraftHolder.getLocalPlayer().isFallFlying()) {
         return target.getEyePosition();
      } else {
         double xsize = target.getBoundingBox().getXsize() / 2.1 * Math.sin(Math.toRadians(target.tickCount));
         double ysize = target.getBoundingBox().getYsize() / 8.0 * Math.sin(Math.toRadians(target.tickCount + 10.0));
         double zsize = target.getBoundingBox().getZsize() / 2.1 * -Math.cos(Math.toRadians(target.tickCount));
         return EntityPositionUtil.computeVec3(target).add(xsize, target.getBbHeight() / 2.0 + ysize, zsize);
      }
   }

   protected final boolean isAimInHitbox(Entity target) {
      Rotation serverRotation = new Rotation(WorldUtil.INSTANCE.getAmount4(), WorldUtil.INSTANCE.getAmount5(), false, null, 12, null);
      float checkRange = Aura.INSTANCE.getAttackRange() + 2.0F;
      boolean checkWalls = !Aura.INSTANCE.getIgnoreWalls();
      return InteractionManager.INSTANCE.checkDistanceToSqr(target, serverRotation, checkRange, checkWalls);
   }

   protected final boolean isAimInShrunkHitbox(Entity target) {
      AABB originalBox = target.getBoundingBox();
      target.setBoundingBox(originalBox.inflate(-0.15, 0.0, -0.15));
      try {
         Rotation serverRotation = new Rotation(WorldUtil.INSTANCE.getAmount4(), WorldUtil.INSTANCE.getAmount5(), false, null, 12, null);
         float checkRange = Aura.INSTANCE.getAttackRange() + 2.0F;
         boolean checkWalls = !Aura.INSTANCE.getIgnoreWalls();
         return InteractionManager.INSTANCE.checkDistanceToSqr(target, serverRotation, checkRange, checkWalls);
      } finally {
         target.setBoundingBox(originalBox);
      }
   }

   protected static Vec3 fetchAimPoint(Entity target, double refYaw, double refPitch) {
      if (MinecraftHolder.getLocalPlayer().isFallFlying()) return target.getEyePosition();
      Vec3 eye = MinecraftHolder.getLocalPlayer().getEyePosition();
      AABB bb = target.getBoundingBox();
      double reach = Aura.INSTANCE.getAttackRange();
      boolean throughWalls = Aura.INSTANCE.getIgnoreWalls();
      Vec3 ideal = new Vec3(
         (bb.minX + bb.maxX) * 0.5,
         Mth.clamp(eye.y, bb.minY, bb.maxY),
         (bb.minZ + bb.maxZ) * 0.5
      );
      if (bb.contains(eye)) return ideal;
      for (double pad : new double[]{0.0, 0.2}) {
         double limit = reach + pad;
         Vec3 aim = pickAimOnBox(eye, bb, ideal, limit, refYaw, refPitch, false);
         if (aim != null) return aim;
         if (throughWalls) {
            Vec3 any = pickAimOnBox(eye, bb, ideal, limit, refYaw, refPitch, true);
            if (any != null) return any;
         }
      }
      return ideal;
   }

   private static boolean isPointVisible(Vec3 eye, Vec3 point) {
      double dist = eye.distanceTo(point);
      Vec3 end = dist < 1e-6 ? point : point.add(eye.subtract(point).scale(0.05 / dist));
      return MinecraftHolder.getLocalPlayer().level()
         .clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, MinecraftHolder.getLocalPlayer()))
         .getType() == HitResult.Type.MISS;
   }

   private static Vec3 pickAimOnBox(Vec3 eye, AABB bb, Vec3 ideal, double limit, double refYaw, double refPitch, boolean ignoreWalls) {
      if (eye.distanceTo(ideal) <= limit && (ignoreWalls || isPointVisible(eye, ideal))) return ideal;
      List<double[]> candidates = new ArrayList<>();
      double[] window = angularWindow(eye, bb, ideal);
      if (window == null) {
         candidates.add(new double[]{refYaw, refPitch});
      } else {
         double clampedYaw = window[4] + Mth.wrapDegrees(refYaw - window[4]);
         candidates.add(new double[]{Mth.clamp(clampedYaw, window[0], window[1]), Mth.clamp(refPitch, window[2], window[3])});
         for (int i = 0; i < 8; i++)
            candidates.add(angleOf(eye,
               (i & 1) == 0 ? bb.minX : bb.maxX,
               (i & 2) == 0 ? bb.minY : bb.maxY,
               (i & 4) == 0 ? bb.minZ : bb.maxZ));
         double mx = (bb.minX + bb.maxX) * 0.5;
         double my = (bb.minY + bb.maxY) * 0.5;
         double mz = (bb.minZ + bb.maxZ) * 0.5;
         candidates.add(angleOf(eye, bb.minX, my, mz));
         candidates.add(angleOf(eye, bb.maxX, my, mz));
         candidates.add(angleOf(eye, mx, bb.minY, mz));
         candidates.add(angleOf(eye, mx, bb.maxY, mz));
         candidates.add(angleOf(eye, mx, my, bb.minZ));
         candidates.add(angleOf(eye, mx, my, bb.maxZ));
      }
      candidates.sort((a, b) -> Double.compare(angleDistance(a, refYaw, refPitch), angleDistance(b, refYaw, refPitch)));
      for (double[] c : candidates) {
         Vec3 p = clipDirection(eye, bb, c[0], c[1], limit);
         if (p == null || eye.distanceTo(p) > limit) continue;
         if (!ignoreWalls && !isPointVisible(eye, p)) continue;
         return p;
      }
      return null;
   }

   private static double[] angularWindow(Vec3 eye, AABB bb, Vec3 ideal) {
      double yawCenter = Math.toDegrees(Math.atan2(ideal.z - eye.z, ideal.x - eye.x)) - 90.0;
      double yawMin = Double.MAX_VALUE;
      double yawMax = -Double.MAX_VALUE;
      double pitchMin = Double.MAX_VALUE;
      double pitchMax = -Double.MAX_VALUE;
      for (int i = 0; i < 8; i++) {
         double[] angle = angleOf(eye,
            (i & 1) == 0 ? bb.minX : bb.maxX,
            (i & 2) == 0 ? bb.minY : bb.maxY,
            (i & 4) == 0 ? bb.minZ : bb.maxZ);
         double yaw = yawCenter + Mth.wrapDegrees(angle[0] - yawCenter);
         yawMin = Math.min(yawMin, yaw);
         yawMax = Math.max(yawMax, yaw);
         pitchMin = Math.min(pitchMin, angle[1]);
         pitchMax = Math.max(pitchMax, angle[1]);
      }
      if (yawMax - yawMin > 179.0) return null;
      return new double[]{yawMin, yawMax, pitchMin, pitchMax, yawCenter};
   }

   private static double[] angleOf(Vec3 eye, double x, double y, double z) {
      return new double[]{
         Math.toDegrees(Math.atan2(z - eye.z, x - eye.x)) - 90.0,
         -Math.toDegrees(Math.atan2(y - eye.y, Math.hypot(x - eye.x, z - eye.z)))
      };
   }

   private static double angleDistance(double[] angle, double yaw, double pitch) {
      return Math.abs(Mth.wrapDegrees(angle[0] - yaw)) + Math.abs(angle[1] - pitch);
   }

   private static Vec3 clipDirection(Vec3 eye, AABB bb, double yaw, double pitch, double limit) {
      double yawRad = Math.toRadians(yaw + 90.0);
      double pitchRad = Math.toRadians(pitch);
      Vec3 dir = new Vec3(Math.cos(yawRad) * Math.cos(pitchRad), -Math.sin(pitchRad), Math.sin(yawRad) * Math.cos(pitchRad));
      return bb.clip(eye, eye.add(dir.scale(limit + 1.0))).orElse(null);
   }

   protected static final class Tracking {
      protected static final int YAW = 0;
      protected static final int PITCH = 1;
      private final float[] velocity = new float[2];
      private Entity target;
      private int tick = Integer.MIN_VALUE;
      private float appliedYaw;
      private float appliedPitch;
      private final float[] noise = new float[2];

      void sync(Entity target, Rotation currentRotation, int now) {
         boolean stale = target != this.target
            || now - tick != 1
            || Math.abs(Mth.wrapDegrees(currentRotation.getAmount() - appliedYaw)) > 1.0f
            || Math.abs(currentRotation.getAmount2() - appliedPitch) > 1.0f;
         if (stale) {
            velocity[YAW] *= 0.4f;
            velocity[PITCH] *= 0.4f;
            noise[YAW] *= 0.4f;
            noise[PITCH] *= 0.4f;
         }
         this.target = target;
         tick = now;
      }

      float jitter(int axis, float sigma, double rng) {
         double decay = Math.exp(-0.25);
         double stdev = sigma * Math.sqrt(1.0 - decay * decay);
         float n = (float) (noise[axis] * decay + (rng * 2.0 - 1.0) * stdev);
         noise[axis] = n;
         return n;
      }

      protected float advance(int axis, float error) {
         float mag = Math.abs(error);
         if (mag < 0.01f) {
            velocity[axis] = 0.0f;
            return 0.0f;
         }
         float fraction = stepFraction(mag);
         float step = error * fraction;
         float v = velocity[axis] + (step - velocity[axis]) * fraction;
         velocity[axis] = v;
         return v;
      }

      private static float stepFraction(double error) {
         if (error <= STEP_ERRORS[0]) return STEP_FRACTIONS[0];
         for (int i = 1; i < STEP_ERRORS.length; i++) {
            if (error <= STEP_ERRORS[i]) {
               double t = (error - STEP_ERRORS[i - 1]) / (STEP_ERRORS[i] - STEP_ERRORS[i - 1]);
               return (float) (STEP_FRACTIONS[i - 1] + (STEP_FRACTIONS[i] - STEP_FRACTIONS[i - 1]) * t);
            }
         }
         return STEP_FRACTIONS[STEP_FRACTIONS.length - 1];
      }

      private static final float[] STEP_ERRORS = {1.0f, 2.0f, 5.0f, 10.0f, 20.0f, 45.0f, 90.0f, 180.0f};
      private static final float[] STEP_FRACTIONS = {0.10f, 0.15f, 0.25f, 0.35f, 0.45f, 0.55f, 0.65f, 0.70f};

      void applied(float yaw, float pitch) {
         appliedYaw = yaw;
         appliedPitch = pitch;
      }
   }
}