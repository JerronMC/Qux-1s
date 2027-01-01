package com.qux.one;

import android.content.ComponentName;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.opengl.*;
import android.os.SystemClock;
import java.nio.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class Ui implements GLSurfaceView.Renderer {
    static class Btn {
        final String id; Bitmap bmp; final ComponentName app;
        int tex; float x, y, w, h, pop; float[] quad;
        Btn(String id, Bitmap bmp, ComponentName app) { this.id = id; this.bmp = bmp; this.app = app; }
    }

    static final String[][] OPTS = {
        {"bg", "Background", "Passthrough", "Beach", "Baseplate", "GrassLand", "Space", "Sunset"},
        {"color", "Hand Line", "White", "Cyan", "Green", "Pink"},
        {"size", "UI Size", "Medium", "Large", "Small"},
        {"dist", "UI Distance", "Normal", "Far", "Near"},
        {"click", "Click", "Pinch", "Pinch + Hold"},
        {"smooth", "Smoothing", "Normal", "High", "Low"},
        {"track", "Head Track", "On", "Off"},
        {"cam", "Camera", "Back", "Front"},
        {"voice", "Voice", "On", "Off"},
    };
    static final float[][] COLORS = {{1, 1, 1}, {.2f, .9f, 1}, {.3f, 1, .4f}, {1, .4f, .8f}};
    static final int[][] BONES = {{0,1},{1,2},{2,3},{3,4},{0,5},{5,6},{6,7},{7,8},{5,9},{9,10},{10,11},{11,12},{9,13},{13,14},{14,15},{15,16},{13,17},{17,18},{18,19},{19,20},{0,17}};
    static final int[] PALM = {0, 1, 2, 5, 9, 13, 17};

    final Main app;
    final List<Btn> apps = new CopyOnWriteArrayList<>();
    final List<Btn> shown = new ArrayList<>();
    final Btn gear = new Btn("gear", card("⚙", null), null);
    final Btn hint = new Btn("hint", null, null);
    volatile Bitmap frame;
    volatile float[] hand, rot;
    volatile boolean dirty = true;
    volatile String msg = "Say \"Qux Open\"";
    String shownMsg;
    Bitmap uploaded;
    int mode, page, W, H, prog, bgProg, camTex;
    float yaw, dx, dy, dw = 1, dh = 1;
    float[] smooth;
    boolean pinched, recentre;
    Btn hover, aim;
    long hoverStart;
    final FloatBuffer buf = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder()).asFloatBuffer();
    final float[] proj = new float[16], ortho = new float[16], viewM = new float[16];

    Ui(Main a) { app = a; }

    void say(String s) { msg = s; }
    int get(String k) { return app.prefs.getInt(k, 0); }

    static Bitmap card(String label, Drawable icon) {
        Bitmap b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xE6252A36);
        c.drawRoundRect(4, 4, 252, 252, 48, 48, p);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        if (icon != null) {
            icon.setBounds(64, 30, 192, 158);
            icon.draw(c);
            p.setTextSize(30);
            String s = label.length() > 14 ? label.substring(0, 13) + "…" : label;
            c.drawText(s, 128, 215, p);
        } else {
            String[] lines = label.split("\n");
            p.setTextSize(lines[0].length() < 3 ? 150 : 34);
            float y = 128 - (lines.length - 1) * 24 - (p.ascent() + p.descent()) / 2;
            for (String s : lines) { c.drawText(s, 128, y, p); y += 48; }
        }
        return b;
    }

    void open(int m) {
        if (m != 0 && mode == 0) recentre = true;
        mode = m; page = 0; dirty = true;
        say(m == 0 ? "Say \"Qux Open\"" : m == 1 ? "Point, then pinch to click" : "Settings");
    }

    void add(Btn b, float x, float y, float w, float h) { b.x = x; b.y = y; b.w = w; b.h = h; shown.add(b); }
    Btn button(String id, String text) { return new Btn(id, card(text, null), null); }

    void rebuild() {
        dirty = false;
        for (Btn b : shown) if (b.app == null && b.tex != 0) { GLES20.glDeleteTextures(1, new int[]{b.tex}, 0); b.tex = 0; }
        shown.clear();
        hover = aim = null;
        if (mode == 1) {
            int pages = Math.max(1, (apps.size() + 9) / 10);
            page = (page + pages) % pages;
            for (int i = 0; i < 10 && page * 10 + i < apps.size(); i++)
                add(apps.get(page * 10 + i), (i % 5 - 2) * .55f, .3f - (i / 5) * .55f, .48f, .48f);
            add(button("prev", "<"), -.55f, -.73f, .34f, .34f);
            add(button("close", "Close\n" + (page + 1) + "/" + pages), 0, -.73f, .34f, .34f);
            add(button("next", ">"), .55f, -.73f, .34f, .34f);
        } else if (mode == 2) {
            for (int i = 0; i < OPTS.length; i++)
                add(button("opt" + i, OPTS[i][1] + "\n" + OPTS[i][2 + get(OPTS[i][0])]), (i % 5 - 2) * .55f, .25f - (i / 5) * .55f, .48f, .48f);
            add(button("recentre", "Recenter"), (4 - 2) * .55f, -.3f, .48f, .48f);
            add(button("close", "Close"), 0, -.73f, .34f, .34f);
        }
    }

    void press(Btn b) {
        if (b.id.equals("gear")) open(mode == 2 ? 0 : 2);
        else if (b.id.equals("close")) open(0);
        else if (b.id.equals("prev")) { page--; dirty = true; }
        else if (b.id.equals("next")) { page++; dirty = true; }
        else if (b.id.equals("recentre")) recentre = true;
        else if (b.id.equals("app")) app.launch(b.app);
        else if (b.id.startsWith("opt")) {
            String[] o = OPTS[Integer.parseInt(b.id.substring(3))];
            app.prefs.edit().putInt(o[0], (get(o[0]) + 1) % (o.length - 2)).apply();
            dirty = true;
            if (o[0].equals("cam")) app.runOnUiThread(app::startCamera);
            if (o[0].equals("voice")) app.runOnUiThread(app::startVoice);
        }
    }

    Btn hit(float x, float y) {
        if (inside(gear.quad, x, y)) return gear;
        for (Btn b : shown) if (inside(b.quad, x, y)) return b;
        return null;
    }

    static boolean inside(float[] q, float x, float y) {
        if (q == null) return false;
        int pos = 0, neg = 0;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float c = (q[j*2] - q[i*2]) * (y - q[i*2+1]) - (q[j*2+1] - q[i*2+1]) * (x - q[i*2]);
            if (c > 0) pos++; else neg++;
        }
        return pos == 4 || neg == 4;
    }

    void tap(float x, float y) {
        Btn b = hit(x, y);
        if (b != null) press(b); else if (mode == 0) open(1);
    }

    static int shader(String vs, String fs) {
        int p = GLES20.glCreateProgram();
        int[] type = {GLES20.GL_VERTEX_SHADER, GLES20.GL_FRAGMENT_SHADER};
        String[] src = {vs, fs};
        for (int i = 0; i < 2; i++) {
            int s = GLES20.glCreateShader(type[i]);
            GLES20.glShaderSource(s, src[i]);
            GLES20.glCompileShader(s);
            GLES20.glAttachShader(p, s);
        }
        GLES20.glBindAttribLocation(p, 0, "p");
        GLES20.glBindAttribLocation(p, 1, "t");
        GLES20.glLinkProgram(p);
        return p;
    }

    static int upload(int tex, Bitmap b) {
        if (tex == 0) {
            int[] id = new int[1];
            GLES20.glGenTextures(1, id, 0);
            tex = id[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        } else GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
        return tex;
    }

    public void onSurfaceCreated(GL10 g, EGLConfig c) {
        prog = shader("uniform mat4 m;attribute vec3 p;attribute vec2 t;varying vec2 v,s;void main(){v=t;s=p.xy;gl_Position=m*vec4(p,1.);}",
            "precision mediump float;uniform sampler2D x;uniform int k;uniform vec4 c,r;varying vec2 v,s;void main(){" +
            "if(k==1)gl_FragColor=c;else if(k==2)gl_FragColor=texture2D(x,(s-r.xy)/r.zw);else gl_FragColor=texture2D(x,v)*c;}");
        bgProg = shader("attribute vec3 p;uniform mat3 m;uniform vec2 f;varying vec3 d;void main(){d=m*vec3(p.xy*f,-1.);gl_Position=vec4(p.xy,0.,1.);}",
            "precision mediump float;uniform int k;varying vec3 d;" +
            "float h(vec2 q){return fract(sin(mod(dot(q,vec2(12.9,78.2)),6.283))*437.5);}" +
            "void main(){vec3 r=normalize(d);vec3 col;" +
            "if(k==4){col=vec3(.01,.01,.05)+step(.995,h(floor(r.xy*150.)+floor(r.z*150.)));}" +
            "else{vec3 top=k==5?vec3(.2,.1,.4):vec3(.25,.55,.95);vec3 hor=k==5?vec3(1.,.5,.25):vec3(.75,.88,1.);" +
            "col=mix(hor,top,clamp(r.y*2.,0.,1.));if(k==5)col+=vec3(1.,.8,.4)*step(.995,dot(r,normalize(vec3(0.,.08,-1.))));" +
            "if(r.y<0.){vec2 q=r.xz*(1.6/-r.y);vec3 g;" +
            "if(k==1){float w=q.y+sin(q.x*.7)*.6;g=w<-9.?vec3(.05,.45,.65)+.08*sin(w*2.):w<-8.4?vec3(.95):vec3(.93,.82,.58)+.05*h(floor(q*8.));}" +
            "else if(k==2){vec2 a=abs(fract(q)-.5);g=vec3(.4)+.08*step(length(a),.25)-.15*step(.47,max(a.x,a.y));}" +
            "else if(k==3){g=vec3(.25,.6,.2)+.1*h(floor(q*6.))+.05*h(floor(q));}" +
            "else g=vec3(.18,.08,.12);" +
            "col=mix(g,hor,smoothstep(10.,45.,length(q)));}}gl_FragColor=vec4(col,1.);}");
        camTex = 0; uploaded = null; gear.tex = hint.tex = 0; shownMsg = null;
        for (Btn b : apps) b.tex = 0;
        for (Btn b : shown) b.tex = 0;
    }

    public void onSurfaceChanged(GL10 g, int w, int h) {
        W = w; H = h;
        GLES20.glViewport(0, 0, w, h);
        Matrix4.perspective(proj, 60, w / (float) h);
        android.opengl.Matrix.orthoM(ortho, 0, 0, w, h, 0, -1, 1);
    }

    static class Matrix4 {
        static void perspective(float[] m, float fov, float aspect) { android.opengl.Matrix.perspectiveM(m, 0, fov, aspect, .1f, 100); }
    }

    // mode: 0 textured, 1 solid colour, 2 camera sampled by screen position
    void draw(float[] m, float[] xyz, int count, int prim, int k, int tex, float r, float g, float b, float a) {
        GLES20.glUseProgram(prog);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "m"), 1, false, m, 0);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, "k"), k);
        GLES20.glUniform4f(GLES20.glGetUniformLocation(prog, "c"), r, g, b, a);
        GLES20.glUniform4f(GLES20.glGetUniformLocation(prog, "r"), dx, dy, dw, dh);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
        buf.clear(); buf.put(xyz, 0, count * 5); buf.position(0);
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 20, buf);
        buf.position(3);
        GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, 20, buf);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glEnableVertexAttribArray(1);
        GLES20.glDrawArrays(prim, 0, count);
    }

    static float[] rect(float l, float t, float r, float b) {
        return new float[]{l,t,0,0,0, r,t,0,1,0, r,b,0,1,1, l,b,0,0,1};
    }

    void drawRect(Btn b, float l, float t, float w, float h) {
        if (b.tex == 0) b.tex = upload(0, b.bmp);
        draw(ortho, rect(l, t, l + w, t + h), 4, GLES20.GL_TRIANGLE_FAN, 0, b.tex, 1, 1, 1, 1);
        b.quad = new float[]{l, t, l + w, t, l + w, t + h, l, t + h};
    }

    void tile(Btn b, float[] vp) {
        b.pop += ((b == hover ? 1 : 0) - b.pop) * .25f;
        if (b.tex == 0) b.tex = upload(0, b.bmp);
        float size = new float[]{1, 1.2f, .82f}[get("size")], dist = new float[]{2f, 2.6f, 1.6f}[get("dist")];
        float w = b.w * size / 2 * (1 + b.pop * .08f), h = b.h * size / 2 * (1 + b.pop * .08f);
        float[] verts = {-w,h,0,0,0, w,h,0,1,0, w,-h,0,1,1, -w,-h,0,0,1};
        float[] m = new float[16], mvp = new float[16];
        for (int layer = 3; layer >= 0; layer--) { // stacked layers give real thickness
            android.opengl.Matrix.setIdentityM(m, 0);
            android.opengl.Matrix.rotateM(m, 0, yaw - (float) Math.toDegrees(b.x * size / dist), 0, 1, 0);
            android.opengl.Matrix.translateM(m, 0, 0, b.y * size, -dist + b.pop * .15f - layer * .015f);
            android.opengl.Matrix.multiplyMM(mvp, 0, vp, 0, m, 0);
            float shade = layer == 0 ? 1 : .4f;
            draw(mvp, verts, 4, GLES20.GL_TRIANGLE_FAN, 0, b.tex, shade, shade, shade, 1);
        }
        float[] q = new float[8];
        for (int i = 0; i < 4; i++) {
            float[] in = {verts[i*5], verts[i*5+1], 0, 1}, out = new float[4];
            android.opengl.Matrix.multiplyMV(out, 0, mvp, 0, in, 0);
            if (out[3] <= 0) { b.quad = null; return; }
            q[i*2] = (out[0] / out[3] + 1) * W / 2;
            q[i*2+1] = (1 - out[1] / out[3]) * H / 2;
        }
        b.quad = q;
    }

    void capsule(float x1, float y1, float x2, float y2, float rad, int k, float[] c) {
        float[] v = new float[22 * 5];
        double base = Math.atan2(y2 - y1, x2 - x1);
        for (int i = 0; i < 22; i++) {
            boolean end = i < 11;
            double a = base + (end ? -Math.PI / 2 + Math.PI * i / 10 : Math.PI / 2 + Math.PI * (i - 11) / 10);
            v[i*5] = (end ? x2 : x1) + (float) Math.cos(a) * rad;
            v[i*5+1] = (end ? y2 : y1) + (float) Math.sin(a) * rad;
        }
        draw(ortho, v, 22, GLES20.GL_TRIANGLE_FAN, k, camTex, c[0], c[1], c[2], 1);
    }

    void handShape(float[] p, float grow, int k, float[] c) {
        float s = (float) Math.hypot(p[18] - p[0], p[19] - p[1]);
        for (int[] b : BONES)
            capsule(p[b[0]*2], p[b[0]*2+1], p[b[1]*2], p[b[1]*2+1], s * (b[1] <= 4 ? .17f : .13f) + grow, k, c);
        float[] v = new float[PALM.length * 5];
        for (int i = 0; i < PALM.length; i++) { v[i*5] = p[PALM[i]*2]; v[i*5+1] = p[PALM[i]*2+1]; }
        draw(ortho, v, PALM.length, GLES20.GL_TRIANGLE_FAN, k, camTex, c[0], c[1], c[2], 1);
    }

    public void onDrawFrame(GL10 g) {
        if (dirty) rebuild();
        GLES20.glClearColor(0, 0, 0, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        GLES20.glDisable(GLES20.GL_BLEND);

        float[] r = get("track") == 0 ? rot : null;
        android.opengl.Matrix.setIdentityM(viewM, 0);
        float[] inv = {1,0,0, 0,1,0, 0,0,1};
        if (r != null) for (int i = 0; i < 3; i++) {
            viewM[i] = r[i]; viewM[4+i] = r[6+i]; viewM[8+i] = -r[3+i];
            inv[i*3] = r[i]; inv[i*3+1] = r[6+i]; inv[i*3+2] = -r[3+i];
        }
        if (r == null) yaw = 0;
        else if (recentre) { yaw = (float) Math.toDegrees(Math.atan2(r[2], -r[5])); recentre = false; }

        Bitmap f = frame;
        if (f != null) {
            if (f != uploaded) { camTex = upload(camTex, f); uploaded = f; }
            float scale = Math.max(W / (float) f.getWidth(), H / (float) f.getHeight());
            dw = f.getWidth() * scale; dh = f.getHeight() * scale;
            dx = (W - dw) / 2; dy = (H - dh) / 2;
        }
        int bg = get("bg");
        if (bg == 0) {
            if (f != null) draw(ortho, rect(dx, dy, dx + dw, dy + dh), 4, GLES20.GL_TRIANGLE_FAN, 0, camTex, 1, 1, 1, 1);
        } else {
            GLES20.glUseProgram(bgProg);
            float t = (float) Math.tan(Math.toRadians(30));
            GLES20.glUniform2f(GLES20.glGetUniformLocation(bgProg, "f"), t * W / H, t);
            GLES20.glUniformMatrix3fv(GLES20.glGetUniformLocation(bgProg, "m"), 1, false, inv, 0);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(bgProg, "k"), bg);
            buf.clear(); buf.put(new float[]{-1,-1, 1,-1, -1,1, 1,1}); buf.position(0);
            GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 0, buf);
            GLES20.glEnableVertexAttribArray(0);
            GLES20.glDisableVertexAttribArray(1);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }

        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        float[] vp = new float[16];
        android.opengl.Matrix.multiplyMM(vp, 0, proj, 0, viewM, 0);
        for (Btn b : shown) tile(b, vp);
        drawRect(gear, H * .03f, H * .03f, H * .14f, H * .14f);

        String m = msg;
        if (!m.equals(shownMsg)) {
            Bitmap b = Bitmap.createBitmap(1024, 64, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE); p.setTextSize(36); p.setTextAlign(Paint.Align.CENTER);
            p.setShadowLayer(6, 0, 2, Color.BLACK);
            new Canvas(b).drawText(m, 512, 44, p);
            hint.bmp = b;
            hint.tex = upload(hint.tex, b);
            shownMsg = m;
        }
        drawRect(hint, W / 2f - H * .64f, H * .9f, H * 1.28f, H * .08f);

        float[] raw = hand;
        if (raw == null || f == null) { smooth = null; hover = null; pinched = false; return; }
        float[] target = new float[42];
        for (int i = 0; i < 42; i++) target[i] = i % 2 == 0 ? dx + raw[i] * dw : dy + raw[i] * dh;
        if (smooth == null) smooth = target.clone();
        float base = new float[]{.35f, .2f, .6f}[get("smooth")];
        for (int i = 0; i < 42; i++) { // more smoothing when still, less lag when moving
            float a = Math.min(.9f, base + Math.abs(target[i] - smooth[i]) / (H * .12f));
            smooth[i] += (target[i] - smooth[i]) * a;
        }
        float[] p = smooth;
        float[] line = COLORS[get("color")];
        handShape(p, H * .007f, 1, line);
        handShape(p, 0, 2, line); // real hand pixels on top, so the hand covers the UI

        float size = (float) Math.hypot(p[18] - p[0], p[19] - p[1]);
        float ratio = (float) Math.hypot(p[8] - p[16], p[9] - p[17]) / Math.max(size, 1);
        capsule(p[16], p[17], p[16], p[17], H * (pinched ? .012f : .018f), 1, line);
        Btn now = hit(p[16], p[17]);
        long time = SystemClock.uptimeMillis();
        if (now != hover) { hover = now; hoverStart = time; }
        if (ratio > .5f) aim = now;
        if (!pinched && ratio < .28f) { pinched = true; if (aim != null) press(aim); aim = null; }
        else if (pinched && ratio > .45f) pinched = false;
        else if (get("click") == 1 && hover != null && time - hoverStart > 1200) {
            hoverStart = time + 100000;
            press(hover);
        }
    }
}
