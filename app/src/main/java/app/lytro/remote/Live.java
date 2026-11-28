package app.lytro.remote;
import java.io.*; import java.net.*;
/** Live view receivers. UDP multicast 224.0.0.100:10101 (lytro_unlock) and TCP 8901 (Remote APK, untested). */
class Live {
  interface Sink { void frame(byte[] jpeg); void status(String s); }
  volatile boolean run; Thread t; final Sink sink; final ByteArrayOutputStream buf = new ByteArrayOutputStream();
  Live(Sink s) { sink = s; }
  void stop() { run = false; if (t != null) t.interrupt(); }
  void feed(byte[] d, int n) {
    if (buf.size() > (4 << 20)) buf.reset();
    buf.write(d, 0, n);
    byte[] b = buf.toByteArray(); int s = -1;
    for (int i = 0; i + 1 < b.length; i++) if ((b[i] & 255) == 0xFF && (b[i+1] & 255) == 0xD8) { s = i; break; }
    if (s < 0) return;
    for (int i = b.length - 2; i > s; i--) if ((b[i] & 255) == 0xFF && (b[i+1] & 255) == 0xD9) {
      byte[] f = java.util.Arrays.copyOfRange(b, s, i + 2);
      buf.reset(); buf.write(b, i + 2, b.length - i - 2); sink.frame(f); return; }
  }
  void udp(final String iface) { start(() -> {
    try (MulticastSocket ms = new MulticastSocket(10101)) {
      ms.setSoTimeout(3000); ms.joinGroup(InetAddress.getByName("224.0.0.100"));
      sink.status("Listening for UDP frames…"); byte[] d = new byte[65536]; int quiet = 0;
      while (run) { try { DatagramPacket p = new DatagramPacket(d, d.length); ms.receive(p); quiet = 0; feed(d, p.getLength()); }
        catch (SocketTimeoutException e) { if (++quiet == 2) sink.status("No UDP frames yet. Live view may need enabling on the camera."); } }
    } catch (Exception e) { sink.status("UDP failed: " + e.getMessage()); } }); }
  void tcp(final String host, final android.net.Network net) { start(() -> {
    try (Socket s = new Socket()) {
      if (net != null) try { net.bindSocket(s); } catch (IOException e) {}
      s.connect(new InetSocketAddress(host, 8901), 4000); s.setSoTimeout(5000);
      s.getOutputStream().write("GET / HTTP/1.0\r\n\r\n".getBytes("US-ASCII"));
      InputStream in = s.getInputStream(); sink.status("Connected to 8901…"); byte[] d = new byte[16384]; int n;
      while (run && (n = in.read(d)) > 0) feed(d, n);
    } catch (Exception e) { sink.status("8901 failed: " + e.getMessage()); } }); }
  private void start(Runnable r) { stop(); buf.reset(); run = true; t = new Thread(r); t.start(); }
}
