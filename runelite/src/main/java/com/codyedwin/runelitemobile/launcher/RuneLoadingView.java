package com.codyedwin.runelitemobile.launcher;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.core.content.ContextCompat;

import com.codyedwin.runelitemobile.R;

/**
 * Animated RuneLite Mobile loading screen: the purple R logo pulsing with a glow, a rotating
 * gold/purple rune ring around it, a status line and a thin progress bar. One lightweight custom
 * View drawn with Canvas (no extra dependencies); it consumes touches while visible.
 */
public class RuneLoadingView extends View {
    private static final String[] RUNES = {"ᚱ", "ᚢ", "ᚾ", "ᛖ", "ᛚ", "ᛁ", "ᛏ", "ᛖ", "ᛗ", "ᛟ", "ᛒ", "ᛁ"};
    private final Drawable logo;
    private final Paint bg = new Paint();
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rune = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint log = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dbg = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Small muted updater debug line (see UpdaterStatus); empty = hidden. */
    private volatile String debug = "";
    private static final int LOG_LINES = 5;
    private final java.util.ArrayDeque<String> logLines = new java.util.ArrayDeque<>();
    private static final java.util.regex.Pattern LOGBACK = java.util.regex.Pattern.compile(
            "^\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d(?:[.,]\\d+)? ?\\S* \\[[^\\]]*\\] (\\w+)\\s+\\S+ - (.*)$");
    private final Paint barBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final android.graphics.Path clip = new android.graphics.Path();
    private final long start = SystemClock.uptimeMillis();
    private final float density;
    private volatile String status = "";
    private volatile float progress = -1f; // <0: indeterminate
    private float shownProgress;
    private int lastW, lastH;

    private static final int P_GEM = 0;
    private static final int P_CRAB = 1;
    private static final int P_DART = 2;
    private static final int P_CAPE = 3;
    private static final int[] GEM_COLORS = {0xFF6FA8FF, 0xFF6FE3A0, 0xFFFF7A9A, 0xFFC9A6FF, 0xFFFFD23F};

    private final java.util.ArrayList<Particle> particles = new java.util.ArrayList<>();
    private final java.util.Random rng = new java.util.Random();
    private final Paint flame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private long nextSpawnAt;
    private long lastFrameAt;

    private final class Particle {
        float x, y, vx, vy, size, rot, spin, life, max;
        int type, color;

        boolean update(float dt) {
            x += vx * dt;
            y += vy * dt;
            vy -= 6 * dt;
            rot += spin * dt;
            life += dt;
            return life < max;
        }

        void draw(Canvas c, Paint p) {
            float progress = Math.min(1f, life / max);
            int alpha = Math.round(255 * (1f - progress));
            if (alpha <= 0) return;
            c.save();
            c.translate(x, y);
            c.rotate((float) Math.toDegrees(rot));
            p.setAlpha(alpha);
            float s = size;
            switch (type) {
                case P_GEM: {
                    android.graphics.Path gem = new android.graphics.Path();
                    gem.moveTo(0, -s);
                    gem.lineTo(s * 0.75f, 0);
                    gem.lineTo(0, s);
                    gem.lineTo(-s * 0.75f, 0);
                    gem.close();
                    p.setColor(color);
                    c.drawPath(gem, p);
                    p.setColor(0xFFFFFFFF);
                    c.drawCircle(-s / 4, -s / 2, Math.max(1.5f, s / 5), p);
                    break;
                }
                case P_CRAB: {
                    p.setColor(0xFFFF5A4A);
                    c.drawOval(-s / 2, -s / 3, s / 2, s / 3, p);
                    c.drawOval(-s, -s / 4, -s / 2, s / 4, p);
                    c.drawOval(s / 2, -s / 4, s, s / 4, p);
                    p.setColor(0xFFFFFFFF);
                    c.drawOval(-s / 4, -s / 3, 0, 0, p);
                    c.drawOval(s / 8, -s / 3, s / 3, 0, p);
                    p.setColor(0xFF000000);
                    c.drawCircle(-s / 8, -s / 4, 1.5f, p);
                    c.drawCircle(s / 4, -s / 4, 1.5f, p);
                    break;
                }
                case P_DART: {
                    p.setColor(0xFFD8D8E0);
                    c.drawRect(-s, -1.5f, s, 1.5f, p);
                    p.setColor(0xFFB57CFF);
                    android.graphics.Path tip = new android.graphics.Path();
                    tip.moveTo(s, -s / 3);
                    tip.lineTo(s + s / 2, 0);
                    tip.lineTo(s, s / 3);
                    tip.close();
                    c.drawPath(tip, p);
                    p.setColor(0xFFFF8A70);
                    c.drawRect(-s - s / 3, -s / 3, -s, s / 3, p);
                    break;
                }
                default: {
                    p.setColor(0xFFFF5A2A);
                    android.graphics.Path cape = new android.graphics.Path();
                    cape.moveTo(-s / 2, -s / 2);
                    cape.lineTo(s / 2, -s / 2);
                    cape.lineTo(s / 3, s / 2);
                    cape.lineTo(0, s / 3);
                    cape.lineTo(-s / 3, s / 2);
                    cape.close();
                    c.drawPath(cape, p);
                    p.setColor(0xFFFFD23F);
                    p.setStyle(Paint.Style.STROKE);
                    c.drawPath(cape, p);
                    p.setStyle(Paint.Style.FILL);
                    break;
                }
            }
            c.restore();
        }
    }

