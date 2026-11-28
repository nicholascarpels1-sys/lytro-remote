package app.lytro.remote;
import android.content.Context; import android.graphics.*; import android.view.View;
/** Exposure meter: luma histogram from live view frames, plus clipping warnings. */
class Meter extends View {
  int[] h = new int[64]; Paint p = new Paint(); String text = "No frames";
  Meter(Context c) { super(c); }
  void update(Bitmap b) {
    int w = b.getWidth(), ht = b.getHeight(); int[] px = new int[w * ht]; b.getPixels(px, 0, w, 0, 0, w, ht);
    int[] n = new int[64]; long sum = 0; int hi = 0, lo = 0;
    for (int c : px) { int y = (int)(0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255));
      n[y >> 2]++; sum += y; if (y >= 250) hi++; if (y <= 5) lo++; }
    h = n; float mean = sum / (float) px.length;
    text = String.format("Mean %.0f/255  Blown %.1f%%  Crushed %.1f%%  %s", mean, 100f * hi / px.length, 100f * lo / px.length,
      hi * 20 > px.length ? "OVER" : lo * 2 > px.length ? "UNDER" : "OK");
    post(this::invalidate);
  }
  @Override protected void onDraw(Canvas c) {
    int max = 1; for (int v : h) max = Math.max(max, v);
    float w = getWidth() / 64f, ht = getHeight() - 36;
    p.setColor(0xFF88CCFF); for (int i = 0; i < 64; i++) c.drawRect(i * w, ht - ht * h[i] / max, (i + 1) * w, ht, p);
    p.setColor(0xFFFFFFFF); p.setTextSize(28); c.drawText(text, 4, getHeight() - 6, p);
  }
}
