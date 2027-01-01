package keystrokesmod.clickgui;

/** Time-based cubic easing. Retarget from the displayed value, including mid-animation reversals. */
public final class UiTransition {
   private final long enterNanos, exitNanos;
   private long started;
   private float start;
   private boolean active;

   public UiTransition(int enterMillis, int exitMillis) {
      enterNanos = enterMillis * 1_000_000L;
      exitNanos = exitMillis * 1_000_000L;
   }

   public static UiTransition reveal() {
      return new UiTransition(260, 190);
   }

   public boolean active() {
      return active;
   }

   public void reset() {
      snap(false);
   }

   public void snap(boolean value) {
      active = value;
      start = value ? 1 : 0;
   }

   public float update(boolean target, long now) {
      float value = fraction(now);
      if (target != active) {
         start = value;
         started = now;
         active = target;
      }
      return value;
   }

   public float fraction(long now) {
      float target = active ? 1 : 0;
      if (start == target) return target;
      long duration = active ? enterNanos : exitNanos;
      float remaining = 1 - Math.max(0L, now - started) / (float)duration;
      if (remaining <= 0) return target;
      return target + (start - target) * remaining * remaining * remaining;
   }
}
