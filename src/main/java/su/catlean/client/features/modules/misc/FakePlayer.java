package su.catlean.client.features.modules.misc;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import kotlin.jvm.internal.PropertyReference1Impl;
import kotlin.reflect.KProperty;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import su.catlean.api.event.events.client.TickEvent;
import su.catlean.api.event.events.network.ReceivePacket;
import su.catlean.api.event.events.network.SendPacket;
import su.catlean.api.setting.SettingFactory;
import su.catlean.api.setting.settings.BooleanSetting;
import su.catlean.api.setting.settings.StringSetting;
import su.catlean.client.features.modules.Module;
import su.catlean.client.features.modules.SubCategories;
import su.catlean.client.features.modules.attack.Criticals;
import su.catlean.client.services.CrystalPredictor;
import su.catlean.gofra.Flow;
import su.catlean.mixins.accessors.LivingEntityAccessor;
import su.catlean.utils.MinecraftHolder;

public final class FakePlayer extends Module {
   @NotNull
   public static final KProperty[] $$delegatedProperties = new KProperty[]{
      new PropertyReference1Impl(FakePlayer.class, "copyInventory", "getCopyInventory()Z", 0),
      new PropertyReference1Impl(FakePlayer.class, "autoTotem", "getAutoTotem()Z", 0),
      new PropertyReference1Impl(FakePlayer.class, "name", "getName()Ljava/lang/String;", 0)
   };
   @NotNull
   public static final FakePlayer INSTANCE = new FakePlayer();
   @NotNull
   private static final BooleanSetting copyInventory = SettingFactory.defaultImpl(INSTANCE, "copy-inventory", true, null, null, 12, null);
   @NotNull
   private static final BooleanSetting autoTotem = SettingFactory.defaultImpl(INSTANCE, "auto-totem", true, null, null, 12, null);
   @NotNull
   private static final StringSetting name = SettingFactory.defaultImpl(INSTANCE, "name", "Fake Player", null, null, 12, null);

   private static final UUID FAKE_UUID = UUID.fromString("66123666-6666-6666-6666-666666666600");
   private static final long AUTO_TOTEM_DELAY_MS = 5L;

   @Nullable
   private static RemotePlayer fakePlayer;
   private static long lastTotemPopAt;
   private static int deathTime;

   private FakePlayer() {
      super("fake-player", SubCategories.getSubCategory11(), null, 4, null);
   }

   @Nullable
   public static RemotePlayer getFakePlayer() {
      return fakePlayer;
   }

   private boolean getCopyInventory() {
      return (Boolean)copyInventory.computeObject(this, $$delegatedProperties[0]);
   }

   private boolean getAutoTotem() {
      return (Boolean)autoTotem.computeObject(this, $$delegatedProperties[1]);
   }

   @NotNull
   private String getName() {
      return (String)name.computeObject(this, $$delegatedProperties[2]);
   }

