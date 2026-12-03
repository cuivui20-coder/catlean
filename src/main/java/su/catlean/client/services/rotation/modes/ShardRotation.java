package su.catlean.client.services.rotation.modes;

import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import su.catlean.api.data.Rotation;
import su.catlean.client.features.modules.attack.Aura;
import su.catlean.client.features.modules.attack.aura.AuraMovementHandler;
import su.catlean.utils.MinecraftHolder;
import su.catlean.utils.world.WorldUtil;

public final class ShardRotation extends RotationStrategy {
   @NotNull
   public static final ShardRotation INSTANCE = new ShardRotation();
   private static final int HISTORY = 8;
   private static final float TELEPORT_DEGREES = 30;
   private static final float RUSH_FROM_DEGREES = 1;
   private static final float COUNT_CARRY = 0.7F;
   private static final float SECOND_REACTION_TICK_CHANCE = 0.159F;
   private static final float THIRD_REACTION_TICK_CHANCE = 0F;
   private static final float LAPSE_CHANCE = 0.072F;
   private static final int MIN_LAPSE_TICKS = 2;
   private static final int MAX_LAPSE_TICKS = 9;
   private static final float OWN_MOTION_GAIN = 0.9F;
   private static final float HIT_PURSUIT = 0.9F;
   private static final float HIT_PEAK_SPEED = 36;
   private static final float YAW_PURSUIT = 0.2F;
   private static final float PITCH_PURSUIT = 0.432F;
   private static final float YAW_SPEED_SMOOTHING = 1F;
   private static final float PITCH_SPEED_SMOOTHING = 0.595F;
   private static final float YAW_DEAD_ZONE = 0.729F;
   private static final float YAW_BASE_TICKS = 3F;
   private static final float YAW_FITTS_TICKS = 1.511F;
   private static final float YAW_TICKS_SPREAD = 0.6F;
   private static final int MAX_YAW_TICKS = 7;
   private static final float PEAK_SPEED = 42.6F;
   private static final float PEAK_SPEED_PER_AVERAGE = 1.875F;
   private static final int MAX_SLOWED_TICKS = 9;
   private static final float BIG_TURN_DEGREES = 60;
   private static final int BIG_TURN_TICKS = 3;
   private static final int BIG_TURN_EXTRA_TICKS = 2;
   private static final float BIG_TURN_GAIN = 0.95F;
   private static final float BIG_TURN_GAIN_SPREAD = 0.08F;
   private static final float YAW_GAIN = 0.891F;
   private static final float YAW_GAIN_SPREAD = 0.412F;
   private static final float MIN_YAW_GAIN = 0.3F;
   private static final float OVERSHOOT_CHANCE = 0.13F;
   private static final float OVERSHOOT_GAIN = 1.3F;
   private static final float OVERSHOOT_GAIN_SPREAD = 0.12F;
   private static final float LEAD = 0.761F;
   private static final float YAW_REST_PER_TICK = 0.582F;
   private static final float YAW_REST_TICKS = 1.407F;
   private static final float PITCH_DEAD_ZONE = 0.529F;
   private static final float PITCH_BASE_TICKS = 2.925F;
   private static final float PITCH_FITTS_TICKS = 1.149F;
   private static final float PITCH_TICKS_SPREAD = 0.7F;
   private static final int MAX_PITCH_TICKS = 9;
   private static final float PITCH_GAIN = 0.691F;
   private static final float PITCH_GAIN_SPREAD = 0.162F;
   private static final float MIN_PITCH_GAIN = 0.2F;
   private static final float PITCH_REST_PER_TICK = 1.0F;
   private static final float PITCH_REST_TICKS = 2.396F;
   private static final float TURN_CHANCE = 0.3F;
   private static final float TURN_FROM = 2.022F;
   private static final float ECHO_CHANCE = 0.3F;
   private static final float ECHO_SIZE = 0.1F;
   private static final float ECHO_FROM = 4.513F;
   private static final int MAX_YAW_STROKES = 2;
   private static final float YAW_TO_PITCH = 0.07F;
   private static final float YAW_TO_PITCH_SPREAD = 0.253F;
   private static final float YAW_TO_PITCH_FROM = 7.141F;
   private static final int MIN_STROKE_TICKS = 2;
   private static final float HIT_GAIN_SPREAD = 0.04F;
   private static final int HIT_REST_TICKS = 1;
   private static final float REST_SPREAD = 0.3F;
   private static final float AMPLITUDE_NOISE = 0.1F;
   private static final float YAW_SPEED_NOISE = 0.07F;
   private static final float PITCH_SPEED_NOISE = 0.07F;
   private static final float NOISE_SMOOTHING = 0.597F;
   private static final float TREMOR = 0F;
   private static final float IDLE_TARGET_SPEED = 8F;
   private static final float PITCH_PEAK_SPEED = 10;
   private static final int MAX_SLOWED_PITCH_TICKS = 12;
   private static final float PITCH_AIM = -0.117F;
   private static final float STILL_SPEED = 1.611F;
   private static final float STILL_CHANCE = 0.9F;
   private static final int MAX_STILL_TICKS = 2;
   private static final double HAND_REACH_MARGIN = 0.5;
   private static final double HITBOX_MARGIN = 0.03;

