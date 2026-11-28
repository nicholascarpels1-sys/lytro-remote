package app.lytro.remote;
import android.app.Activity; import android.content.*; import android.graphics.*; import android.media.ExifInterface; import android.net.Uri; import android.os.*; import android.provider.MediaStore; import android.view.*; import android.widget.*; import java.io.*;
/** Photo editor for exported or standard images: exposure, contrast, saturation, warmth, sharpen, rotate, flip, save. */
public class EditorActivity extends Activity {
  static final String[] NAMES = {"Exposure", "Contrast", "Saturation", "Warmth", "Sharpen"};
  Bitmap full, prev; ImageView iv; TextView info; int[] val = {100, 100, 100, 100, 0}; int rot, baseRot; boolean flip; SeekBar[] bars = new SeekBar[5];
  Button b(String t, View.OnClickListener l) { Button x = new Button(this); x.setText(t); x.setAllCaps(false); x.setTextColor(-1);
    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(0xFF1E3A4C); g.setCornerRadius(28); x.setBackground(g); x.setOnClickListener(l); return x; }
  void toast(final String m) { runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }
  @Override protected void onCreate(Bundle st) {
    super.onCreate(st);
    LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.VERTICAL); r.setBackgroundColor(0xFF0B1620); r.setPadding(16, 40, 16, 16);
    LinearLayout bar = new LinearLayout(this);
    bar.addView(b("Open", v -> pick())); bar.addView(b("Rotate", v -> { rot = (rot + 90) % 360; render(); }));
    bar.addView(b("Flip", v -> { flip = !flip; render(); })); bar.addView(b("Reset", v -> reset())); bar.addView(b("Save", v -> save()));
    r.addView(bar);
    iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.FIT_CENTER); r.addView(iv, new LinearLayout.LayoutParams(-1, 0, 1));
    info = new TextView(this); info.setTextColor(0xFF88AABB); info.setText("Open a photo or an image exported from Lytro Desktop."); r.addView(info);
    for (int i = 0; i < 5; i++) {
      final int k = i; TextView t = new TextView(this); t.setText(NAMES[i]); t.setTextColor(-1); r.addView(t);
      SeekBar sb = new SeekBar(this); sb.setMax(i == 4 ? 100 : 200); sb.setProgress(val[i]); bars[i] = sb; r.addView(sb);
      sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
        public void onProgressChanged(SeekBar s, int p, boolean u) { val[k] = p; if (u) render(); }
        public void onStartTrackingTouch(SeekBar s) {} public void onStopTrackingTouch(SeekBar s) {} });
    }
    setContentView(r);
  }
  void pick() { Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("image/*"); startActivityForResult(i, 1); }
  @Override protected void onActivityResult(int rq, int rs, Intent d) { if (rq == 1 && rs == RESULT_OK && d != null) load(d.getData()); }
  void load(Uri u) {
    try {
      BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
      try (InputStream a = getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(a, null, o); }
      int mx = Math.max(o.outWidth, o.outHeight), ss = 1; while (mx / ss > 3000) ss *= 2;
      o = new BitmapFactory.Options(); o.inSampleSize = ss; Bitmap bm;
      try (InputStream a = getContentResolver().openInputStream(u)) { bm = BitmapFactory.decodeStream(a, null, o); }
      if (bm == null) { toast("Couldn't read that image. Export it as JPEG or PNG first."); return; }
      int deg = 0;
      try (InputStream a = getContentResolver().openInputStream(u)) { int ori = new ExifInterface(a).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1); deg = ori == 6 ? 90 : ori == 3 ? 180 : ori == 8 ? 270 : 0; } catch (Exception e) {}
      full = bm; baseRot = deg; float k = Math.min(1f, 1080f / Math.max(bm.getWidth(), bm.getHeight()));
      prev = Bitmap.createScaledBitmap(bm, Math.max(1, Math.round(bm.getWidth() * k)), Math.max(1, Math.round(bm.getHeight() * k)), true);
      reset(); info.setText(bm.getWidth() + " x " + bm.getHeight() + " (large images are reduced to 3000 px)");
    } catch (Exception e) { toast("Open failed: " + e.getMessage()); }
  }
  void reset() { val = new int[]{100, 100, 100, 100, 0}; for (int i = 0; i < 5; i++) bars[i].setProgress(val[i]); rot = baseRot; flip = false; render(); }
  void render() { if (prev != null) iv.setImageBitmap(process(prev)); }
  Bitmap process(Bitmap in) {
    float e = (val[0] - 100) / 100f, c = (val[1] - 100) / 100f, s = (val[2] - 100) / 100f, w = (val[3] - 100) / 100f;
    float g = (float) Math.pow(2, e * 1.5), f = 1 + c, t = 128 * (1 - f);
    ColorMatrix cm = new ColorMatrix(new float[]{g * f * (1 + 0.2f * w), 0, 0, 0, t, 0, g * f, 0, 0, t, 0, 0, g * f * (1 - 0.2f * w), 0, t, 0, 0, 0, 1, 0});
    ColorMatrix sat = new ColorMatrix(); sat.setSaturation(Math.max(0f, 1 + s)); cm.postConcat(sat);
    Matrix m = new Matrix(); m.postRotate(rot); if (flip) m.postScale(-1, 1);
    Bitmap src = Bitmap.createBitmap(in, 0, 0, in.getWidth(), in.getHeight(), m, true);
    Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
    Paint p = new Paint(Paint.FILTER_BITMAP_FLAG); p.setColorFilter(new ColorMatrixColorFilter(cm)); new Canvas(out).drawBitmap(src, 0, 0, p);
    return val[4] > 0 ? sharpen(out, val[4] / 100f * 1.5f) : out;
  }
  static int ch(int px, int sh) { return (px >> sh) & 255; }
  static Bitmap sharpen(Bitmap b, float a) {
    int w = b.getWidth(), h = b.getHeight(); int[] p = new int[w * h], o = new int[w * h]; b.getPixels(p, 0, w, 0, 0, w, h);
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int i = y * w + x;
      if (x == 0 || y == 0 || x == w - 1 || y == h - 1) { o[i] = p[i]; continue; }
      int res = 0xFF000000;
      for (int sh = 0; sh <= 16; sh += 8) {
        float v = (1 + 4 * a) * ch(p[i], sh) - a * (ch(p[i - 1], sh) + ch(p[i + 1], sh) + ch(p[i - w], sh) + ch(p[i + w], sh));
        res |= Math.max(0, Math.min(255, Math.round(v))) << sh; }
      o[i] = res; }
    Bitmap r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); r.setPixels(o, 0, w, 0, 0, w, h); return r;
  }
  void save() {
    if (full == null) { toast("Open a photo first."); return; }
    toast("Saving…");
    new Thread(() -> { try {
      Bitmap o = process(full); ContentValues cv = new ContentValues();
      cv.put(MediaStore.Images.Media.DISPLAY_NAME, "lytro_" + System.currentTimeMillis() + ".jpg"); cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
      if (Build.VERSION.SDK_INT >= 29) cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LytroRemote");
      Uri u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
      try (OutputStream os = getContentResolver().openOutputStream(u)) { o.compress(Bitmap.CompressFormat.JPEG, 95, os); }
      toast("Saved to Pictures/LytroRemote");
    } catch (Exception e) { toast("Save failed: " + e.getMessage()); } }).start();
  }
}
