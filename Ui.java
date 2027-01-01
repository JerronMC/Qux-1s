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
        int tex; long born; float x, y, w, h, pop; float[] quad;
        Btn(String id, Bitmap bmp, ComponentName app) { this.id = id; this.bmp = bmp; this.app = app; }
    }

    static final String[][] OPTS = {
        {"bg", "Background", "Passthrough", "Beach", "Baseplate", "GrassLand", "Space", "Sunset", "Neon", "Mountains", "Snow", "Desert", "Ocean", "Aurora"},
        {"color", "Hand Color", "Cyan", "White", "Green", "Pink", "Red", "Yellow", "Purple", "Orange", "Blue"},
        {"size", "UI Size", "Medium", "Large", "Small"},
        {"dist", "UI Distance", "Normal", "Far", "Near"},
        {"click", "Click", "Point", "Pinch", "Pinch + Hold"},
        {"avatar", "Arms + Head", "On", "Off"},
        {"smooth", "Smoothing", "Normal", "High", "Low"},
        {"track", "Head Track", "On", "Off"},
        {"cam", "Camera", "Back", "Front"},
        {"voice", "Voice", "On", "Off"},
        {"hands", "Hands", "Two", "One"},
        {"palm", "Palm Menu", "On", "Off"},
        {"look", "VR Hands", "Drawn", "Real"},
        {"style", "Hand Style", "Glass", "Solid", "Neon", "Skeleton", "Rainbow", "Hologram", "Lava"},
        {"copier", "Hold Copier", "On", "Off"},
        {"face", "Eyes + Mouth", "On", "Off"},
        {"eyes", "Eye Spacing", "Normal", "Wider", "Closer"},
        {"gpu", "Tracking", "Standard", "Fast GPU"},
        {"split", "Split Screen", "Off", "On"},
        {"gfx", "Graphics", "Balanced", "Sharp", "Fast"},
    };
    static final float[][] COLORS = {{.2f, .9f, 1}, {1, 1, 1}, {.3f, 1, .4f}, {1, .4f, .8f}, {1, .25f, .2f}, {1, .9f, .2f}, {.65f, .35f, 1}, {1, .55f, .1f}, {.2f, .4f, 1}};
    static final int[][] BONES = {{0,1},{1,2},{2,3},{3,4},{0,5},{5,6},{6,7},{7,8},{5,9},{9,10},{10,11},{11,12},{9,13},{13,14},{14,15},{15,16},{13,17},{17,18},{18,19},{19,20},{0,17}};
    static final int[][] SEGS = {{0,1},{1,2},{2,3},{3,4},{0,5},{5,6},{6,7},{7,8},{5,9},{9,10},{10,11},{11,12},{9,13},{13,14},{14,15},{15,16},{13,17},{17,18},{18,19},{19,20},{0,17},{0,9},{0,13},{2,5}};
    int handProg, game, score, lives;
    long gameEnd;
    final float[][] balls = new float[6][3];
    volatile Bitmap page2d;
    Bitmap pageUp;
    int pageTex;
    float wl, wt, ww, wh, fov = 60;
    static final String[][] WEB = {
        {"Google", "https://www.google.com"}, {"YouTube", "https://m.youtube.com"},
        {"Wiki", "https://en.m.wikipedia.org"}, {"Maps", "https://www.openstreetmap.org"},
        {"Calc", "<input id=d style='width:90%;font-size:40px'><div id=k></div><script>for(let c of '789/456*123-0.=+C'){let b=document.createElement('button');b.textContent=c;b.style='width:22%;height:60px;font-size:30px';b.onclick=()=>{d.value=c=='C'?'':c=='='?eval(d.value):d.value+c};k.append(b)}</script>"},
        {"Paint", "<canvas id=c width=580 height=370 style='border:2px solid;touch-action:none'></canvas><script>let g=c.getContext('2d');g.lineWidth=6;g.lineCap='round';c.onpointerdown=e=>{g.beginPath();g.moveTo(e.offsetX,e.offsetY)};c.onpointermove=e=>{if(e.buttons||e.pressure){g.lineTo(e.offsetX,e.offsetY);g.stroke()}}</script>"},
        {"Music", "https://open.spotify.com"},
        {"Piano", "<div id=k></div><script>let a=new AudioContext();[262,294,330,349,392,440,494,523].forEach((f,i)=>{let b=document.createElement('button');b.textContent='CDEFGABC'[i];b.style='width:11%;height:300px';b.onpointerdown=()=>{a.resume();let o=a.createOscillator(),g=a.createGain();o.frequency.value=f;o.connect(g).connect(a.destination);g.gain.exponentialRampToValueAtTime(.001,a.currentTime+1);o.start();o.stop(a.currentTime+1)};k.append(b)})</script>"},
        {"Timer", "<h1 id=t style='font-size:90px'>0.0</h1><button style='font-size:50px' onclick='if(i){clearInterval(i);i=0}else{let s=Date.now()-n;i=setInterval(()=>{n=Date.now()-s;t.textContent=(n/1000).toFixed(1)},50)}'>Start / Stop</button><script>var i=0,n=0</script>"},
        {"Clock", "<h1 id=t style='font-size:80px'></h1><script>setInterval(()=>t.textContent=new Date().toLocaleTimeString(),200)</script>"},
        {"TicTacToe", "<h2 id=t>TicTacToe</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}let p='X';for(let i=0;i<9;i++){B('·',b=>{if(b.textContent=='·'){b.textContent=p;p=p=='X'?'O':'X'}});if(i%3==2)k.append(document.createElement('br'))}</script>"},
        {"RPS", "<h2 id=t>RPS</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}for(let x of ['Rock','Paper','Scissors'])B(x,()=>{let a=['Rock','Paper','Scissors'],c=Math.random()*3|0,d=(a.indexOf(x)-c+3)%3;t.textContent=a[c]+': '+['Draw','You win','You lose'][d]})</script>"},
        {"Dice", "<h2 id=t>Dice</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}B('Roll',()=>t.textContent=1+Math.random()*6|0)</script>"},
        {"Coin", "<h2 id=t>Coin</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}B('Flip',()=>t.textContent=Math.random()<.5?'Heads':'Tails')</script>"},
        {"Guess", "<h2 id=t>Guess</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}let n=1+Math.random()*10|0;for(let i=1;i<=10;i++)B(i,()=>t.textContent=i==n?'Correct!':i<n?'Higher':'Lower')</script>"},
        {"Math", "<h2 id=t>Math</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}let a,c,s=0;function q(){a=2+Math.random()*8|0;c=2+Math.random()*8|0;t.textContent=a+' x '+c+'  Score '+s;k.innerHTML='';for(let v of [a*c,a*c+a,a*c-c].sort(()=>Math.random()-.5))B(v,()=>{if(v==a*c)s++;q()})}q()</script>"},
        {"Counter", "<h2 id=t>Counter</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}let n=0;B('+1',()=>t.textContent=++n)</script>"},
        {"Reaction", "<h2 id=t>Reaction</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}let s=0;let b=B('Start',()=>{if(s){t.textContent=(Date.now()-s)+' ms';s=0;b.textContent='Start'}else{b.textContent='Wait';setTimeout(()=>{s=Date.now();b.textContent='NOW'},1000+Math.random()*3000)}})</script>"},
        {"Memory", "<h2 id=t>Memory</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}let v=[...'AABBCCDD'].sort(()=>Math.random()-.5),o;v.forEach(x=>B('?',b=>{if(b.textContent!='?')return;b.textContent=x;if(!o)o=b;else{let a=o;o=0;if(a.textContent!=x)setTimeout(()=>{a.textContent=b.textContent='?'},700)}}))</script>"},
        {"Colors", "<h2 id=t>Colors</h2><div id=k></div><script>function B(x,f){let b=document.createElement('button');b.textContent=x;b.style='font-size:40px;margin:6px;min-width:90px;min-height:80px';b.onclick=()=>f(b);k.append(b);return b}let c=['Red','Blue','Green'],w,s=0;function q(){w=c[Math.random()*3|0];t.textContent=c[Math.random()*3|0]+'  Score '+s;t.style.color=w}for(let x of c)B(x,()=>{if(x==w)s++;q()});q()</script>"},
    };
    volatile float[] face;
    volatile long faceAt;
    float[] faceSmooth;
    volatile float[] pose, grip;
    volatile long poseAt, cutAt;
    volatile Bitmap cut;
    Bitmap cutUp;
    int cutTex;
    final List<float[]> strokes = new ArrayList<>();
    final Random rnd = new Random();

    final Main app;
    final List<Btn> apps = new CopyOnWriteArrayList<>();
    final List<Btn> shown = new ArrayList<>();
    final Btn gear = new Btn("gear", card("⚙", null), null);
    final Btn hint = new Btn("hint", null, null);
    volatile Bitmap frame;
    volatile float[] rot;
    volatile float[][] detected;
    static class Hand {
        float[] s, goal, raw, vel = new float[42];
        long seen;
        float cb = -.07f, cr = .08f, px, py, sx, sy, lx, ly;
        boolean holding, pen;
        boolean win;
        boolean pinched, palmDone;
        Btn hover, aim;
        long hoverStart, palmStart;
        float downX;
    }
    final Hand[] both = {new Hand(), new Hand()};
    float rippleX, rippleY;
    long rippleAt, frameAt;
    volatile boolean dirty = true;
    volatile String msg = "Say \"Qux Open\"";
    String shownMsg;
    Bitmap uploaded;
    int mode = 7, page, W, H, prog, bgProg, camTex;
    float walkX, walkZ, turn, scale = 1;
    int SW, SH, fbo, fboTex;
    boolean resize, split;
    final int[] was = new int[2];
    float yaw, dx, dy, dw = 1, dh = 1;
    boolean recentre;
    final FloatBuffer buf = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder()).asFloatBuffer();
    final float[] proj = new float[16], ortho = new float[16], viewM = new float[16];

    Ui(Main a) { app = a; }

    void say(String s) { msg = s; }
    int get(String k) { return app.prefs.getInt(k, 0); }

    static Bitmap card(String label, Drawable icon) {
        Bitmap b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // frosted glass panel with its own accent colour
        int accent = Color.HSVToColor(new float[]{180 + Math.abs(label.hashCode() % 150), .75f, 1});
        int rgb = accent & 0x00FFFFFF;
        p.setShader(new LinearGradient(0, 0, 0, 256, 0xE6303A58, 0xF00B0E1A, Shader.TileMode.CLAMP));
        c.drawRoundRect(8, 8, 248, 248, 60, 60, p);
        p.setShader(new RadialGradient(128, 260, 190, 0x88000000 | rgb, rgb, Shader.TileMode.CLAMP));
        c.drawRoundRect(8, 8, 248, 248, 60, 60, p);
        p.setShader(new LinearGradient(0, 8, 0, 120, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(16, 14, 240, 120, 52, 52, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5);
        p.setShader(new LinearGradient(0, 0, 256, 256, new int[]{0xDDFFFFFF, 0x22FFFFFF, accent}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(8, 8, 248, 248, 60, 60, p);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setShadowLayer(8, 0, 4, 0xAA000000);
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

    static Bitmap pill(String text) {
        Bitmap b = Bitmap.createBitmap(768, 128, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xD0141826);
        c.drawRoundRect(2, 2, 766, 126, 62, 62, p);
        p.setColor(Color.WHITE); p.setTextSize(48); p.setTextAlign(Paint.Align.CENTER);
        c.drawText(text, 384, 81, p);
        return b;
    }

    void open(int m) {
        if (m != 0 && mode == 0) recentre = true;
        if (mode == 5 && m != 5) app.closeWeb();
        mode = m; page = 0; dirty = true;
        say(m == 0 ? "Say \"Qux Open\"" : m == 3 ? "Pick a game" : m == 4 ? "Use your index finger" : m == 5 ? "Pinch to tap, pinch and move to scroll" : m == 9 ? "Qux Horizon Store" : m == 11 ? "Pinch to draw" : m == 6 ? "VR Apps" : m == 7 ? "Qux Beta.3s · Choose how to play" : m == 1 ? "Pinch to click · pinch empty space and drag to swipe" : "Settings");
    }

    void add(Btn b, float x, float y, float w, float h) { b.x = x; b.y = y; b.w = w; b.h = h; b.born = SystemClock.uptimeMillis() + shown.size() * 25; shown.add(b); }
    Btn button(String id, String text) { return new Btn(id, card(text, null), null); }

    void rebuild() {
        dirty = false;
        for (Btn b : shown) if (b.app == null && b.tex != 0) { GLES20.glDeleteTextures(1, new int[]{b.tex}, 0); b.tex = 0; }
        shown.clear();
        for (Hand h : both) h.hover = h.aim = null;
        boolean tall = W < H;
        float low = tall ? -1.2f : -.73f;
        if (!app.prefs.getBoolean("age13", false)) {
            add(button("age", "I am 13\nor older"), -.35f, 0, .6f, .6f);
            add(button("exit", "Exit"), .35f, 0, .6f, .6f);
            return;
        }
        if (mode == 1) {
            int cols = tall ? 3 : 5, per = tall ? 12 : 10;
            List<Integer> mine = new ArrayList<>();
            for (int i = 0; i < WEB.length; i++) if (i < 10 || app.prefs.getBoolean("app" + i, false)) mine.add(i);
            int pages = (mine.size() + per - 1) / per;
            page = (page + pages) % pages;
            List<Btn> list = new ArrayList<>();
            for (int n = page * per; n < mine.size() && n < page * per + per; n++) list.add(button("web" + mine.get(n), WEB[mine.get(n)][0]));
            grid(list, cols, tall ? .45f : .55f, tall ? .7f : .3f);
            String[] id = {"prev", "close", "next", "games", "store"}, text = {"<", "Close\n" + (page + 1) + "/" + pages, ">", "Games", "Qux\nStore"};
            float gap = tall ? .27f : .45f;
            for (int i = 0; i < 5; i++) add(button(id[i], text[i]), (i - 2) * gap, low, gap * .9f, gap * .9f);
            return;
        }
        List<Btn> list = new ArrayList<>();
        if (mode == 2) {
            for (int i = 0; i < OPTS.length; i++) list.add(button("opt" + i, OPTS[i][1] + "\n" + OPTS[i][2 + get(OPTS[i][0])]));
            list.add(button("recentre", "Recenter"));
            list.add(button("menu", "Main\nMenu"));
            grid(list, tall ? 5 : 11, tall ? .29f : .4f, tall ? .7f : .25f);
        } else if (mode == 3) {
            String[] games = {"Bubble\nPop", "Dodge\nBalls", "Star\nCatch", "Quick\nTap", "Bubble\nRush"};
            for (int i = 0; i < games.length; i++) list.add(button("game" + i, games[i]));
            list.add(button("draw", "Air\nDraw"));
            grid(list, tall ? 3 : 6, .5f, tall ? .3f : 0);
        } else if (mode == 9) {
            for (int i = 10; i < WEB.length; i++) list.add(button("get" + i, WEB[i][0] + "\n" + (app.prefs.getBoolean("app" + i, false) ? "Open" : "Get")));
            grid(list, tall ? 3 : 5, .55f, tall ? .7f : .25f);
        } else if (mode == 7) {
            String[] id = {"m_hand", "m_ctrl", "m_right", "m_left"}, text = {"Hand\nTracking VR", "Controller\nVR", "Be Right\nController", "Be Left\nController"};
            for (int i = 0; i < 4; i++) list.add(button(id[i], text[i]));
            grid(list, tall ? 2 : 4, .6f, tall ? .3f : 0);
        } else if (mode == 6) {
            for (int i = 0; i < WEB.length; i++) list.add(button("web" + i, WEB[i][0]));
            grid(list, tall ? 3 : 5, .45f, tall ? .5f : .25f);
        }
        if (mode != 0) add(button("close", "Close"), 0, low, .34f, .34f);
        if (mode == 11) add(button("clear", "Clear"), .45f, low, .34f, .34f);
        if (mode == 5) {
            add(button("up", "Scroll\nUp"), -.45f, low, .34f, .34f);
            add(button("down", "Scroll\nDown"), .45f, low, .34f, .34f);
        }
    }

    void grid(List<Btn> list, int cols, float cell, float top) {
        for (int i = 0; i < list.size(); i++)
            add(list.get(i), (i % cols - (cols - 1) / 2f) * cell, top - (i / cols) * cell, cell * .88f, cell * .88f);
    }

    boolean inWin(float x, float y) { return mode == 5 && x > wl && x < wl + ww && y > wt && y < wt + wh; }

    void web(int action, float x, float y) { app.touchWeb(action, (x - wl) * 900 / ww, (y - wt) * 600 / wh); }

    boolean fingerWin;
    void touch(int action, float x, float y) {
        if (split) x %= SW / 2f;
        x *= scale; y *= scale;
        if (action == 0) { fingerWin = inWin(x, y); if (!fingerWin) tap(x, y); }
        if (fingerWin && action <= 3) web(action, x, y);
    }

    void press(Btn b) {
        if (b.id.equals("info")) return;
        app.feedback();
        if (mode == 5 && !b.id.equals("up") && !b.id.equals("down")) app.closeWeb();
        if (b.id.equals("draw")) open(11);
        else if (b.id.equals("clear")) strokes.clear();
        else if (b.id.equals("age")) { app.prefs.edit().putBoolean("age13", true).apply(); open(7); }
        else if (b.id.equals("exit")) app.runOnUiThread(app::finish);
        else if (b.id.equals("up")) app.scrollWeb(-300);
        else if (b.id.equals("down")) app.scrollWeb(300);
        else if (b.id.equals("store")) open(9);
        else if (b.id.startsWith("get")) {
            int i = Integer.parseInt(b.id.substring(3));
            if (app.prefs.getBoolean("app" + i, false)) { open(5); app.openWeb(WEB[i][1]); }
            else { app.prefs.edit().putBoolean("app" + i, true).apply(); dirty = true; }
        }
        else if (b.id.equals("menu")) open(7);
        else if (b.id.equals("m_hand")) open(1);
        else if (b.id.equals("m_ctrl")) { app.startHost(); open(0); }
        else if (b.id.equals("m_right")) app.runOnUiThread(() -> app.askPad(0));
        else if (b.id.equals("m_left")) app.runOnUiThread(() -> app.askPad(1));
        else if (b.id.equals("vr")) open(6);
        else if (b.id.startsWith("web")) { open(5); app.openWeb(WEB[Integer.parseInt(b.id.substring(3))][1]); }
        else if (b.id.equals("gear")) open(mode == 2 ? 0 : 2);
        else if (b.id.equals("close")) open(0);
        else if (b.id.equals("games")) open(3);
        else if (b.id.startsWith("game")) startGame(b.id.charAt(4) - '0');
        else if (b.id.equals("prev")) { page--; dirty = true; }
        else if (b.id.equals("next")) { page++; dirty = true; }
        else if (b.id.equals("recentre")) recentre = true;
        else if (b.id.equals("app")) {
            String pk = b.app.getPackageName(), url = null;
            String[][] sites = {{"youtube", "https://m.youtube.com"}, {"chrome", "https://www.google.com"}, {"apps.maps", "https://maps.google.com"},
                {"spotify", "https://open.spotify.com"}, {"facebook", "https://m.facebook.com"}, {"instagram", "https://www.instagram.com"},
                {"musically", "https://www.tiktok.com"}, {"trill", "https://www.tiktok.com"}};
            for (String[] site : sites) if (pk.contains(site[0])) url = site[1];
            if (url == null) app.launch(b.app);
            else { open(5); app.openWeb(url); }
        }
        else if (b.id.startsWith("opt")) {
            String[] o = OPTS[Integer.parseInt(b.id.substring(3))];
            app.prefs.edit().putInt(o[0], (get(o[0]) + 1) % (o.length - 2)).apply();
            dirty = true;
            if (o[0].equals("split") || o[0].equals("gfx")) resize = true;
            if (o[0].equals("cam")) app.runOnUiThread(app::startCamera);
            if (o[0].equals("hands") || o[0].equals("gpu")) app.runOnUiThread(app::resetHands);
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
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\nuniform int k;uniform vec2 o;varying vec3 d;" +
            "float h(vec2 q){return fract(sin(mod(dot(q,vec2(12.9,78.2)),6.283))*437.5);}" +
            "float n(vec2 q){vec2 i=floor(q),f=fract(q);f=f*f*(3.-2.*f);return mix(mix(h(i),h(i+vec2(1,0)),f.x),mix(h(i+vec2(0,1)),h(i+vec2(1,1)),f.x),f.y);}" +
            "float fb(vec2 q){return .5*n(q)+.25*n(q*2.1)+.125*n(q*4.3)+.06*n(q*8.7);}" +
            "void main(){vec3 r=normalize(d);vec3 col;" +
            "if(k==4){col=vec3(.01,.01,.05)+step(.995,h(floor(r.xy*150.)+floor(r.z*150.)));}" +
            "else{vec3 top=k==6?vec3(.02,0.,.08):k==5?vec3(.2,.1,.4):vec3(.25,.55,.95);vec3 hor=k==6?vec3(.55,.05,.5):k==5?vec3(1.,.5,.25):vec3(.75,.88,1.);" +
            "col=mix(hor,top,clamp(r.y*2.,0.,1.));if(k==5)col+=vec3(1.,.8,.4)*step(.995,dot(r,normalize(vec3(0.,.08,-1.))));" +
            "if(k==11&&r.y>0.){float w=exp(-9.*abs(r.y-.3-.25*fb(r.xz*3.)));col=vec3(.01,.02,.08)+vec3(.1,.9,.5)*w*(.5+.5*n(r.xz*14.))+step(.995,h(floor(r.xz/(r.y+.3)*90.)));}" +
            "if(k!=6&&k!=11&&r.y>0.)col=mix(col,k==5?vec3(1.,.7,.6):vec3(1.),smoothstep(.45,.8,fb(r.xz/(r.y+.15)*1.5))*.8);" +
            "if(k>=7&&k<=9){float a=atan(r.x,-r.z);float m=(k==9?.04:.08)+(k==9?.08:.25)*fb(vec2(a*3.,1.));if(r.y<m&&r.y>=0.){col=k==9?vec3(.75,.45,.25):mix(vec3(.25,.32,.45),vec3(.95),step(m*.7,r.y));}}" +
            "if(r.y<0.){vec2 p=r.xz*(1.6/-r.y),q=p+o;vec3 g;" +
            "if(k==1){float w=q.y+sin(q.x*.7)*.6;g=w<-9.?vec3(.05,.45,.65)+.08*sin(w*2.):w<-8.4?vec3(.95):vec3(.93,.82,.58)+.05*h(floor(q*8.));}" +
            "else if(k==2){vec2 a=abs(fract(q)-.5);g=vec3(.4)+.08*step(length(a),.25)-.15*step(.47,max(a.x,a.y));}" +
            "else if(k==3){g=vec3(.25,.6,.2)+.1*h(floor(q*6.))+.05*h(floor(q));}" +
            "else if(k==6){vec2 a=abs(fract(q)-.5);g=vec3(.03,0.,.08)+vec3(.1,.8,1.)*smoothstep(.44,.5,max(a.x,a.y));}" +
            "else if(k==7){g=mix(vec3(.16,.35,.12),vec3(.4,.5,.2),fb(q*.7))*(.8+.4*n(q*9.));}" +
            "else if(k==8){g=mix(vec3(.75,.82,.92),vec3(1.),fb(q));}" +
            "else if(k==9){g=mix(vec3(.75,.5,.28),vec3(.95,.75,.45),fb(q*.4+sin(q.x+q.y*.3)*.2));}" +
            "else if(k==10){float w=fb(q*1.3)+fb(q*.4);g=mix(vec3(.0,.18,.35),vec3(.1,.55,.65),w*.7)+step(.82,n(q*5.+w*3.))*.3;}" +
            "else if(k==11){g=mix(vec3(.08,.12,.2),vec3(.16,.22,.32),fb(q));}" +
            "else g=vec3(.18,.08,.12);" +
            "col=mix(g,hor,smoothstep(10.,45.,length(p)));if(k==11)col=mix(g,vec3(.01,.02,.08),smoothstep(6.,30.,length(p)));}}gl_FragColor=vec4(col,1.);}");
        handProg = shader("attribute vec3 p;uniform mat4 m;varying vec2 s;void main(){s=p.xy;gl_Position=m*vec4(p,1.);}",
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
            "uniform sampler2D x;uniform vec4 seg[24];uniform float rad[24];uniform vec4 r;uniform vec3 c;uniform vec2 skin;uniform float size,key,sty;varying vec2 s;" +
            "void main(){float d=1e5;for(int i=0;i<24;i++){vec2 a=s-seg[i].xy,b=seg[i].zw-seg[i].xy;" +
            "float e=length(a-b*clamp(dot(a,b)/max(dot(b,b),.001),0.,1.))-rad[i];float k=size*.08;" +
            "float h=clamp(.5+.5*(e-d)/k,0.,1.);d=mix(e,d,h)-k*h*(1.-h);}" +
            "vec3 p=texture2D(x,(s-r.xy)/r.zw).rgb;" +
            "vec2 q=vec2(dot(p,vec3(-.169,-.331,.5)),dot(p,vec3(.5,-.419,-.081)));" +
            "float m=1.-smoothstep(.035,.07,distance(q,skin));if(key>1.5)p=mix(c*.8,c*.25,clamp(-d/(size*.12),0.,1.));" +
            "m=max(m,1.-smoothstep(-size*.09,-size*.05,d));m=key>.5&&key<1.5?m:1.;" +
            "float al=key>1.5?(sty<.5?.6:sty<1.5?1.:sty<2.5?.12:sty<3.5?0.:sty<4.5?.95:sty<5.5?.2+.4*step(.5,fract(s.y/(size*.12))):1.):1.;" +
            "if(key>1.5&&sty>3.5&&sty<4.5)p=.5+.5*cos(6.28*(s.x+s.y)/(size*3.)+vec3(0.,2.,4.));" +
            "if(key>1.5&&sty>5.5)p=mix(vec3(1.,.15,0.),vec3(1.,.85,.1),.5+.5*sin(s.x/(size*.18))*sin(s.y/(size*.22)));" +
            "float hand=(1.-smoothstep(-1.5,1.5,d))*m*al;" +
            "float line=1.-smoothstep(size*.012,size*.03,abs(d-size*.025));" +
            "float glow=.6*exp(-max(d,0.)/(size*.12))*smoothstep(-2.,2.,d);" +
            "vec4 o=vec4(p*hand,hand);o=mix(o,vec4(mix(mix(c,c.brg,.5+.5*sin((s.x+s.y)/(size*.9))),vec3(1.),.3),1.),line);" +
            "gl_FragColor=o+vec4(c*glow,glow*.7)*(1.-o.a);}");
        cutTex = 0; cutUp = null;
        pageTex = 0; pageUp = null;
        fbo = 0;
        camTex = 0; uploaded = null; gear.tex = hint.tex = 0; shownMsg = null;
        for (Btn b : apps) b.tex = 0;
        for (Btn b : shown) b.tex = 0;
    }

    public void onSurfaceChanged(GL10 g, int w, int h) { SW = w; SH = h; resize = true; }

    void resize() {
        resize = false;
        split = get("split") == 1;
        scale = new float[]{.75f, 1, .55f}[get("gfx")];
        W = Math.max(1, (int) (SW * scale) / (split ? 2 : 1));
        H = Math.max(1, (int) (SH * scale));
        fov = W < H ? 75 : 60;
        dirty = true;
        for (Hand hand : both) hand.s = null;
        Matrix4.perspective(proj, fov, W / (float) H);
        android.opengl.Matrix.orthoM(ortho, 0, 0, W, H, 0, -1, 1);
        if (fbo != 0) {
            GLES20.glDeleteFramebuffers(1, new int[]{fbo}, 0);
            GLES20.glDeleteTextures(1, new int[]{fboTex}, 0);
        }
        int[] id = new int[1];
        GLES20.glGenTextures(1, id, 0); fboTex = id[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTex);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, W, H, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        for (int p : new int[]{GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER}) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_LINEAR);
        for (int p : new int[]{GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T}) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, p, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glGenFramebuffers(1, id, 0); fbo = id[0];
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fboTex, 0);
    }

    // draws the scene once off screen, then shows it full screen or once per eye
    public void onDrawFrame(GL10 g) {
        if (resize) resize();
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
        GLES20.glViewport(0, 0, W, H);
        scene(g);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glDisable(GLES20.GL_BLEND);
        int views = split ? 2 : 1;
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        int shift = split ? (int) (SW * new float[]{0, .025f, -.025f}[get("eyes")]) : 0;
        for (int i = 0; i < views; i++) {
            GLES20.glViewport(i * SW / views + (i == 0 ? -shift : shift), 0, SW / views, SH);
            draw(ortho, rect(0, H, W, 0), 4, GLES20.GL_TRIANGLE_FAN, 0, fboTex, 1, 1, 1, 1);
        }
        GLES20.glEnable(GLES20.GL_BLEND);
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
        boolean over = b == both[0].hover || b == both[1].hover;
        b.pop += ((over ? 1 : 0) - b.pop) * .22f;
        float bob = (float) Math.sin(SystemClock.uptimeMillis() / 900.0 + b.x * 3 + b.y * 2) * .008f;
        if (b.tex == 0) b.tex = upload(0, b.bmp);
        float size = new float[]{1.15f, 1.35f, .95f}[get("size")], dist = new float[]{2.8f, 3.5f, 2.2f}[get("dist")];
        float in01 = Math.max(0, Math.min(1, (SystemClock.uptimeMillis() - b.born) / 260f));
        float grow = (1 - (1 - in01) * (1 - in01) * (1 - in01)) * (1 + b.pop * .12f);
        float w = b.w * size / 2 * grow, h = b.h * size / 2 * grow;
        float[] verts = {-w,h,0,0,0, w,h,0,1,0, w,-h,0,1,1, -w,-h,0,0,1};
        float[] m = new float[16], mvp = new float[16];
        for (int layer = 3; layer >= 0; layer--) { // stacked layers give real thickness
            android.opengl.Matrix.setIdentityM(m, 0);
            android.opengl.Matrix.rotateM(m, 0, yaw - (float) Math.toDegrees(b.x * size / dist), 0, 1, 0);
            android.opengl.Matrix.translateM(m, 0, 0, b.y * size + bob, -dist + b.pop * .15f - layer * .015f);
            android.opengl.Matrix.multiplyMM(mvp, 0, vp, 0, m, 0);
            if (layer == 3 && b.pop > .02f) {
                float[] c = COLORS[get("color")];
                float a = b.pop * .8f, gw = w + .025f, gh = h + .025f;
                draw(mvp, new float[]{-gw,gh,0,0,0, gw,gh,0,0,0, gw,-gh,0,0,0, -gw,-gh,0,0,0}, 4, GLES20.GL_TRIANGLE_FAN, 1, 0, c[0]*a, c[1]*a, c[2]*a, a);
            }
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

    void drawHand(Hand h, float size) {
        float[] p = h.s, seg = new float[96], rad = new float[24], c = COLORS[get("color")];
        float l = 1e5f, t = 1e5f, rt = -1e5f, bt = -1e5f, pad = size * .6f;
        for (int i = 0; i < 21; i++) {
            l = Math.min(l, p[i*2]); rt = Math.max(rt, p[i*2]);
            t = Math.min(t, p[i*2+1]); bt = Math.max(bt, p[i*2+1]);
        }
        for (int i = 0; i < 24; i++) {
            int a = SEGS[i][0], b = SEGS[i][1];
            seg[i*4] = p[a*2]; seg[i*4+1] = p[a*2+1]; seg[i*4+2] = p[b*2]; seg[i*4+3] = p[b*2+1];
            rad[i] = size * (i >= 21 ? .2f : b <= 4 ? .16f : .12f);
        }
        GLES20.glUseProgram(handProg);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(handProg, "m"), 1, false, ortho, 0);
        GLES20.glUniform4fv(GLES20.glGetUniformLocation(handProg, "seg"), 24, seg, 0);
        GLES20.glUniform1fv(GLES20.glGetUniformLocation(handProg, "rad"), 24, rad, 0);
        GLES20.glUniform4f(GLES20.glGetUniformLocation(handProg, "r"), dx, dy, dw, dh);
        GLES20.glUniform3f(GLES20.glGetUniformLocation(handProg, "c"), c[0], c[1], c[2]);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(handProg, "skin"), h.cb, h.cr);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(handProg, "size"), size);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(handProg, "key"), get("bg") == 0 ? 0 : get("look") == 0 ? 2 : 1);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(handProg, "sty"), get("style"));
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, camTex);
        buf.clear(); buf.put(rect(l - pad, t - pad, rt + pad, bt + pad)); buf.position(0);
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 20, buf);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glDisableVertexAttribArray(1);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN, 0, 4);
    }

    // learns the skin colour from the palm, so the real background is cut out
    void sampleSkin(Hand h, float[] raw) {
        Bitmap f = frame;
        if (f == null) return;
        float cb = 0, cr = 0;
        for (int k : new int[]{5, 9, 13, 17}) {
            int x = Math.max(0, Math.min(f.getWidth() - 1, (int) ((raw[0] + raw[k*2]) / 2 * f.getWidth())));
            int y = Math.max(0, Math.min(f.getHeight() - 1, (int) ((raw[1] + raw[k*2+1]) / 2 * f.getHeight())));
            int px = f.getPixel(x, y);
            float r = Color.red(px) / 255f, g = Color.green(px) / 255f, b = Color.blue(px) / 255f;
            cb += (-.169f * r - .331f * g + .5f * b) / 4;
            cr += (.5f * r - .419f * g - .081f * b) / 4;
        }
        h.cb += (cb - h.cb) * .2f;
        h.cr += (cr - h.cr) * .2f;
    }

    boolean touching(Hand h) {
        Hand o = h == both[0] ? both[1] : both[0];
        return h.s != null && o.s != null && Math.hypot(h.s[18] - o.s[18], h.s[19] - o.s[19]) < dist(h.s, 0, 9) * 2.2f;
    }

    float gap(Hand h, float[] raw) {
        if (raw == null) return 0;
        if (h.s == null) return H;
        return (float) Math.hypot(dx + raw[0] * dw - h.s[0], dy + raw[1] * dh - h.s[1]);
    }

    void startGame(int g) {
        game = g; score = 0; lives = 3;
        gameEnd = SystemClock.uptimeMillis() + 30000;
        for (float[] b : balls) spawn(b);
        open(4);
    }

    void spawn(float[] b) {
        b[0] = W * (.1f + .8f * rnd.nextFloat());
        b[1] = game % 4 == 0 ? H * (1.05f + rnd.nextFloat()) : -H * (.05f + rnd.nextFloat());
        b[2] = (game % 4 == 0 ? -1 : 1) * (.2f + .25f * rnd.nextFloat()) * (game == 4 ? 2 : 1);
        if (game == 3) { b[1] = H * (.2f + .6f * rnd.nextFloat()); b[2] = 0; }
    }

    void playGame(float dt, long now) {
        if (game != 1 ? now >= gameEnd : lives <= 0) { say("Game over · Score " + score); return; }
        float rad = Math.min(W, H) * .07f;
        for (float[] b : balls) {
            if (game == 3 && b != balls[0]) continue;
            b[1] += b[2] * H * dt;
            boolean hit = false;
            for (Hand h : both) if (h.s != null && Math.hypot(h.s[16] - b[0], h.s[17] - b[1]) < rad * 1.2f) hit = true;
            if (hit) { if (game == 1) lives--; else score++; app.feedback(); spawn(b); }
            else if (game % 4 == 0 ? b[1] < -rad : game != 3 && b[1] > H + rad) { if (game == 1) score++; spawn(b); }
            if (game % 4 == 0) ring(b[0], b[1], rad, 1, rad * .12f);
            else capsule(b[0], b[1], b[0], b[1], rad, 1, game == 1 ? new float[]{1, .25f, .2f} : game == 2 ? new float[]{1, .85f, .2f} : new float[]{.3f, 1, .5f});
        }
        say(game != 1 ? "Score " + score + " · " + (gameEnd - now + 999) / 1000 + "s" : "Score " + score + " · Lives " + lives);
    }

    void scene(GL10 g) {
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
            float t = (float) Math.tan(Math.toRadians(fov / 2));
            GLES20.glUniform2f(GLES20.glGetUniformLocation(bgProg, "f"), t * W / H, t);
            GLES20.glUniformMatrix3fv(GLES20.glGetUniformLocation(bgProg, "m"), 1, false, inv, 0);
            GLES20.glUniform1i(GLES20.glGetUniformLocation(bgProg, "k"), bg);
            GLES20.glUniform2f(GLES20.glGetUniformLocation(bgProg, "o"), walkX, walkZ);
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
        float u = Math.min(W, H);
        if (mode == 5) {
            ww = Math.min(W * .95f, H * .9f); wh = ww / 1.5f; wl = (W - ww) / 2; wt = (H - wh) * .4f;
            draw(ortho, rect(wl - 8, wt - 8, wl + ww + 8, wt + wh + 8), 4, GLES20.GL_TRIANGLE_FAN, 1, 0, .08f, .1f, .16f, 1);
            Bitmap pg = page2d;
            if (pg != null) {
                pageTex = upload(pageTex, pg);
                draw(ortho, rect(wl, wt, wl + ww, wt + wh), 4, GLES20.GL_TRIANGLE_FAN, 0, pageTex, 1, 1, 1, 1);
            }
        }
        drawRect(gear, u * .03f, u * .03f, u * .14f, u * .14f);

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
        float hw = Math.min(W * .98f, H * 1.28f);
        drawRect(hint, (W - hw) / 2, H - hw / 14, hw, hw / 16);

        long now = SystemClock.uptimeMillis();
        float dt = Math.max(.001f, Math.min(.1f, (now - frameAt) / 1000f));
        frameAt = now;
        float[][] d = detected;
        float[] first = d == null || f == null ? null : d[0], second = d == null || f == null ? null : d[1];
        if (gap(both[0], first) + gap(both[1], second) > gap(both[0], second) + gap(both[1], first)) {
            float[] swap = first; first = second; second = swap;
        }
        if (mode == 4) playGame(dt, now);
        if (mode == 11) for (float[] q : strokes) capsule(q[0], q[1], q[2], q[3], H * .007f, 1, COLORS[(int) q[4]]);
        track(both[0], first, dt, now);
        track(both[1], second, dt, now);

        if (get("avatar") == 0 && get("bg") != 0) { // your head, mirrored
            float hr = Math.min(W, H) * .07f, hx = W - hr * 1.6f, hy = hr * 1.6f, look = inv[6] * hr * .4f;
            float[] skin = COLORS[get("color")], dark = {.05f, .07f, .12f};
            capsule(hx, hy, hx, hy, hr, 1, skin);
            capsule(hx - hr * .65f - look, hy - hr * .1f, hx + hr * .65f - look, hy - hr * .1f, hr * .25f, 1, dark);
        }
        if (get("copier") == 0) copier(); else grip = null;
        if (get("face") == 0) drawFace(now);
        if (app.host != null) controllers(inv, dt);
        float age = (now - rippleAt) / 350f;
        if (age < 1) ring(rippleX, rippleY, H * (.02f + .09f * age), 1, H * .007f * (1 - age));
    }

    int lineColor() {
        float[] c = COLORS[get("color")];
        return Color.rgb((int) (c[0] * 255), (int) (c[1] * 255), (int) (c[2] * 255));
    }

    void copier() {
        Hand a = both[0], b = both[1];
        boolean ha = a.s != null && a.holding, hb = b.s != null && b.holding;
        if (!ha && !hb) { grip = null; cut = null; return; }
        Hand h = ha ? a : b;
        float x = (h.s[8] + h.s[12] + h.s[20]) / 3, y = (h.s[9] + h.s[13] + h.s[21]) / 3;
        if (ha && hb && touching(a)) { x = (a.s[12] + b.s[12]) / 2; y = (a.s[13] + b.s[13]) / 2; }
        grip = new float[]{Math.max(0, Math.min(1, (x - dx) / dw)), Math.max(0, Math.min(1, (y - dy) / dh))};
        Bitmap shot = cut;
        if (shot == null || SystemClock.uptimeMillis() - cutAt > 700) return;
        if (shot != cutUp || cutTex == 0) { cutTex = upload(cutTex, shot); cutUp = shot; }
        draw(ortho, rect(dx, dy, dx + dw, dy + dh), 4, GLES20.GL_TRIANGLE_FAN, 0, cutTex, 1, 1, 1, 1);
    }

    // tracked arm from the camera when visible, otherwise an estimate
    void arm(Hand h, float[] c) {
        float[] p = h.s, q = pose, shade = {c[0] * .45f, c[1] * .45f, c[2] * .45f};
        float size = Math.max(dist(p, 0, 9), 1);
        if (q != null && SystemClock.uptimeMillis() - poseAt < 500) for (int k = 0; k < 18; k += 9) {
            float wx = dx + q[k+6] * dw, wy = dy + q[k+7] * dh;
            if (q[k+5] > .5f && Math.hypot(wx - p[0], wy - p[1]) < size * 2) {
                float ex = dx + q[k+3] * dw, ey = dy + q[k+4] * dh;
                capsule(dx + q[k] * dw, dy + q[k+1] * dh, ex, ey, size * .36f, 1, shade);
                capsule(ex, ey, p[0], p[1], size * .28f, 1, shade);
                return;
            }
        }
        float ex = p[0] + (p[0] - p[18]) * 1.4f, ey = p[1] + Math.abs(p[1] - p[19]) + size;
        capsule(ex, ey, p[0], p[1], size * .28f, 1, shade);
        capsule(h == both[0] ? 0 : W, H * 1.2f, ex, ey, size * .35f, 1, shade);
    }

    // tongue guess: an open mouth with pink inside
    void tongue(float[] q) {
        Bitmap f = frame;
        float wide = (float) Math.hypot((q[30] - q[24]) * dw, (q[31] - q[25]) * dh);
        float open = (q[55] - q[53]) * dh;
        if (f == null || open < wide * .25f) return;
        int pink = 0;
        for (int i = 0; i < 9; i++) {
            float x = q[52] + (i % 3 - 1) * (q[30] - q[24]) * .12f, y = q[53] + (q[55] - q[53]) * (.5f + i / 3 * .15f);
            int px = f.getPixel(Math.max(0, Math.min(f.getWidth() - 1, (int) (x * f.getWidth()))), Math.max(0, Math.min(f.getHeight() - 1, (int) (y * f.getHeight()))));
            if (Color.red(px) > 80 && Color.red(px) > Color.green(px) * 1.3f && Color.red(px) > Color.blue(px) * 1.1f) pink++;
        }
        if (pink < 5) return;
        float x = dx + q[52] * dw, y = dy + q[53] * dh;
        capsule(x, y + open * .5f, x, y + open * .85f, wide * .18f, 1, new float[]{1, .45f, .55f});
    }

    void drawFace(long now) {
        float[] f = face;
        if (f == null || now - faceAt > 500) { faceSmooth = null; return; }
        if (faceSmooth == null) faceSmooth = f.clone();
        float[] q = faceSmooth, c = COLORS[get("color")];
        for (int i = 0; i < q.length; i++) q[i] += (f[i] - q[i]) * .45f;
        int[][] loops = {{0, 6}, {6, 6}, {12, 12}};
        for (int[] loop : loops) for (int i = 0; i < loop[1]; i++) {
            int a = loop[0] + i, b = loop[0] + (i + 1) % loop[1];
            capsule(dx + q[a*2] * dw, dy + q[a*2+1] * dh, dx + q[b*2] * dw, dy + q[b*2+1] * dh, H * .004f, 1, c);
        }
        tongue(q);
        for (int i = 24; i < 26; i++) capsule(dx + q[i*2] * dw, dy + q[i*2+1] * dh, dx + q[i*2] * dw, dy + q[i*2+1] * dh, H * .009f, 1, c);
    }

    void controllers(float[] inv, float dt) {
        Net.Host n = app.host;
        float fx = -inv[6], fz = -inv[8], len = Math.max(.01f, (float) Math.hypot(fx, fz));
        fx /= len; fz /= len;
        for (int i = 0; i < 2; i++) {
            float x = n.on(i) ? n.pad[i][0] : 0, y = n.on(i) ? n.pad[i][1] : 0;
            int held = n.on(i) ? (int) n.pad[i][2] : 0, down = held & ~was[i];
            was[i] = held;
            // either stick walks, relative to where you look
            walkX += (-fx * y - fz * x) * 2.5f * dt;
            walkZ += (-fz * y + fx * x) * 2.5f * dt;
            if (i == 0) {
                if ((down & 1) != 0) { if (inWin(W / 2f, H / 2f)) { web(0, W / 2f, H / 2f); web(1, W / 2f, H / 2f); } else tap(W / 2f, H / 2f); }
                if ((down & 2) != 0) open(mode == 0 ? 1 : 0);
            } else {
                if ((down & 1) != 0) recentre = true;
                if ((down & 2) != 0) app.prefs.edit().putInt("bg", (get("bg") + 1) % (OPTS[0].length - 2)).apply();
            }
        }
        ring(W / 2f, H / 2f, H * .015f, 1, H * .003f);
        if (mode == 0) say("Code " + n.code + " · Right: " + (n.on(0) ? "OK" : "waiting") + " · Left: " + (n.on(1) ? "OK" : "waiting"));
    }

    void ring(float x, float y, float rad, float part, float dot) {
        float[] c = COLORS[get("color")];
        for (int i = 0; i < 24 * part; i++) {
            float px = x + rad * (float) Math.sin(i * Math.PI / 12), py = y - rad * (float) Math.cos(i * Math.PI / 12);
            capsule(px, py, px, py, dot, 1, c);
        }
    }

    static float dist(float[] p, int a, int b) { return (float) Math.hypot(p[a*2] - p[b*2], p[a*2+1] - p[b*2+1]); }

    static float alpha(float cutoff, float dt) { return 1 / (1 + 1 / (6.283f * cutoff * dt)); }

    void track(Hand h, float[] raw, float dt, long now) {
        if (raw != null && raw != h.raw) { // a new camera result
            float[] t = new float[42];
            for (int i = 0; i < 42; i++) t[i] = i % 2 == 0 ? dx + raw[i] * dw : dy + raw[i] * dh;
            float step = Math.max(.016f, Math.min(.2f, (now - h.seen) / 1000f));
            if (h.s == null) { h.s = t.clone(); h.vel = new float[42]; }
            else for (int i = 0; i < 42; i++) h.vel[i] += ((t[i] - h.goal[i]) / step / H - h.vel[i]) * .7f;
            h.goal = t; h.raw = raw; h.seen = now;
            sampleSkin(h, raw);
        }
        // hold through short dropouts so the hand does not blink
        if (h.s == null || now - h.seen > (touching(h) ? 2500 : 500)) { h.holding = h.pen = false; if (h.win && h.pinched) web(3, h.px, h.py); h.win = false; h.s = null; h.hover = h.aim = null; h.pinched = h.palmDone = false; h.palmStart = 0; return; }
        float speed = 0;
        for (int i = 0; i < 42; i++) speed += Math.abs(h.vel[i]) / 42;
        float ahead = Math.min((now - h.seen) / 1000f, .08f) * Math.min(1, speed * 3);
        float follow = 1 - (float) Math.exp(-dt * (new float[]{35, 20, 60}[get("smooth")] + 40 * speed));
        for (int i = 0; i < 42; i++) h.s[i] += (h.goal[i] + h.vel[i] * H * ahead - h.s[i]) * follow; // glide every screen frame
        float[] p = h.s, c = COLORS[get("color")];
        if (get("avatar") == 0 && get("bg") != 0) arm(h, c);
        drawHand(h, Math.max(dist(p, 0, 9), 1));
        float span = Math.max(dist(p, 0, 9), 1), nip = dist(p, 4, 8) / span;
        int curled = 0;
        for (int tip = 8; tip <= 20; tip += 4) { float reach = dist(p, 0, tip) / span; if (reach > .8f && reach < 1.65f) curled++; }
        h.holding = curled >= 3;
        if (mode == 11) {
            float mx = (p[8] + p[16]) / 2, my = (p[9] + p[17]) / 2;
            boolean down = h.pen ? nip < .5f : nip < .34f && hit(mx, my) == null;
            if (down) {
                if (h.pen && Math.hypot(mx - h.lx, my - h.ly) > H * .008f) {
                    strokes.add(new float[]{h.lx, h.ly, mx, my, get("color")});
                    if (strokes.size() > 600) strokes.remove(0);
                }
                if (!h.pen || Math.hypot(mx - h.lx, my - h.ly) > H * .008f) { h.lx = mx; h.ly = my; }
                h.pen = true; h.hover = h.aim = null; h.pinched = true;
                capsule(mx, my, mx, my, H * .012f, 1, c);
                return;
            }
            h.pen = false;
        }
        if (get("style") == 3 && get("bg") != 0) for (int[] bone : BONES) capsule(p[bone[0]*2], p[bone[0]*2+1], p[bone[1]*2], p[bone[1]*2+1], H * .004f, 1, c);
        for (int tip = 4; tip <= 20; tip += 4) capsule(p[tip*2], p[tip*2+1], p[tip*2], p[tip*2+1], H * .007f, 1, c);

        float size = Math.max(dist(p, 0, 9), 1), ratio = dist(p, 4, 8) / size, x = p[16], y = p[17];
        boolean palm = ratio > .8f;
        for (int tip = 8; tip <= 20; tip += 4) palm &= dist(p, 0, tip) > dist(p, 0, tip - 2) * 1.2f;
        if (get("palm") == 0 && palm && Math.abs(h.vel[18]) + Math.abs(h.vel[19]) < .5f) {
            if (h.palmStart == 0) h.palmStart = now;
            float part = (now - h.palmStart) / 1000f;
            if (!h.palmDone) ring(p[18], p[19], size * .5f, Math.min(1, part), H * .007f);
            if (part >= 1 && !h.palmDone) { h.palmDone = true; app.feedback(); open(mode == 0 ? 1 : 0); }
        } else { h.palmStart = 0; if (!palm) h.palmDone = false; }

        boolean point = get("click") == 0;
        if (point) {
            boolean pointing = dist(p, 0, 8) > dist(p, 0, 6) * 1.15f;
            if (!pointing || palm) { h.hover = h.aim = null; h.hoverStart = now; return; }
            float cx = x + (x - p[10]) * 1.3f, cy = y + (y - p[11]) * 1.3f;
            capsule(x, y, cx, cy, H * .004f, 1, c);
            x = cx; y = cy;
        }
        Btn on = palm ? null : hit(x, y);
        if (on != h.hover) { h.hover = on; h.hoverStart = now; }
        if (ratio > .55f) h.aim = on;
        capsule(x, y, x, y, H * (h.pinched ? .012f : .018f), 1, c);
        if (point) {
            boolean page2 = on == null && inWin(x, y);
            if (on != null || page2) {
                if (page2 && Math.hypot(x - h.sx, y - h.sy) > H * .04f) { h.sx = x; h.sy = y; h.hoverStart = now; }
                float part = (now - h.hoverStart) / 900f;
                if (part > 0) ring(x, y, H * .04f, Math.min(1, part), H * .006f);
                if (part >= 1) {
                    h.hoverStart = now + 100000;
                    if (on != null) click(on, x, y, now);
                    else { web(0, x, y); web(1, x, y); app.feedback(); }
                }
            }
        } else if (!h.pinched && ratio < .34f) {
            h.pinched = true; h.downX = x;
            if (h.aim != null) click(h.aim, x, y, now);
            else if (inWin(x, y)) { h.win = true; h.px = h.sx = x; h.py = h.sy = y; web(0, x, y); }
        } else if (h.pinched && ratio > .5f) { h.pinched = false; if (h.win) web(1, h.px, h.py); h.win = false; }
        else if (h.pinched && h.win) {
            if (Math.hypot(x - h.sx, y - h.sy) > H * .03f) { h.px = x; h.py = y; web(2, x, y); }
        }
        else if (h.pinched && h.aim == null && mode == 1 && Math.abs(x - h.downX) > H * .2f) {
            page += x < h.downX ? 1 : -1; h.downX = x; dirty = true; app.feedback();
        } else if (!h.pinched && get("click") == 2 && h.hover != null) {
            float part = (now - h.hoverStart) / 1200f;
            if (part > 0) ring(x, y, H * .04f, Math.min(1, part), H * .005f);
            if (part >= 1) { h.hoverStart = now + 100000; click(h.hover, x, y, now); }
        }
    }

    void click(Btn b, float x, float y, long now) {
        rippleX = x; rippleY = y; rippleAt = now;
        press(b);
    }
}