   private final Random random = new Random();
   private final float[] seenYaw = new float[HISTORY];
   private final float[] seenPitch = new float[HISTORY];
   private int seen;
   private float targetSpeedYaw;
   private float targetSpeedPitch;
   private final Strokes yawStrokes = new Strokes(4);
   private final Strokes pitchStrokes = new Strokes(3);
   private int yawRest;
   private int pitchRest;
   private int stillTicks;
   private int lapseTicks;
   private int reactionTicks;
   private float pursuit;
   private float deadZone;
   private float noiseYaw;
   private float noisePitch;
   private float carryYaw;
   private float carryPitch;
   private float ownGain;
   private LocalPlayer owner;
   private int lastTick = -1;
   private long cooldownStart = System.currentTimeMillis();
   private long humanDelayMs = 60;
   private int snapLead = 3;

   private ShardRotation() {
      this.rollHand();
   }

   @NotNull
   @Override
   public final Vec3 fetchEyePosition(Entity target) {
      return target.getBoundingBox().getCenter();
   }

   @NotNull
   @Override
   public final Rotation fetchBoundingBox(Entity target, Rotation currentRotation, boolean flag) {
      LocalPlayer player = MinecraftHolder.getLocalPlayer();
      Vec3 eyes = player.getEyePosition();
      AABB box = target.getBoundingBox();
      double distance = distanceToBox(eyes, box);
      if (!(target instanceof LivingEntity) || distance > Aura.INSTANCE.getAttackRange() + HAND_REACH_MARGIN) {
         return currentRotation;
      }

      if (player != this.owner || player.tickCount < this.lastTick || player.tickCount - this.lastTick > 3) {
         this.forget();
      }
      this.owner = player;
      this.lastTick = player.tickCount;
      Vec3 centre = this.fetchEyePosition(target);
      boolean fast = Aura.INSTANCE.getShardHand() == Aura.ShardHand.Fast;
      double away = fast ? Math.max(0.35, Math.hypot(centre.x - eyes.x, centre.z - eyes.z)) : distance + 0.6;
      double seenWidth = box.getXsize() * (fast ? 0.5 : 0.83);
      float halfYaw = (float)Math.toDegrees(Math.atan2(seenWidth, away));
      float halfPitch = (float)Math.toDegrees(Math.atan2(box.getYsize() * 0.5, away));
      boolean hitNow = distance < Aura.INSTANCE.getAttackRange()
         && (Aura.INSTANCE.getOldDelay() ? AuraMovementHandler.INSTANCE.testValue(0)
            : this.msCooldownReached(0) && AuraMovementHandler.defaultImpl2(AuraMovementHandler.INSTANCE, 0, 1, null));
      boolean engaged = fast || this.hitNear(player) || hitNow;
      boolean lookOnBox = this.rayOnHitbox(target, currentRotation);
      Rotation onCentre = toLocation(eyes, centre);
      Rotation fromLastTick = toLocation(new Vec3(player.xo, player.yo + player.getEyeHeight(), player.zo), centre);
      float ownYaw = wrap(onCentre.getAmount() - fromLastTick.getAmount());
      float ownPitch = onCentre.getAmount2() - fromLastTick.getAmount2();
      if (Math.abs(ownYaw) > TELEPORT_DEGREES || Math.abs(ownPitch) > TELEPORT_DEGREES) {
         ownYaw = ownPitch = 0;
      }
      Rotation next = this.step(currentRotation, onCentre, halfYaw, halfPitch, engaged, lookOnBox, ownYaw, ownPitch, Rotation.sensitivityQuantum());
      if (Math.abs(next.getAmount() - currentRotation.getAmount()) > 180) {
         next.setAmount(currentRotation.getAmount() + wrap(next.getAmount() - currentRotation.getAmount()));
      }
      return next;
   }

