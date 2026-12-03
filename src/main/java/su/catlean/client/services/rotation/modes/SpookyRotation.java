package su.catlean.client.services.rotation.modes;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import su.catlean.api.data.Rotation;
import su.catlean.client.features.modules.attack.Aura;
import su.catlean.utils.MinecraftHolder;
import su.catlean.utils.math.MathUtil;
import su.catlean.utils.world.EntityPositionUtil;

public final class SpookyRotation extends RotationStrategy {
   @NotNull
   public static final SpookyRotation INSTANCE = new SpookyRotation();
   private float yawVelocity;
   private float yawAcceleration;
   private float pitchVelocity;
   private float pitchAcceleration;
   private SpookyRotation() {
   }
   @NotNull
   @Override
   public Vec3 fetchEyePosition(Entity target) {
      return fetchAimPoint(target,
         MinecraftHolder.getLocalPlayer().getYRot(),
         MinecraftHolder.getLocalPlayer().getXRot());
   }
   @NotNull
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
      Vec3 current = clipDirection(eye, bb, refYaw, refPitch, reach);
      if (current != null && eye.distanceTo(current) <= reach && (throughWalls || isPointVisible(eye, current))) return current;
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
   @NotNull
   @Override
   public Rotation fetchBoundingBox(Entity target, Rotation currentRotation, boolean flag) {
      Vec3 eyePosition = fetchAimPoint(target, currentRotation.getAmount(), currentRotation.getAmount2());
      boolean inHitbox = this.isAimInShrunkHitbox(target);
      double speed = Math.hypot(target.getDeltaMovement().x, target.getDeltaMovement().z);
      boolean grounded = !MinecraftHolder.getLocalPlayer().isFallFlying() && Aura.INSTANCE.getAttackRange() < 4.0;

      double rawYawDelta = Mth.wrapDegrees(
         Math.toDegrees(Math.atan2(eyePosition.z - MinecraftHolder.getLocalPlayer().getZ(), eyePosition.x - MinecraftHolder.getLocalPlayer().getX()))
            - 90 - currentRotation.getAmount());
      double wrapDegrees = rawYawDelta
         + MathUtil.defaultImpl(-1.0, 1.0, false, 4, null)
         + MathUtil.getRandom2() * 0.09;
      double eyeY = EntityPositionUtil.computeVec3((Entity) MinecraftHolder.getLocalPlayer()).y
         + MinecraftHolder.getLocalPlayer().getEyeHeight(MinecraftHolder.getLocalPlayer().getPose());
      double amount2 = -Math.toDegrees(Math.atan2(
            eyePosition.y - eyeY,
            Math.hypot(eyePosition.x - MinecraftHolder.getLocalPlayer().getX(), eyePosition.z - MinecraftHolder.getLocalPlayer().getZ())))
         - currentRotation.getAmount2();
      double defaultImpl = !grounded ? 360.0
         : inHitbox ? MathUtil.defaultImpl(0.15, 0.21, false, 4, null)
         : Math.abs(wrapDegrees) / MathUtil.defaultImpl(speed > 0.15 ? 0.9 : 1.4, speed > 0.15 ? 1.2 : 1.8, false, 4, null)
            * (0.90 + 0.10 * (1.0 - Math.exp(-Math.abs(wrapDegrees) / 44.0)))
            * (1.0 - 0.035 * MathUtil.getRandom2());
      double random = !grounded ? 180.0
         : inHitbox ? MathUtil.defaultImpl(0.15, 0.21, false, 4, null)
         : Math.max(Math.abs(amount2) - 15.0, 0.0) / 2.0
            + (MinecraftHolder.getLocalPlayer().tickCount % 25 == 0 ? MathUtil.defaultImpl(0.0, 2.0, false, 4, null) : 0.0);
      float yawError = (float) wrapDegrees;
      float yawMax = (float) defaultImpl;
      if (Math.abs(yawError) < 0.01f) { yawVelocity = 0; yawAcceleration = 0; }
      else {
         if (yawVelocity != 0 && Math.signum(yawError) != Math.signum(yawVelocity)) { yawVelocity = 0; yawAcceleration = 0; }
         float al = yawMax * 0.35f;
         float dv = Math.copySign(Math.min(yawMax, Math.min((float) Math.sqrt(2 * al * Math.abs(yawError)), Math.abs(yawError) * 0.65f)), yawError);
         yawAcceleration += Mth.clamp(Mth.clamp(dv - yawVelocity, -al, al) - yawAcceleration, -al * 0.5f, al * 0.5f);
         yawVelocity = Mth.clamp(yawVelocity + yawAcceleration, -yawMax, yawMax);
         if (Math.signum(yawVelocity) == Math.signum(yawError) && Math.abs(yawVelocity) > Math.abs(yawError)) { yawVelocity = yawError; yawAcceleration = 0; }
      }
      float pitchError = (float) amount2;
      float pitchMax = (float) random;
      if (Math.abs(pitchError) < 0.01f) { pitchVelocity = 0; pitchAcceleration = 0; }
      else {
         if (pitchVelocity != 0 && Math.signum(pitchError) != Math.signum(pitchVelocity)) { pitchVelocity = 0; pitchAcceleration = 0; }
         float al2 = pitchMax * 0.35f;
         float dv2 = Math.copySign(Math.min(pitchMax, Math.min((float) Math.sqrt(2 * al2 * Math.abs(pitchError)), Math.abs(pitchError) * 0.65f)), pitchError);
         pitchAcceleration += Mth.clamp(Mth.clamp(dv2 - pitchVelocity, -al2, al2) - pitchAcceleration, -al2 * 0.5f, al2 * 0.5f);
         pitchVelocity = Mth.clamp(pitchVelocity + pitchAcceleration, -pitchMax, pitchMax);
         if (Math.signum(pitchVelocity) == Math.signum(pitchError) && Math.abs(pitchVelocity) > Math.abs(pitchError)) { pitchVelocity = pitchError; pitchAcceleration = 0; }
      }
      double amount = currentRotation.getAmount() + yawVelocity;
      double pitchWave = !inHitbox && Math.abs(rawYawDelta) > 1.0 ? Math.sin(Math.toRadians(rawYawDelta)) : 0.0;
      double amount22 = currentRotation.getAmount2() + pitchVelocity + pitchWave;
      return new Rotation((float) amount, (float) amount22, false, null, 12, null);
   }
}