package keystrokesmod.clickgui;

/** A reversible reveal. Keep the linear position so reversing never jumps to an endpoint. */
final class ModuleExpansion {
   private static final long DURATION = 200_000_000L;
   private long started;
   private float start;
   private boolean opening = true;

   ModuleExpansion(long now) {
      started = now;
   }

   boolean isOpening() {
      return opening;
   }

   void reverse(long now) {
      start = position(now);
      started = now;
      opening = !opening;
   }

   private float position(long now) {
      float elapsed = (now - started) / (float)DURATION;
      return Math.max(0, Math.min(1, start + (opening ? elapsed : -elapsed)));
   }

   float fraction(long now) {
      float t = position(now);
      return t * t * (3 - 2 * t);
   }
}