   public final boolean humanChargeReady() {
      return this.msCooldownReached(this.humanDelayMs);
   }

   public final void onAttack() {
      this.cooldownStart = System.currentTimeMillis();
      ThreadLocalRandom random = ThreadLocalRandom.current();
      this.snapLead = 3 + random.nextInt(0, 2);
      this.humanDelayMs = Math.max(0L, Math.round(60 + random.nextGaussian() * 45))
         + (random.nextFloat() < 0.12F ? 100 + random.nextInt(150) : 0);
   }

   public final void reset() {
      this.owner = null;
      this.lastTick = -1;
   }

   public final boolean rayOnHitbox(Entity target, Rotation rotation) {
      LocalPlayer player = MinecraftHolder.getLocalPlayer();
      Vec3 eyes = player.getEyePosition();
      AABB full = target.getBoundingBox();
      if (full.contains(eyes)) return true;
      Vec3 look = Vec3.directionFromRotation(rotation.getAmount2(), rotation.getAmount());
      Vec3 entry = full.deflate(HITBOX_MARGIN).clip(eyes, eyes.add(look.scale(Aura.INSTANCE.getAttackRange()))).orElse(null);
      if (entry == null || eyes.distanceTo(entry) > Aura.INSTANCE.getAttackRange()) return false;
      return Aura.INSTANCE.getIgnoreWalls() || player.level()
         .clip(new ClipContext(eyes, entry, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
         .getType() == HitResult.Type.MISS;
   }

   private final boolean msCooldownReached(long offset) {
      double attackSpeed = Math.max(0.1, MinecraftHolder.getLocalPlayer().getAttributeValue(Attributes.ATTACK_SPEED));
      long ticks = (long)Math.floor(0.9 * (20.0 / attackSpeed) - 0.5) + 1;
      long cooldown = Math.max(450L, (ticks + 1) * 50L - 30L);
      var server = MinecraftHolder.getClientPacketListener().getServerData();
      boolean copytime = server != null && server.ip != null && server.ip.toLowerCase(java.util.Locale.ROOT).contains("copytime");
      long delay = (long)(cooldown + (float)(5 + 20 * Math.random()) + (copytime ? (float)(30 * Math.random()) : 0));
      return System.currentTimeMillis() - delay - offset >= this.cooldownStart;
   }

   private final boolean hitNear(LocalPlayer player) {
      // Catlean owns target selection/range and crit timing; only the hand's lead is added here.
      if (Aura.INSTANCE.getOldDelay()) return true;
      if (!this.msCooldownReached(-50L * this.snapLead)) return false;
      if (hasMovementRestrictions(player)) return true;
      if (!player.level().noCollision(player, player.getBoundingBox().expandTowards(0, 1.0, 0))) {
         return !player.onGround() || MinecraftHolder.getMinecraft().options.keyJump.isDown();
      }
      if (!player.onGround()) return player.getDeltaMovement().y < 0.08 * this.snapLead;
      return !MinecraftHolder.getMinecraft().options.keyJump.isDown();
   }

   private static boolean hasMovementRestrictions(LocalPlayer player) {
      return player.hasEffect(MobEffects.BLINDNESS)
         || player.hasEffect(MobEffects.LEVITATION)
         || player.hasEffect(MobEffects.SLOW_FALLING)
         || player.isPassenger()
         || BlockPos.betweenClosedStream(player.getBoundingBox().deflate(1.0E-3))
            .anyMatch(pos -> player.level().getBlockState(pos).is(Blocks.COBWEB))
         || player.isUnderWater() || player.isInWater() || player.isInLava() || player.onClimbable()
         || player.isCrouching() && !player.level().noCollision(player,
            player.getDimensions(Pose.STANDING).makeBoundingBox(player.position()).deflate(1.0E-7))
         || player.getAbilities().flying;
   }

   private static double distanceToBox(Vec3 eyes, AABB box) {
      return eyes.distanceTo(new Vec3(Mth.clamp(eyes.x, box.minX, box.maxX), Mth.clamp(eyes.y, box.minY, box.maxY), Mth.clamp(eyes.z, box.minZ, box.maxZ)));
   }

   private static Rotation toLocation(Vec3 eyes, Vec3 point) {
      double x = point.x - eyes.x;
      double y = point.y - eyes.y;
      double z = point.z - eyes.z;
      return new Rotation(wrap((float)Math.toDegrees(Math.atan2(z, x)) - 90.0F),
         clampPitch((float)-Math.toDegrees(Math.atan2(y, Math.hypot(x, z)))), false, null, 12, null);
   }

   private final void forget() {
      this.seen = 0;
      this.targetSpeedYaw = this.targetSpeedPitch = 0;
      this.yawStrokes.clear();
      this.pitchStrokes.clear();
      this.yawRest = this.pitchRest = this.stillTicks = this.lapseTicks = 0;
      this.carryYaw = this.carryPitch = 0;
      this.rollHand();
   }

   private final void rollHand() {
      this.reactionTicks = 1 + (this.random.nextFloat() < SECOND_REACTION_TICK_CHANCE ? 1 : 0)
         + (this.random.nextFloat() < THIRD_REACTION_TICK_CHANCE ? 1 : 0);
      this.pursuit = YAW_PURSUIT * (0.8F + 0.4F * this.random.nextFloat());
      this.deadZone = YAW_DEAD_ZONE * (0.6F + 0.8F * this.random.nextFloat());
      this.ownGain = OWN_MOTION_GAIN * (0.9F + 0.2F * this.random.nextFloat());
   }

   private final Rotation step(Rotation current, Rotation goal, float halfYaw, float halfPitch, boolean hitDue,
      boolean lookOnBox, float ownYaw, float ownPitch, double gcd) {
      for (int i = 0; i < this.seen; i++) {
         this.seenYaw[i] += ownYaw;
         this.seenPitch[i] += ownPitch;
      }
      this.see(goal);
      int delay = Math.min(hitDue ? 0 : this.reactionTicks, this.seen - 1);
      float goalYaw = this.seenAgo(this.seenYaw, delay);
      float goalPitch = this.seenAgo(this.seenPitch, delay);
      float speedYaw = 0;
      float speedPitch = 0;
      if (this.seen >= delay + 2) {
         speedYaw = goalYaw - this.seenAgo(this.seenYaw, delay + 1);
         speedPitch = goalPitch - this.seenAgo(this.seenPitch, delay + 1);
         if (Math.abs(speedYaw) > TELEPORT_DEGREES || Math.abs(speedPitch) > TELEPORT_DEGREES) speedYaw = speedPitch = 0;
      }
      this.targetSpeedYaw += (speedYaw - this.targetSpeedYaw) * YAW_SPEED_SMOOTHING;
      this.targetSpeedPitch += (speedPitch - this.targetSpeedPitch) * PITCH_SPEED_SMOOTHING;
      float followYaw = this.targetSpeedYaw * (hitDue ? HIT_PURSUIT : this.pursuit) + ownYaw * (hitDue ? 1 : this.ownGain);
      float followPitch = this.targetSpeedPitch * (hitDue ? HIT_PURSUIT : PITCH_PURSUIT) + ownPitch * (hitDue ? 1 : this.ownGain);
      float errorYaw = wrap(goalYaw - current.getAmount()) - followYaw;
      float errorPitch = goalPitch + halfPitch * PITCH_AIM - current.getAmount2() - followPitch;
      float plannedYaw = this.yawStrokes.left();
      boolean strokeGoesAway = Math.abs(wrap(errorYaw - plannedYaw)) > Math.abs(errorYaw);
      if (strokeGoesAway && Math.abs(errorYaw) > halfYaw * TURN_FROM && this.lapseTicks == 0 && this.random.nextFloat() < TURN_CHANCE) {
         this.yawStrokes.clear();
         this.yawRest = 0;
         plannedYaw = 0;
      }
      float leftYaw = wrap(errorYaw - plannedYaw);
      float leftPitch = errorPitch - this.pitchStrokes.left();
      boolean yawOff = Math.abs(errorYaw) >= RUSH_FROM_DEGREES;
      boolean pitchOff = Math.abs(errorPitch) >= RUSH_FROM_DEGREES;
      boolean rushed = hitDue && !lookOnBox;
      if (this.yawRest > 0) this.yawRest--;
      if (this.pitchRest > 0) this.pitchRest--;
      boolean targetSlow = Math.hypot(this.targetSpeedYaw, this.targetSpeedPitch) < IDLE_TARGET_SPEED;
      boolean resting = targetSlow && Math.abs(leftYaw) < halfYaw && Math.abs(leftPitch) < halfPitch;
      boolean bigTurn = Math.abs(leftYaw) > BIG_TURN_DEGREES && this.yawStrokes.planned() == 0;
      if (bigTurn) this.lapseTicks = 0;
      if (this.attentive(hitDue)) {
         boolean yawNeeded = bigTurn || rushed && yawOff && this.yawStrokes.planned() == 0 && this.yawRest == 0
            || this.yawRest == 0 && !resting && Math.abs(leftYaw) >= halfYaw * this.deadZone;
         if (yawNeeded && this.yawStrokes.planned() < MAX_YAW_STROKES) this.planYaw(leftYaw, halfYaw, hitDue);
         boolean pitchNeeded = rushed && pitchOff && !this.pitchStrokes.active() && this.pitchRest == 0
            || this.pitchRest == 0 && !resting && Math.abs(leftPitch) >= halfPitch * PITCH_DEAD_ZONE;
         if (pitchNeeded && this.pitchStrokes.hasRoom()) this.planPitch(leftPitch, halfPitch, hitDue);
      }
      boolean stroking = this.yawStrokes.active() || this.pitchStrokes.active();
      float moveYaw = followYaw + this.yawStrokes.advance();
      float ended = this.yawStrokes.endedAmplitude();
      if (Math.abs(ended) > ECHO_FROM && this.random.nextFloat() < ECHO_CHANCE) {
         float share = Math.abs(ECHO_SIZE + (float)this.random.nextGaussian() * ECHO_SIZE * 0.5F);
         this.yawStrokes.addEcho(-ended * share, MIN_STROKE_TICKS + this.random.nextInt(2));
      }
      float movePitch = followPitch + this.pitchStrokes.advance();
      float speed = (float)Math.hypot(moveYaw, movePitch);
      this.noiseYaw += ((float)this.random.nextGaussian() - this.noiseYaw) * NOISE_SMOOTHING;
      this.noisePitch += ((float)this.random.nextGaussian() - this.noisePitch) * NOISE_SMOOTHING;
      moveYaw += this.noiseYaw * (TREMOR + Math.abs(moveYaw) * YAW_SPEED_NOISE);
      movePitch += this.noisePitch * (TREMOR * 0.6F + Math.abs(movePitch) * PITCH_SPEED_NOISE);
      if (!stroking && resting) {
         moveYaw = ownYaw * (hitDue ? 1 : this.ownGain);
         movePitch = ownPitch * (hitDue ? 1 : this.ownGain);
      } else if (this.stillTicks > 0 && !rushed) {
         this.stillTicks--;
         moveYaw = movePitch = 0;
      } else if (!rushed && speed < STILL_SPEED && !stroking && this.random.nextFloat() < STILL_CHANCE) {
         this.stillTicks = this.random.nextInt(MAX_STILL_TICKS + 1);
         moveYaw = movePitch = 0;
      }
      return this.onMouseGrid(current, moveYaw, movePitch, gcd);
   }

   private final boolean attentive(boolean hitDue) {
      if (hitDue) {
         this.lapseTicks = 0;
      } else if (this.lapseTicks > 0) {
         this.lapseTicks--;
      } else if (this.random.nextFloat() < LAPSE_CHANCE) {
         this.lapseTicks = MIN_LAPSE_TICKS + this.random.nextInt(MAX_LAPSE_TICKS - MIN_LAPSE_TICKS + 1);
      }
      return this.lapseTicks == 0;
   }

   private final void planYaw(float left, float halfYaw, boolean hitDue) {
      int ticks = this.strokeTicks(YAW_BASE_TICKS, YAW_FITTS_TICKS, YAW_TICKS_SPREAD, Math.abs(left) / Math.max(2F, halfYaw), MAX_YAW_TICKS, hitDue);
      float gain;
      if (hitDue) gain = 1 + (float)this.random.nextGaussian() * HIT_GAIN_SPREAD;
      else if (Math.abs(left) > BIG_TURN_DEGREES) gain = BIG_TURN_GAIN + (float)this.random.nextGaussian() * BIG_TURN_GAIN_SPREAD;
      else if (this.random.nextFloat() < OVERSHOOT_CHANCE) gain = OVERSHOOT_GAIN + (float)this.random.nextGaussian() * OVERSHOOT_GAIN_SPREAD;
      else gain = Math.max(MIN_YAW_GAIN, YAW_GAIN + (float)this.random.nextGaussian() * YAW_GAIN_SPREAD);
      float lead = hitDue ? 1 - HIT_PURSUIT : LEAD * (0.5F + this.random.nextFloat()) * (1 - this.pursuit);
      float peakSpeed = (hitDue ? HIT_PEAK_SPEED : PEAK_SPEED) * (0.75F + 0.5F * this.random.nextFloat());
      int fastest = (int)Math.ceil(PEAK_SPEED_PER_AVERAGE * Math.abs(left) / peakSpeed);
      ticks = hitDue ? Math.max(MIN_STROKE_TICKS, fastest) : Math.max(ticks, Math.min(MAX_SLOWED_TICKS, fastest));
      if (Math.abs(left) > BIG_TURN_DEGREES) ticks = BIG_TURN_TICKS + this.random.nextInt(BIG_TURN_EXTRA_TICKS + 1);
      float yaw = (left + this.targetSpeedYaw * ticks * lead) * gain;
      yaw += (float)this.random.nextGaussian() * (hitDue ? HIT_GAIN_SPREAD : AMPLITUDE_NOISE) * Math.abs(yaw);
      this.yawStrokes.add(yaw, ticks, this.strokeSkew());
      if (Math.abs(yaw) > YAW_TO_PITCH_FROM && this.pitchStrokes.hasRoom()) {
         this.pitchStrokes.add(yaw * (YAW_TO_PITCH + (float)this.random.nextGaussian() * YAW_TO_PITCH_SPREAD), ticks, this.strokeSkew());
      }
      this.yawRest = this.restAfter(ticks, YAW_REST_PER_TICK, YAW_REST_TICKS, hitDue);
      this.rollHand();
   }

   private final void planPitch(float left, float halfPitch, boolean hitDue) {
      int ticks = this.strokeTicks(PITCH_BASE_TICKS, PITCH_FITTS_TICKS, PITCH_TICKS_SPREAD,
         Math.abs(left) / Math.max(2F, halfPitch * 0.5F), MAX_PITCH_TICKS, hitDue);
      float gain = hitDue ? 1 + (float)this.random.nextGaussian() * HIT_GAIN_SPREAD
         : Math.max(MIN_PITCH_GAIN, PITCH_GAIN + (float)this.random.nextGaussian() * PITCH_GAIN_SPREAD);
      if (hitDue) ticks = Math.max(MIN_STROKE_TICKS, (int)Math.ceil(PEAK_SPEED_PER_AVERAGE * Math.abs(left) / HIT_PEAK_SPEED));
      float pitch = (left + (hitDue ? this.targetSpeedPitch * ticks * (1 - HIT_PURSUIT) : 0)) * gain;
      if (!hitDue) ticks = Math.max(ticks, Math.min(MAX_SLOWED_PITCH_TICKS, (int)Math.ceil(PEAK_SPEED_PER_AVERAGE * Math.abs(pitch) / PITCH_PEAK_SPEED)));
      pitch += (float)this.random.nextGaussian() * (hitDue ? HIT_GAIN_SPREAD : AMPLITUDE_NOISE) * Math.abs(pitch);
      this.pitchStrokes.add(pitch, ticks, this.strokeSkew());
      this.pitchRest = this.restAfter(ticks, PITCH_REST_PER_TICK, PITCH_REST_TICKS, hitDue);
   }

   private final int strokeTicks(float base, float fitts, float spread, float difficulty, int most, boolean hitDue) {
      float log = (float)(Math.log(1 + difficulty) / Math.log(2));
      int ticks = Math.round(base + fitts * log + (float)this.random.nextGaussian() * spread);
      return Math.clamp(ticks - (hitDue ? 1 : 0), MIN_STROKE_TICKS, most);
   }

   private final int restAfter(int strokeTicks, float perTick, float base, boolean hitDue) {
      int rest = Math.max(0, Math.round(strokeTicks * perTick + base + (float)this.random.nextGaussian() * REST_SPREAD));
      return hitDue ? Math.min(rest, HIT_REST_TICKS) : rest;
   }

   private final float strokeSkew() {
      return 0.7F + 0.6F * this.random.nextFloat();
   }

   private final void see(Rotation goal) {
      float yaw = this.seen == 0 ? goal.getAmount() : this.seenAgo(this.seenYaw, 0) + wrap(goal.getAmount() - this.seenAgo(this.seenYaw, 0));
      if (this.seen == HISTORY) {
         System.arraycopy(this.seenYaw, 1, this.seenYaw, 0, HISTORY - 1);
         System.arraycopy(this.seenPitch, 1, this.seenPitch, 0, HISTORY - 1);
         this.seen--;
      }
      this.seenYaw[this.seen] = yaw;
      this.seenPitch[this.seen] = goal.getAmount2();
      this.seen++;
   }

   private final float seenAgo(float[] values, int ticksAgo) {
      return values[this.seen - 1 - ticksAgo];
   }

   private final Rotation onMouseGrid(Rotation current, float moveYaw, float movePitch, double gcd) {
      if (gcd < 1.0E-6) return new Rotation(current.getAmount() + moveYaw, clampPitch(current.getAmount2() + movePitch), false, null, 12, null);
      double wantYaw = moveYaw / gcd + this.carryYaw;
      double wantPitch = movePitch / gcd + this.carryPitch;
      long countsYaw = Math.round(wantYaw);
      long countsPitch = Math.round(wantPitch);
      this.carryYaw = (float)Math.clamp(wantYaw - countsYaw, -1, 1) * COUNT_CARRY;
      this.carryPitch = (float)Math.clamp(wantPitch - countsPitch, -1, 1) * COUNT_CARRY;
      return new Rotation(current.getAmount() + (float)(countsYaw * gcd), clampPitch(current.getAmount2() + (float)(countsPitch * gcd)), false, null, 12, null);
   }

   private static float clampPitch(float pitch) {
      return Math.clamp(pitch, -90F, 90F);
   }

   private static float wrap(float degrees) {
      float wrapped = degrees % 360;
      if (wrapped >= 180) wrapped -= 360;
      if (wrapped < -180) wrapped += 360;
      return wrapped;
   }

   private static final class Strokes {
      private final float[] amplitude;
      private final float[] done;
      private final float[] skew;
      private final int[] ticks;
      private final int[] tick;
      private final boolean[] echo;
      private float ended;

      private Strokes(int capacity) {
         this.amplitude = new float[capacity];
         this.done = new float[capacity];
         this.skew = new float[capacity];
         this.ticks = new int[capacity];
         this.tick = new int[capacity];
         this.echo = new boolean[capacity];
      }

      private final void clear() {
         Arrays.fill(this.ticks, 0);
      }

      private final boolean active() {
         for (int length : this.ticks) if (length > 0) return true;
         return false;
      }

      private final boolean hasRoom() {
         for (int length : this.ticks) if (length == 0) return true;
         return false;
      }

      private final int planned() {
         int planned = 0;
         for (int i = 0; i < this.ticks.length; i++) if (this.ticks[i] > 0 && !this.echo[i]) planned++;
         return planned;
      }

      private final float left() {
         float left = 0;
         for (int i = 0; i < this.ticks.length; i++) if (this.ticks[i] > 0) left += this.amplitude[i] * (1 - this.done[i]);
         return left;
      }

      private final float endedAmplitude() {
         return this.ended;
      }

      private final void add(float degrees, int length, float curveSkew) {
         this.put(degrees, length, curveSkew, false);
      }

      private final void addEcho(float degrees, int length) {
         this.put(degrees, length, 1, true);
      }

      private final void put(float degrees, int length, float curveSkew, boolean isEcho) {
         for (int i = 0; i < this.ticks.length; i++) {
            if (this.ticks[i] > 0) continue;
            this.amplitude[i] = degrees;
            this.ticks[i] = length;
            this.tick[i] = 0;
            this.done[i] = 0;
            this.skew[i] = curveSkew;
            this.echo[i] = isEcho;
            return;
         }
      }

      private final float advance() {
         float moved = 0;
         this.ended = 0;
         for (int i = 0; i < this.ticks.length; i++) {
            if (this.ticks[i] == 0) continue;
            this.tick[i]++;
            float t = (float)Math.pow(Math.min(1F, this.tick[i] / (float)this.ticks[i]), this.skew[i]);
            float now = t * t * t * (10 - 15 * t + 6 * t * t);
            moved += this.amplitude[i] * (now - this.done[i]);
            this.done[i] = now;
            if (this.tick[i] < this.ticks[i]) continue;
            this.ticks[i] = 0;
            if (!this.echo[i] && Math.abs(this.amplitude[i]) > Math.abs(this.ended)) this.ended = this.amplitude[i];
         }
         return moved;
      }
   }
}
