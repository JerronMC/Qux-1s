package com.qux.one;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.net.*;

// phone controllers over the same Wi-Fi
public class Net {
    static final int PORT = 47777;

    static class Host extends Thread {
        final int code = 1000 + new java.util.Random().nextInt(9000);
        final float[][] pad = new float[2][3]; // x, y, buttons
        final long[] seen = new long[2];
        DatagramSocket sock;
        boolean on(int i) { return System.currentTimeMillis() - seen[i] < 1000; }
        public void run() {
            try {
                sock = new DatagramSocket(PORT);
                byte[] in = new byte[128], ok = "OK".getBytes();
                while (true) {
                    DatagramPacket p = new DatagramPacket(in, in.length);
                    sock.receive(p);
                    String[] s = new String(in, 0, p.getLength()).split(" ");
                    if (s.length != 6 || !s[0].equals("QUX") || !s[1].equals("" + code)) continue;
                    int i = s[2].equals("1") ? 1 : 0;
                    for (int k = 0; k < 3; k++) pad[i][k] = Float.parseFloat(s[3 + k]);
                    seen[i] = System.currentTimeMillis();
                    sock.send(new DatagramPacket(ok, 2, p.getSocketAddress()));
                }
            } catch (Exception ignored) {}
        }
        void close() { if (sock != null) sock.close(); }
    }

    static class Pad extends View {
        final int side; // 0 right, 1 left
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        volatile float jx, jy;
        volatile int held, tapped;
        volatile long okAt;
        volatile boolean running = true;

        Pad(Context c, int side, String code) {
            super(c);
            this.side = side;
            setKeepScreenOn(true);
            new Thread(() -> {
                try (DatagramSocket s = new DatagramSocket()) {
                    s.setBroadcast(true);
                    s.setSoTimeout(30);
                    InetAddress to = InetAddress.getByName("255.255.255.255");
                    byte[] in = new byte[16];
                    while (running) {
                        int b = held | tapped;
                        tapped = 0;
                        byte[] out = ("QUX " + code + " " + side + " " + jx + " " + jy + " " + b).getBytes();
                        s.send(new DatagramPacket(out, out.length, to, PORT));
                        try {
                            DatagramPacket r = new DatagramPacket(in, in.length);
                            s.receive(r);
                            to = r.getAddress();
                            okAt = System.currentTimeMillis();
                            Thread.sleep(16);
                        } catch (SocketTimeoutException ignored) {}
                        postInvalidate();
                    }
                } catch (Exception ignored) {}
            }).start();
        }

        @Override protected void onDetachedFromWindow() { running = false; super.onDetachedFromWindow(); }

        void circle(Canvas c, float x, float y, float r, int color, String text) {
            p.setColor(color);
            c.drawCircle(x, y, r, p);
            p.setColor(Color.WHITE);
            p.setTextSize(r * .6f);
            c.drawText(text, x, y + r * .2f, p);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = Math.min(w, h) * .18f;
            c.drawColor(0xFF0B0E18);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(Color.WHITE);
            p.setTextSize(r * .28f);
            c.drawText((side == 0 ? "RIGHT" : "LEFT") + (System.currentTimeMillis() - okAt < 1000 ? " · Connected" : " · Waiting to connect..."), w / 2, r * .6f, p);
            circle(c, w * .3f, h * .6f, r, 0xFF252C44, "");
            circle(c, w * .3f + jx * r * .6f, h * .6f + jy * r * .6f, r * .45f, 0xFF33B5E6, "");
            circle(c, w * .75f, h * .72f, r * .5f, (held & 1) != 0 ? 0xFF33E6FF : 0xFF3A4668, side == 0 ? "A" : "X");
            circle(c, w * .75f, h * .44f, r * .5f, (held & 2) != 0 ? 0xFFFF66CC : 0xFF3A4668, side == 0 ? "B" : "Y");
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float w = getWidth(), h = getHeight(), r = Math.min(w, h) * .18f, x = 0, y = 0;
            int b = 0, act = e.getActionMasked();
            for (int i = 0; i < e.getPointerCount(); i++) {
                if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL
                    || act == MotionEvent.ACTION_POINTER_UP && i == e.getActionIndex()) continue;
                float tx = e.getX(i), ty = e.getY(i);
                if (tx < w * .55f) {
                    x = Math.max(-1, Math.min(1, (tx - w * .3f) / r));
                    y = Math.max(-1, Math.min(1, (ty - h * .6f) / r));
                } else b |= ty > h * .58f ? 1 : 2;
            }
            jx = x; jy = y;
            if ((b & ~held) != 0) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            tapped |= b & ~held;
            held = b;
            invalidate();
            return true;
        }
    }
}
