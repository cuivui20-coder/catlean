package su.catlean.client.features.modules.esp;

import kotlin.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ChamsEngine {
   @NotNull
   private Object object;
   @Nullable
   private String text;
   @Nullable
   private String text2;
   @Nullable
   private Pair pair;
   @Nullable
   private Pair pair2;
   @Nullable
   private Pair pair3;
   @Nullable
   private Pair pair4;

   @NotNull
   public final Object getObject() {
      return this.object;
   }

   @Nullable
   public final String getText() {
      return this.text;
   }

   public final void setText(String text) {
      this.text = text;
   }

   @Nullable
   public final String getText2() {
      return this.text2;
   }

   public final void setText2(String text) {
      this.text2 = text;
   }

   @Nullable
   public final Pair getPair() {
      return this.pair;
   }

   public final void setPair(Pair pair) {
      this.pair = pair;
   }

   @Nullable
   public final Pair getPair2() {
      return this.pair2;
   }

   public final void setPair2(Pair pair) {
      this.pair2 = pair;
   }

   @Nullable
   public final Pair getPair3() {
      return this.pair3;
   }

   public final void setPair3(Pair pair) {
      this.pair3 = pair;
   }

   @Nullable
   public final Pair getPair4() {
      return this.pair4;
   }

   public final void setPair4(Pair pair) {
      this.pair4 = pair;
   }
}