    public RuneLoadingView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        logo = ContextCompat.getDrawable(ctx, R.drawable.runelite_splash_violet);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeCap(Paint.Cap.ROUND);
        ring2.setStyle(Paint.Style.STROKE);
        ring2.setStrokeCap(Paint.Cap.ROUND);
        rune.setColor(0xFFE8C15A);
        rune.setTextAlign(Paint.Align.CENTER);
        text.setColor(0xFFE6DDF5);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setTextSize(15 * density);
        barBg.setColor(0x33FFFFFF);
        log.setTextAlign(Paint.Align.CENTER);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(11 * density);
        dbg.setTextAlign(Paint.Align.CENTER);
        dbg.setTypeface(Typeface.MONOSPACE);
        dbg.setTextSize(10 * density);
        dbg.setColor(0xFF9C8CBF);
        setClickable(true);
        setFocusable(true);
    }

    public void setStatus(String s, float p) {
        s = s == null ? "" : s;
        if (!s.equals(status) && !s.isEmpty()) addLog("» " + s);
        status = s;
        progress = p;
        postInvalidateOnAnimation();
    }

    /** Updater debug line under the progress bar (any thread; drawn on the next frame). */
    public void setDebug(String s) {
        debug = s == null ? "" : s;
        postInvalidateOnAnimation();
    }

    /** Feed raw JVM/launcher output (may hold several lines); shown live under the progress bar. */
    public void addLog(String chunk) {
        if (chunk == null) return;
        boolean added = false;
        for (String raw : chunk.split("\r?\n")) {
            String line = clean(raw);
            if (line == null) continue;
            synchronized (logLines) {
                logLines.addLast(line);
                while (logLines.size() > LOG_LINES) logLines.removeFirst();
            }
            added = true;
        }
        if (added) postInvalidateOnAnimation();
    }

    static String clean(String raw) {
        String s = raw.replace('\t', ' ').trim();
        if (s.isEmpty() || s.startsWith("at ") || s.startsWith("... ") || s.startsWith("Caused by") && s.length() > 200) return null;
        java.util.regex.Matcher m = LOGBACK.matcher(s);
        if (m.matches()) {
            String level = m.group(1), msg = m.group(2).trim();
            s = ("WARN".equals(level) || "ERROR".equals(level)) ? level + ": " + msg : msg;
        }
        s = PATH.matcher(s).replaceAll("$1"); // /storage/.../sideloaded-plugins/foo.jar -> foo.jar
        return s.isEmpty() ? null : s;
    }

    private static final java.util.regex.Pattern PATH = java.util.regex.Pattern.compile("(?:/[^\\s/:]+)+/([^\\s/:]+)");

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w != lastW || h != lastH) {
            lastW = w;
            lastH = h;
            bg.setShader(new RadialGradient(w / 2f, h * 0.33f, Math.max(w, h) * 0.75f,
                    0xFF2A0F45, 0xFF050208, Shader.TileMode.CLAMP));
        }
        c.drawRect(0, 0, w, h, bg);
        float t = (SystemClock.uptimeMillis() - start) / 1000f;
        float cx = w / 2f, cy = h * 0.33f;
        float base = Math.min(w, h) * 0.155f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(t * 2.6f);

        // Glow behind the logo.
        float gr = base * (1.55f + 0.2f * pulse);
        glow.setShader(new RadialGradient(cx, cy, gr, Color.argb((int) (120 + 90 * pulse), 170, 70, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, gr, glow);

        // Logo with a gentle scale pulse.
        float s = base * (1.42f + 0.05f * pulse);
        if (logo != null) {
            logo.setBounds((int) (cx - s), (int) (cy - s), (int) (cx + s), (int) (cy + s));
            logo.draw(c);
        }

        // Violet flame tongues over the logo's flame side.
        float fx0 = cx - s * 0.02f, fx1 = cx + s * 0.98f;
        float fy = cy + s * 0.86f;
        for (int i = 0; i < 9; i++) {
            float phase = t * 2.4f + i * 0.9f;
            float x = fx0 + (fx1 - fx0) * (i + 0.5f) / 9f;
            float height = s * (0.45f + 0.22f * (float) Math.sin(phase)) + (i % 3) * s * 0.04f;
            android.graphics.Path p = new android.graphics.Path();
            p.moveTo(x, fy);
            p.cubicTo(x - s * 0.08f, fy - height * 0.4f,
                    x + (float) Math.sin(phase) * s * 0.08f, fy - height * 0.8f,
                    x + (float) Math.sin(phase * 0.7f) * s * 0.05f, fy - height);
            p.cubicTo(x + s * 0.08f, fy - height * 0.5f,
                    x + s * 0.05f, fy - height * 0.2f, x, fy);
            p.close();
            flame.setShader(new LinearGradient(x, fy, x, fy - height, 0xCCD8A0FF, 0x005C18BE,
                    Shader.TileMode.CLAMP));
            c.drawPath(p, flame);
        }
        for (int i = 0; i < 14; i++) {
            float phase = t * 1.7f + i * 0.77f;
            float life = phase % 1f;
            float x = fx0 + (i * 37) % (int) Math.max(1, (fx1 - fx0)) + (float) Math.sin(phase) * 5 * density;
            float y = fy - life * s * 0.75f;
            flame.setShader(null);
            flame.setColor(Color.argb((int) (150 * (1f - life)), 200, 140, 255));
            c.drawCircle(x, y, (1.5f + (i % 3)) * density, flame);
        }

        // Items thrown out of the flames.
        long now = SystemClock.uptimeMillis();
        float dt = lastFrameAt == 0 ? 0.033f : Math.min(0.05f, (now - lastFrameAt) / 1000f);
        lastFrameAt = now;
        if (now >= nextSpawnAt && particles.size() < 24) {
            nextSpawnAt = now + 110 + rng.nextInt(120);
            Particle p = new Particle();
            p.type = rng.nextInt(4);
            p.x = cx + s * (-0.05f + rng.nextFloat() * 0.95f);
            p.y = cy + s * (0.45f + rng.nextFloat() * 0.45f);
            p.vx = (-10 + rng.nextFloat() * 20) * density;
            p.vy = (-30 - rng.nextFloat() * 35) * density;
            p.size = (7 + rng.nextFloat() * 6) * density;
            p.rot = rng.nextFloat() * 6.283f;
            p.spin = (rng.nextFloat() - 0.5f) * 3f;
            p.max = 1.1f + rng.nextFloat() * 0.9f;
            p.color = GEM_COLORS[rng.nextInt(GEM_COLORS.length)];
            particles.add(p);
        }
        for (int i = particles.size() - 1; i >= 0; i--) {
            if (!particles.get(i).update(dt)) particles.remove(i);
        }
        for (Particle p : particles) {
            p.draw(c, particlePaint);
        }

        // Status line + progress bar.
        float ty = cy + s + base * 0.32f;
        c.drawText(status, cx, ty, text);
        float bw = Math.min(w * 0.42f, 360 * density), bh = 3 * density, by = ty + 14 * density;
        float bx = cx - bw / 2f;
        c.drawRoundRect(bx, by, bx + bw, by + bh, bh, bh, barBg);
        float p = progress;
        if (p >= 0) {
            shownProgress += (Math.min(1f, p) - shownProgress) * 0.12f;
            bar.setShader(new LinearGradient(bx, 0, bx + bw, 0, 0xFFB57CFF, 0xFFFF7AD9, Shader.TileMode.CLAMP));
            c.drawRoundRect(bx, by, bx + bw * shownProgress, by + bh, bh, bh, bar);
        } else {
            float seg = bw * 0.25f, pos = ((t * 0.7f) % 1f) * (bw + seg) - seg;
            float l = Math.max(bx, bx + pos), r = Math.min(bx + bw, bx + pos + seg);
            bar.setShader(new LinearGradient(l, 0, r, 0, 0xFFB57CFF, 0xFFFF7AD9, Shader.TileMode.CLAMP));
            if (r > l) c.drawRoundRect(l, by, r, by + bh, bh, bh, bar);
        }
        // Live RuneLite / launcher log: newest line bright at the bottom, older ones fading out above it.
        String[] lines;
        synchronized (logLines) {
            lines = logLines.toArray(new String[0]);
        }
        float lh = log.getTextSize() * 1.35f;
        float maxW = w * 0.86f;
        float ly = by + bh + 12 * density + log.getTextSize();
        String d = debug;
        if (!d.isEmpty()) {
            float dh = dbg.getTextSize() * 1.3f;
            float dy = by + bh + 10 * density + dbg.getTextSize();
            float dw = w * 0.86f;
            int n1 = dbg.breakText(d, true, dw, null);
            if (n1 >= d.length()) {
                c.drawText(d, cx, dy, dbg);
                ly += dh + 6 * density;
            } else {
                int cut = d.lastIndexOf(' ', n1);
                if (cut <= n1 / 2) cut = n1;
                String l1 = d.substring(0, cut).trim(), l2 = d.substring(cut).trim();
                if (dbg.measureText(l2) > dw) {
                    int n2 = dbg.breakText(l2, true, dw - dbg.measureText("…"), null);
                    l2 = l2.substring(0, Math.max(0, n2)) + "…";
                }
                c.drawText(l1, cx, dy, dbg);
                c.drawText(l2, cx, dy + dh, dbg);
                ly += 2 * dh + 6 * density;
            }
        }
        // Keep the newest lines on screen when the updater line pushed the log down.
        int fit = Math.max(1, (int) ((h - 6 * density - ly) / lh) + 1);
        if (lines.length > fit) lines = java.util.Arrays.copyOfRange(lines, lines.length - fit, lines.length);
        for (int i = 0; i < lines.length; i++) {
            boolean newest = i == lines.length - 1;
            int age = lines.length - 1 - i;
            log.setColor(newest ? 0xFFF3E9FF : 0xFFB9A7D6);
            log.setAlpha(newest ? 255 : Math.max(50, 170 - age * 30));
            String l = lines[i];
            if (log.measureText(l) > maxW) {
                int n = log.breakText(l, true, maxW - log.measureText("…"), null);
                l = l.substring(0, Math.max(0, n)) + "…";
            }
            c.drawText(l, cx, ly + i * lh, log);
        }
        if (getVisibility() == VISIBLE && getAlpha() > 0f) postInvalidateOnAnimation();
    }

    /** Adds a full-screen loading view on top of the activity's content. */
    public static RuneLoadingView attach(Activity activity, String status, float progress) {
        RuneLoadingView v = new RuneLoadingView(activity);
        v.setStatus(status, progress);
        ((ViewGroup) activity.findViewById(android.R.id.content)).addView(v,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        v.setElevation(1000f);
        return v;
    }

    /** Fades out and removes the view. Safe from any thread. */
    public void dismiss() {
        post(() -> animate().alpha(0f).setDuration(450).withEndAction(() -> {
            setVisibility(GONE);
            ViewGroup p = (ViewGroup) getParent();
            if (p != null) p.removeView(this);
        }).start());
    }
}
