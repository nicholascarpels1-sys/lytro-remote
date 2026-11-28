package app.lytro.remote;
import java.io.*; import java.net.*; import java.nio.*; import android.net.Network;
/** Control link. Only commands verified in the Remote APK are used: shutter, AF, zoom/focus position, battery. */
class Cam {
  static final byte[] MAGIC = {(byte)0xAF, 0x55, (byte)0xAA, (byte)0xFA};
  Socket s; DataInputStream in; OutputStream out;
  void open(String host, int port, Network net) throws IOException {
    s = new Socket(); s.setSoTimeout(5000); s.setTcpNoDelay(true);
    if (net != null) try { net.bindSocket(s); } catch (IOException e) {}
    s.connect(new InetSocketAddress(host, port), 3000);
    in = new DataInputStream(new BufferedInputStream(s.getInputStream())); out = s.getOutputStream();
  }
  void close() { try { if (s != null) s.close(); } catch (IOException e) {} }
  static byte[] packet(int a, int b, int c, byte[] p) {
    ByteBuffer bb = ByteBuffer.allocate(28 + p.length).order(ByteOrder.LITTLE_ENDIAN);
    bb.put(MAGIC).putInt(p.length).putInt(0).put((byte)a).put((byte)0).put((byte)b).put((byte)c);
    bb.position(28); bb.put(p); return bb.array();
  }
  synchronized byte[] send(byte[] pkt) throws IOException {
    out.write(pkt); out.flush();
    byte[] h = new byte[28]; in.readFully(h);
    for (int i = 0; i < 4; i++) if (h[i] != MAGIC[i]) throw new IOException("Unrecognised camera reply");
    int n = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN).getInt(4);
    if (n < 0 || n > (1 << 21)) throw new IOException("Bad reply length");
    byte[] r = new byte[n]; in.readFully(r); return r;
  }
  void shutter() throws IOException { send(packet(0xC0, 0, 0, new byte[0])); }
  void autofocus() throws IOException { send(packet(0xC0, 14, 0, new byte[0])); }
  void zoom(float v) throws IOException { send(pos(3, v)); }
  void focus(float v) throws IOException { send(pos(8, v)); }
  static byte[] pos(int mode, float v) {
    if (!(v >= 0 && v <= 1)) throw new IllegalArgumentException("Position must be between 0 and 1");
    byte[] f = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array();
    return packet(0xC0, 12, mode, f);
  }
  String battery() throws IOException {
    byte[] p = packet(0xC6, 6, 0, new byte[0]);
    ByteBuffer.wrap(p).order(ByteOrder.LITTLE_ENDIAN).putInt(4, 4).putInt(8, 1);
    byte[] r = send(p);
    if (r.length >= 4) { float f = ByteBuffer.wrap(r).order(ByteOrder.LITTLE_ENDIAN).getFloat();
      if (f >= 1 && f <= 100) return Math.round(f) + "%"; }
    return r.length > 0 && (r[0] & 255) <= 100 ? (r[0] & 255) + "%" : "unavailable";
  }
}
interface Op { void run() throws Exception; }