   @Override
   public void update2() {
      if (!this.isFlag6()) {
         this.applyUnplug();
         return;
      }

      LocalPlayer lp = MinecraftHolder.getLocalPlayer();
      ClientLevel level = MinecraftHolder.getClientLevel();

      fakePlayer = new RemotePlayer(level, new GameProfile(FAKE_UUID, this.getName()));
      fakePlayer.setId(4204204);
      copyPlayerState(lp, fakePlayer);

      if (this.getCopyInventory()) {
         fakePlayer.setItemInHand(InteractionHand.MAIN_HAND, lp.getMainHandItem().copy());
         fakePlayer.setItemInHand(InteractionHand.OFF_HAND, lp.getOffhandItem().copy());
         for (int slot = 36; slot <= 39; slot++) {
            fakePlayer.getInventory().setItem(slot, lp.getInventory().getItem(slot).copy());
         }
      }

      level.addEntity(fakePlayer);
      fakePlayer.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 9999, 2));
      fakePlayer.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 9999, 4));
      fakePlayer.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 9999, 1));
   }

   @Override
   public void update4() {
      if (fakePlayer != null) {
         fakePlayer.discard();
         fakePlayer = null;
      }
      deathTime = 0;
      lastTotemPopAt = 0L;
   }

   private static void copyPlayerState(LocalPlayer src, RemotePlayer dst) {
      dst.copyPosition(src);
      dst.yRotO = src.yRotO;
      dst.xRotO = src.xRotO;
      dst.yHeadRot = src.yHeadRot;
      dst.yHeadRotO = src.yHeadRotO;
      dst.yBodyRot = src.yBodyRot;
      dst.yBodyRotO = src.yBodyRotO;
      dst.setPose(src.getPose());
      dst.setShiftKeyDown(src.isShiftKeyDown());
      dst.setSprinting(src.isSprinting());
      dst.setSwimming(src.isSwimming());
      dst.setOnGround(src.onGround());
      dst.setDeltaMovement(src.getDeltaMovement());
   }

   @Flow
   private void onTick(TickEvent event) {
      if (!this.isFlag6() || fakePlayer == null || fakePlayer.level() != MinecraftHolder.getClientLevel()) {
         if (this.getEnabled()) {
            this.applyUnplug();
         }
         return;
      }

      if (this.getAutoTotem()
         && fakePlayer.getOffhandItem().getItem() != Items.TOTEM_OF_UNDYING
         && System.currentTimeMillis() - lastTotemPopAt >= AUTO_TOTEM_DELAY_MS) {
         fakePlayer.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
      }

      if (fakePlayer.isDeadOrDying()) {
         deathTime++;
         if (deathTime > 10) {
            this.applyUnplug();
         }
      }
   }

   @Flow
   private void onReceivePacket(ReceivePacket event) {
      if (event.getPacket() instanceof ClientboundExplodePacket explosion && fakePlayer != null && fakePlayer.hurtTime == 0 && this.isFlag6()) {
         float damage = CrystalPredictor.defaultImpl(
            CrystalPredictor.INSTANCE, explosion.center(), (Player)fakePlayer, 0, false, null, null, 60, null
         );
         applyFakeDamage(damage);
      }
   }

   @Flow
   private void onSendPacket(SendPacket event) {
      if (event.getPacket() instanceof ServerboundAttackPacket attackPacket && fakePlayer != null && this.isFlag6()) {
         if (attackPacket.entityId != fakePlayer.getId()) {
            return;
         }

         event.cancel();
         if (fakePlayer.hurtTime != 0) {
            return;
         }

         LocalPlayer lp = MinecraftHolder.getLocalPlayer();
         ClientLevel level = MinecraftHolder.getClientLevel();
         level.playSound(lp, fakePlayer.getX(), fakePlayer.getY(), fakePlayer.getZ(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 1.0F, 1.0F);
         if (lp.fallDistance > 0.0F || Criticals.INSTANCE.getEnabled()) {
            level.playSound(lp, fakePlayer.getX(), fakePlayer.getY(), fakePlayer.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 1.0F);
         }

         float damage = lp.getAttackStrengthScale(0.5F) >= 0.85F ? getHitDamage(lp.getMainHandItem(), fakePlayer) : 1.0F;
         applyFakeDamage(damage);
      }
   }

   private static void applyFakeDamage(float damage) {
      if (fakePlayer == null) {
         return;
      }

      ClientLevel level = MinecraftHolder.getClientLevel();
      fakePlayer.handleDamageEvent(level.damageSources().generic());
      float absorbed = Math.min(fakePlayer.getAbsorptionAmount(), damage);
      fakePlayer.setAbsorptionAmount(fakePlayer.getAbsorptionAmount() - absorbed);
      fakePlayer.setHealth(fakePlayer.getHealth() - (damage - absorbed));

      if (fakePlayer.isDeadOrDying() && ((LivingEntityAccessor)fakePlayer).invokeCheckTotemDeathProtection(level.damageSources().generic())) {
         lastTotemPopAt = System.currentTimeMillis();
         fakePlayer.setHealth(10.0F);
         if (MinecraftHolder.getMinecraft().getConnection() != null) {
            new ClientboundEntityEventPacket(fakePlayer, (byte)35).handle(MinecraftHolder.getClientPacketListener());
         }
      }
   }

   private static float getHitDamage(ItemStack weapon, Player target) {
      LocalPlayer lp = MinecraftHolder.getLocalPlayer();
      float baseDamage = 1.0F;
      if (weapon.is(ItemTags.SWORDS)) {
         baseDamage = 7.0F;
      } else if (weapon.getItem() instanceof AxeItem) {
         baseDamage = 9.0F;
      }

      if (lp.fallDistance > 0.0F || Criticals.INSTANCE.getEnabled()) {
         baseDamage += baseDamage / 2.0F;
      }

      if (lp.hasEffect(MobEffects.STRENGTH)) {
         int strength = lp.getEffect(MobEffects.STRENGTH).getAmplifier() + 1;
         baseDamage += 3.0F * strength;
      }

      return CombatRules.getDamageAfterAbsorb(
         (LivingEntity)target,
         baseDamage,
         MinecraftHolder.getClientLevel().damageSources().generic(),
         target.getArmorValue(),
         (float)target.getAttribute(Attributes.ARMOR_TOUGHNESS).getValue()
      );
   }
}
