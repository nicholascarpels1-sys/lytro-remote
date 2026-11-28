package app.lytro.remote;
import android.app.Activity; import android.graphics.*; import android.net.*; import android.net.wifi.WifiManager; import android.os.*; import android.view.*; import android.widget.*;
public class MainActivity extends Activity {
  Cam cam = new Cam(); Network wifi; Live live; Meter meter; ImageView img; TextView status; EditText host;
  Handler ui = new Handler(Looper.getMainLooper()); WifiManager.MulticastLock lock;
  Handler io; volatile boolean connected; long lastSend;
  void say(String s) { ui.post(() -> status.setText(s)); }
  Button btn(String t, View.OnClickListener l) { Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setTextColor(0xFFFFFFFF);
    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(0xFF1E3A4C); g.setCornerRadius(28); b.setBackground(g);
    b.setOnClickListener(l); return b; }
  void job(final Op o) { io.post(() -> { try { o.run(); } catch (Exception e) { say("Error: " + e.getMessage()); } }); }
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    HandlerThread ht = new HandlerThread("cam"); ht.start(); io = new Handler(ht.getLooper());
    LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.VERTICAL); r.setPadding(24, 48, 24, 24); r.setBackgroundColor(0xFF111111);
    TextView title = new TextView(this); title.setText("Lytro Remote"); title.setTextSize(26); title.setTextColor(0xFF4FD1C5); r.addView(title);
    host = new EditText(this); host.setText("10.100.1.1"); host.setTextColor(-1); r.addView(host);
    status = new TextView(this); status.setTextColor(-1); status.setText("Join the camera's Wi-Fi, then Connect."); r.addView(status);
    r.addView(btn("Connect", v -> connect()));
    r.addView(btn("Photo editor", v -> startActivity(new android.content.Intent(this, EditorActivity.class))));
    img = new ImageView(this); img.setAdjustViewBounds(true); r.addView(img, new LinearLayout.LayoutParams(-1, 520));
    meter = new Meter(this); r.addView(meter, new LinearLayout.LayoutParams(-1, 200));
    LinearLayout row = new LinearLayout(this);
    row.addView(btn("Live UDP", v -> startLive(false))); row.addView(btn("Live 8901", v -> startLive(true))); row.addView(btn("Stop", v -> { if (live != null) live.stop(); }));
    r.addView(row);
    LinearLayout row2 = new LinearLayout(this);
    row2.addView(btn("Shutter", v -> job(cam::shutter))); row2.addView(btn("AF", v -> job(cam::autofocus)));
    row2.addView(btn("Battery", v -> job(() -> say("Battery " + cam.battery())))); r.addView(row2);
    r.addView(slider("Zoom", true)); r.addView(slider("Focus", false));
    setContentView(r);
    live = new Live(new Live.Sink() {
      public void frame(byte[] j) { Bitmap bm = BitmapFactory.decodeByteArray(j, 0, j.length); if (bm == null) return;
        ui.post(() -> img.setImageBitmap(bm)); Bitmap sm = Bitmap.createScaledBitmap(bm, 160, Math.max(1, 160 * bm.getHeight() / bm.getWidth()), true); meter.update(sm); }
      public void status(String s) { say(s); } });
  }
  View slider(String name, final boolean zoom) {
    LinearLayout l = new LinearLayout(this); TextView t = new TextView(this); t.setText(name); t.setTextColor(-1); l.addView(t);
    SeekBar s = new SeekBar(this); s.setMax(100); l.addView(s, new LinearLayout.LayoutParams(-1, -2));
    s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar sb, int p, boolean user) { long n = SystemClock.uptimeMillis(); if (!user || !connected || n - lastSend < 150) return; lastSend = n;
        final float v = p / 100f; job(() -> { if (zoom) cam.zoom(v); else cam.focus(v); }); }
      public void onStartTrackingTouch(SeekBar sb) {}
      public void onStopTrackingTouch(SeekBar sb) { final float v = sb.getProgress() / 100f; job(() -> { if (zoom) cam.zoom(v); else cam.focus(v); }); } });
    return l;
  }
  void connect() {
    ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
    for (Network n : cm.getAllNetworks()) { NetworkCapabilities c = cm.getNetworkCapabilities(n); if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) wifi = n; }
    if (wifi == null) { say("Join the camera's Wi-Fi first."); return; }
    cm.bindProcessToNetwork(wifi);
    final String typed = host.getText().toString().trim(); say("Connecting…");
    io.post(() -> {
      java.util.LinkedHashSet<String> hs = new java.util.LinkedHashSet<>(); hs.add(typed); hs.add("192.168.43.1"); hs.add("10.100.1.1");
      String err = "";
      for (final String h : hs) {
        try { cam.close(); cam.open(h, 5678, wifi); connected = true; final String bat = cam.battery(); ui.post(() -> host.setText(h)); say("Connected to " + h + " · battery " + bat); keepAlive(); return; }
        catch (Exception e) { err = String.valueOf(e.getMessage()); }
      }
      connected = false; say("Couldn't reach the camera at " + hs + ". Last error: " + err + ". Check you are on the camera's Wi-Fi.");
    });
  }
  void keepAlive() { io.postDelayed(() -> { if (!connected) return; try { cam.battery(); keepAlive(); } catch (Exception e) { connected = false; say("Camera disconnected (it sleeps after inactivity)."); } }, 10000); }
  void startLive(boolean tcp) {
    if (lock == null) { lock = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createMulticastLock("lytro"); lock.acquire(); }
    if (tcp) live.tcp(host.getText().toString().trim(), wifi); else live.udp(null);
  }
  @Override protected void onDestroy() { super.onDestroy(); connected = false; live.stop(); cam.close(); if (lock != null) lock.release(); }
}
