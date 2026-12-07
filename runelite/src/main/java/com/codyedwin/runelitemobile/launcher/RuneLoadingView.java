package com.codyedwin.runelitemobile.launcher;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.core.content.ContextCompat;

import com.codyedwin.runelitemobile.R;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interactive medieval loading screen: a stone hall with torches, a banner carrying the flaming
 * RuneLite logo, an anvil/sword being forged by a swinging hammer, floating runes to tap, sparks
 * and embers, plus the status/progress/log area on a stone plaque.
 */
public class RuneLoadingView extends View {
    private static final Pattern LOGBACK = Pattern.compile(
            "^\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d(?:[.,]\\d+)? ?\\S* \\[[^\\]]*\\] (\\w+)\\s+\\S+ - (.*)$");
    private static final Pattern PATH = Pattern.compile("(?:/[^\\s/:]+)+/([^\\s/:]+)");
    private static final int LOG_LINES = 4;
    private static final int GEM = 0, CHIP = 1, EMBER = 2;

    private final Drawable logo;
    private final Paint bg = new Paint();
    private final Paint brick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stone = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stoneLight = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gold = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint banner = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint flame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint metal = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint log = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dbg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hammer = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path path = new Path();
    private final RectF oval = new RectF();
    private final Random rng = new Random();
    private final ArrayList<Particle> particles = new ArrayList<>();
    private final ArrayList<Rune> runes = new ArrayList<>();
    private final ArrayDeque<String> logLines = new ArrayDeque<>();

    private final float density;
    private final long start = SystemClock.uptimeMillis();
    private volatile String status = "";
    private volatile float progress = -1f;
    private volatile String debug = "";
    private float shownProgress;
    private long lastFrameAt;
    private long lastStrikeAt;
    private float hammerSwing;   // 1..0 animation
    private float shake;
    private float heat = 0.35f;  // forge glow, raised by tapping
    private int strikes;
    private int runesStruck;
    private int lastW, lastH;
    private float anvilX, anvilY, anvilHalf;

    public RuneLoadingView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        logo = ContextCompat.getDrawable(ctx, R.drawable.runelite_splash_violet);

        brick.setStyle(Paint.Style.STROKE);
        brick.setStrokeWidth(1.2f * density);
        brick.setColor(0x22A57CFF);
        stone.setColor(0xFF2A2430);
        stoneLight.setColor(0xFF3B3344);
        gold.setColor(0xFFE8C15A);
        gold.setStyle(Paint.Style.STROKE);
        gold.setStrokeWidth(2.2f * density);
        banner.setColor(0xFF2A0B22);
        metal.setColor(0xFF4A4A58);
        metal.setStyle(Paint.Style.FILL);
        hot.setColor(0xFFFF8A3C);
        hammer.setColor(0xFF6B5A46);
        hammer.setStrokeWidth(4 * density);
        hammer.setStrokeCap(Paint.Cap.ROUND);
        flame.setStyle(Paint.Style.FILL);

        text.setColor(0xFFF0D79A);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        text.setTextSize(17 * density);
        hint.setColor(0xCCB9A7D6);
        hint.setTextAlign(Paint.Align.CENTER);
        hint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        hint.setTextSize(12 * density);
        log.setTextAlign(Paint.Align.CENTER);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(10.5f * density);
        dbg.setTextAlign(Paint.Align.CENTER);
        dbg.setTypeface(Typeface.MONOSPACE);
        dbg.setTextSize(10 * density);
        dbg.setColor(0xFF9C8CBF);
        barBg.setColor(0x66120C18);

        for (int i = 0; i < 3; i++) {
            Rune r = new Rune();
            r.color = new int[]{0xFF6FA8FF, 0xFF6FE3A0, 0xFFFF7A9A}[i];
            runes.add(r);
        }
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

    public void setDebug(String s) {
        debug = s == null ? "" : s;
        postInvalidateOnAnimation();
    }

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
        Matcher m = LOGBACK.matcher(s);
        if (m.matches()) {
            String level = m.group(1), msg = m.group(2).trim();
            s = ("WARN".equals(level) || "ERROR".equals(level)) ? level + ": " + msg : msg;
        }
        s = PATH.matcher(s).replaceAll("$1");
        return s.isEmpty() ? null : s;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            float x = e.getX(), y = e.getY();
            spawnSparks(x, y, action == MotionEvent.ACTION_DOWN ? 10 : 3);
            if (action == MotionEvent.ACTION_DOWN) {
                float dx = x - anvilX, dy = y - anvilY;
                if (Math.abs(dx) < anvilHalf * 1.6f && Math.abs(dy) < anvilHalf * 1.6f) {
                    strikeAnvil();
                }
                for (Rune r : runes) {
                    if (!r.burst && Math.hypot(x - r.x, y - r.y) < 26 * density) {
                        r.burst = true;
                        r.respawnAt = SystemClock.uptimeMillis() + 1400;
                        runesStruck++;
                        heat = Math.min(1f, heat + 0.18f);
                        spawnSparks(r.x, r.y, 18);
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    }
                }
            }
            return true;
        }
        return true;
    }

    private void strikeAnvil() {
        long now = SystemClock.uptimeMillis();
        if (now - lastStrikeAt < 150) return;
        lastStrikeAt = now;
        hammerSwing = 1f;
        shake = 7 * density;
        heat = Math.min(1f, heat + 0.22f);
        ++strikes;
        spawnSparks(anvilX, anvilY - 14 * density, 26);
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void spawnSparks(float x, float y, int count) {
        for (int i = 0; i < count && particles.size() < 140; i++) {
            Particle p = new Particle();
            double a = rng.nextDouble() * Math.PI * 2;
            double speed = (30 + rng.nextDouble() * 130) * density;
            p.x = x;
            p.y = y;
            p.vx = (float) (Math.cos(a) * speed);
            p.vy = (float) (Math.sin(a) * speed) - 30 * density;
            p.max = 0.45f + rng.nextFloat() * 0.65f;
            p.size = (1.2f + rng.nextFloat() * 2.2f) * density;
            p.type = rng.nextInt(10) < 7 ? EMBER : CHIP;
            p.color = p.type == CHIP ? 0xFF4A4A58 : (rng.nextBoolean() ? 0xFFFFC15A : 0xFFC98CFF);
            particles.add(p);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w != lastW || h != lastH) {
            lastW = w;
            lastH = h;
            bg.setShader(new RadialGradient(w / 2f, h * 0.42f, Math.max(w, h) * 0.8f,
                    0xFF241030, 0xFF060309, Shader.TileMode.CLAMP));
        }
        c.drawRect(0, 0, w, h, bg);
        float t = (SystemClock.uptimeMillis() - start) / 1000f;
        long now = SystemClock.uptimeMillis();
        float dt = lastFrameAt == 0 ? 0.033f : Math.min(0.05f, (now - lastFrameAt) / 1000f);
        lastFrameAt = now;

        heat = Math.max(0.2f, heat - dt * 0.05f);
        hammerSwing = Math.max(0f, hammerSwing - dt * 4.5f);
        shake = Math.max(0f, shake - dt * 32f);
        if (hammerSwing <= 0f) hammerSwing = 0f;

        // Screen shake on hammer hits.
        c.save();
        if (shake > 0.2f) {
            c.translate((rng.nextFloat() - 0.5f) * shake, (rng.nextFloat() - 0.5f) * shake);
        }

        drawHall(c, w, h, t);
        drawTorch(c, w * 0.10f, h * 0.36f, Math.min(w, h) * 0.055f, t, 0.0f);
        drawTorch(c, w * 0.90f, h * 0.36f, Math.min(w, h) * 0.055f, t, 1.7f);
        drawBanner(c, w, h, t);

        anvilX = w / 2f;
        anvilY = h * 0.64f;
        anvilHalf = Math.min(w, h) * 0.115f;
        drawAnvil(c, anvilX, anvilY, anvilHalf, t);
        drawRunes(c, t);
        updateParticles(dt);
        for (Particle p : particles) {
            p.draw(c, spark);
        }
        c.restore();

        drawPlaque(c, w, h, t);
        if (getVisibility() == VISIBLE && getAlpha() > 0f) postInvalidateOnAnimation();
    }

    private void drawHall(Canvas c, int w, int h, float t) {
        // Stone wall bricks.
        float row = Math.max(26 * density, h / 10f);
        for (float y = row * 0.4f; y < h * 0.78f; y += row) {
            c.drawLine(0, y, w, y, brick);
            int offset = (((int) (y / row)) % 2 == 0) ? 0 : (int) (w / 12f);
            for (float x = offset; x < w; x += w / 6f) {
                c.drawLine(x, y, x, y + row, brick);
            }
        }
        // Floor.
        solid.setColor(0xFF120C18);
        c.drawRect(0, h * 0.78f, w, h, solid);
        solid.setColor(0xFF1E1526);
        c.drawRect(0, h * 0.78f, w, h * 0.785f, solid);
    }

    private void drawTorch(Canvas c, float x, float y, float size, float t, float phase) {
        // Bracket.
        solid.setColor(0xFF3B2B1A);
        c.drawRect(x - 3 * density, y, x + 3 * density, y + size * 1.6f, solid);
        solid.setColor(0xFF6B5A46);
        c.drawCircle(x, y + size * 1.6f, 4 * density, solid);

        // Flame.
        float flicker = 0.8f + 0.2f * (float) Math.sin(t * 9 + phase);
        float fh = size * 1.5f * flicker;
        path.reset();
        path.moveTo(x, y);
        path.cubicTo(x - size * 0.6f, y - fh * 0.35f, x + size * 0.2f, y - fh * 0.7f,
                x + (float) Math.sin(t * 6 + phase) * size * 0.18f, y - fh);
        path.cubicTo(x + size * 0.55f, y - fh * 0.45f, x + size * 0.25f, y - fh * 0.2f, x, y);
        path.close();
        flame.setShader(new LinearGradient(x, y, x, y - fh, 0xFFFFD36A, 0x00C98CFF, Shader.TileMode.CLAMP));
        c.drawPath(path, flame);

        glow.setShader(new RadialGradient(x, y - fh * 0.4f, size * 2.2f, 0x55FF9A4D, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(x, y - fh * 0.4f, size * 2.2f, glow);
    }

    private void drawBanner(Canvas c, int w, int h, float t) {
        float bw = Math.min(w * 0.34f, 360 * density);
        float bx = w / 2f - bw / 2f;
        float top = h * 0.07f;
        float bottom = h * 0.58f;

        // Cloth with a swallow-tail bottom.
        path.reset();
        path.moveTo(bx, top);
        path.lineTo(bx + bw, top);
        path.lineTo(bx + bw, bottom);
        path.lineTo(bx + bw * 0.5f, bottom - h * 0.06f);
        path.lineTo(bx, bottom);
        path.close();
        banner.setColor(0xFF2A0B22);
        c.drawPath(path, banner);
        gold.setAlpha(190);
        c.drawPath(path, gold);
        gold.setAlpha(255);

        // Banner side tassels.
        solid.setColor(0xFFE8C15A);
        c.drawCircle(bx, top, 4 * density, solid);
        c.drawCircle(bx + bw, top, 4 * density, solid);

        // Logo with a forge glow.
        float s = Math.min(bw * 0.42f, h * 0.19f) * (1f + 0.03f * (float) Math.sin(t * 2.4f));
        float cy = top + (bottom - top) * 0.45f;
        float gr = s * (1.8f + 0.3f * heat);
        glow.setShader(new RadialGradient(w / 2f, cy, gr, Color.argb((int) (90 + 80 * heat), 155, 70, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(w / 2f, cy, gr, glow);
        if (logo != null) {
            logo.setBounds((int) (w / 2f - s), (int) (cy - s), (int) (w / 2f + s), (int) (cy + s));
            logo.draw(c);
        }

        // Flame tongues spilling over the banner's bottom edge.
        for (int i = 0; i < 7; i++) {
            float fx = w / 2f - s * 0.55f + i * s * 0.19f;
            float phase = t * 2.5f + i * 0.8f;
            float fh = s * (0.55f + 0.2f * (float) Math.sin(phase));
            path.reset();
            path.moveTo(fx, bottom - h * 0.02f);
            path.cubicTo(fx - s * 0.14f, bottom - fh * 0.5f,
                    fx + (float) Math.sin(phase) * s * 0.1f, bottom - fh * 0.85f,
                    fx + (float) Math.sin(phase * 0.7f) * s * 0.08f, bottom - fh);
            path.cubicTo(fx + s * 0.12f, bottom - fh * 0.45f, fx + s * 0.08f, bottom - fh * 0.2f,
                    fx, bottom - h * 0.02f);
            path.close();
            flame.setShader(new LinearGradient(fx, bottom, fx, bottom - fh,
                    0xCCE0A8FF, 0x004812B4, Shader.TileMode.CLAMP));
            c.drawPath(path, flame);
        }
    }

    private void drawAnvil(Canvas c, float cx, float cy, float half, float t) {
        // Forge coals behind the anvil.
        float coalGlow = half * (1.1f + heat * 0.8f);
        glow.setShader(new RadialGradient(cx, cy + half * 0.65f, coalGlow,
                Color.argb((int) (80 + 120 * heat), 255, 120, 60), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy + half * 0.65f, coalGlow, glow);

        // Stump.
        solid.setColor(0xFF3A2B1A);
        c.drawRoundRect(cx - half * 0.55f, cy + half * 0.45f, cx + half * 0.55f, cy + half * 0.95f,
                6 * density, 6 * density, solid);

        // Anvil body.
        path.reset();
        path.moveTo(cx - half, cy - half * 0.05f);
        path.lineTo(cx - half * 0.55f, cy - half * 0.35f);
        path.lineTo(cx + half * 0.62f, cy - half * 0.28f);
        path.lineTo(cx + half * 1.02f, cy - half * 0.02f);
        path.lineTo(cx + half * 0.45f, cy + half * 0.12f);
        path.lineTo(cx + half * 0.28f, cy + half * 0.5f);
        path.lineTo(cx - half * 0.32f, cy + half * 0.5f);
        path.lineTo(cx - half * 0.45f, cy + half * 0.12f);
        path.close();
        c.drawPath(path, metal);

        // Top highlight + hot edge.
        solid.setColor(0xFF6A6A7A);
        c.drawRect(cx - half * 0.5f, cy - half * 0.3f, cx + half * 0.6f, cy - half * 0.22f, solid);
        int edge = Color.argb(140 + (int) (110 * heat), 255, (int) (120 + 80 * heat), 60);
        hot.setColor(edge);
        c.drawRect(cx - half * 0.55f, cy - half * 0.32f, cx + half * 0.65f, cy - half * 0.27f, hot);

        // Sword blade on the anvil, glowing with heat.
        int blade = Color.rgb(255, (int) (120 + 100 * heat), (int) (70 + 40 * heat));
        hot.setColor(blade);
        hot.setStrokeWidth(5 * density);
        hot.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(cx - half * 0.7f, cy - half * 0.34f, cx + half * 0.85f, cy - half * 0.34f, hot);
        solid.setColor(0xFF3A2A1A);
        c.drawCircle(cx - half * 0.78f, cy - half * 0.34f, 5 * density, solid); // pommel

        // Hammer, swinging down on strike.
        float angle = -0.95f + (1f - hammerSwing) * 1.55f;
        c.save();
        c.rotate((float) Math.toDegrees(angle), cx + half * 0.55f, cy - half * 0.85f);
        hammer.setColor(0xFF6B5A46);
        c.drawLine(cx + half * 0.55f, cy - half * 0.85f,
                cx + half * 0.55f, cy - half * 1.85f, hammer);
        solid.setColor(0xFF3E3E4A);
        c.drawRoundRect(cx + half * 0.25f, cy - half * 2.05f, cx + half * 0.9f, cy - half * 1.7f,
                4 * density, 4 * density, solid);
        c.restore();
    }

    private void drawRunes(Canvas c, float t) {
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < runes.size(); i++) {
            Rune r = runes.get(i);
            if (r.burst) {
                if (now >= r.respawnAt) {
                    r.burst = false;
                } else {
                    continue;
                }
            }
            float orbit = t * 0.5f + i * 2.1f;
            r.x = getWidth() / 2f + (float) Math.cos(orbit) * Math.min(getWidth(), getHeight()) * 0.24f;
            r.y = getHeight() * 0.42f + (float) Math.sin(orbit * 1.3f) * Math.min(getWidth(), getHeight()) * 0.10f;
            float pulse = 1f + 0.12f * (float) Math.sin(t * 4 + i);
            glow.setShader(new RadialGradient(r.x, r.y, 18 * density * pulse,
                    (r.color & 0x00FFFFFF) | 0x66000000, Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawCircle(r.x, r.y, 18 * density * pulse, glow);
            spark.setColor(r.color);
            path.reset();
            float s = 8 * density * pulse;
            path.moveTo(r.x, r.y - s);
            path.lineTo(r.x + s * 0.7f, r.y);
            path.lineTo(r.x, r.y + s);
            path.lineTo(r.x - s * 0.7f, r.y);
            path.close();
            c.drawPath(path, spark);
            spark.setColor(0xFFFFFFFF);
            c.drawCircle(r.x - s * 0.2f, r.y - s * 0.3f, 1.7f * density, spark);
        }
    }

    private void updateParticles(float dt) {
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy += (p.type == CHIP ? 280 : 90) * density * dt;
            p.vx *= 0.985f;
            p.life += dt;
            if (p.life >= p.max) particles.remove(i);
        }
    }

    private void drawPlaque(Canvas c, int w, int h, float t) {
        float pw = Math.min(w * 0.62f, 620 * density);
        float px = w / 2f - pw / 2f;
        float top = h - 132 * density;
        float bottom = h - 8 * density;

        solid.setColor(0xE0140E1C);
        c.drawRoundRect(px, top, px + pw, bottom, 10 * density, 10 * density, solid);
        gold.setAlpha(170);
        c.drawRoundRect(px, top, px + pw, bottom, 10 * density, 10 * density, gold);
        gold.setAlpha(255);
        // Rivets.
        solid.setColor(0xFFE8C15A);
        for (int i = 0; i < 6; i++) {
            c.drawCircle(px + 10 * density + i * (pw - 20 * density) / 5f, top + 7 * density, 2.2f * density, solid);
        }

        c.drawText(status, w / 2f, top + 26 * density, text);

        float bw = pw - 40 * density, bh = 8 * density;
        float bx = px + 20 * density, by = top + 38 * density;
        c.drawRoundRect(bx, by, bx + bw, by + bh, bh, bh, barBg);
        float p = progress;
        if (p >= 0) {
            shownProgress += (Math.min(1f, p) - shownProgress) * 0.12f;
            bar.setShader(new LinearGradient(bx, 0, bx + bw, 0, 0xFFFFB35A, 0xFFFF7AD9, Shader.TileMode.CLAMP));
            c.drawRoundRect(bx, by, bx + bw * shownProgress, by + bh, bh, bh, bar);
        } else {
            float seg = bw * 0.25f, pos = ((t * 0.7f) % 1f) * (bw + seg) - seg;
            float l = Math.max(bx, bx + pos), r = Math.min(bx + bw, bx + pos + seg);
            bar.setShader(new LinearGradient(l, 0, r, 0, 0xFFFFB35A, 0xFFFF7AD9, Shader.TileMode.CLAMP));
            if (r > l) c.drawRoundRect(l, by, r, by + bh, bh, bh, bar);
        }

        if (strikes < 3) {
            hint.setAlpha(Math.max(0, 220 - strikes * 60));
            c.drawText("Tap the anvil · tap the floating runes", w / 2f, by + 24 * density, hint);
        } else {
            hint.setAlpha(210);
            c.drawText("Strikes " + strikes + "   ·   Runes " + runesStruck, w / 2f, by + 24 * density, hint);
        }

        float lh = log.getTextSize() * 1.35f;
        float maxW = pw - 30 * density;
        float ly = by + 40 * density + log.getTextSize();
        String d = debug;
        if (!d.isEmpty()) {
            dbg.setAlpha(200);
            if (dbg.measureText(d) > maxW) {
                int n = dbg.breakText(d, true, maxW - dbg.measureText("…"), null);
                d = d.substring(0, Math.max(0, n)) + "…";
            }
            c.drawText(d, w / 2f, ly, dbg);
            ly += dbg.getTextSize() * 1.25f;
        }
        String[] lines;
        synchronized (logLines) {
            lines = logLines.toArray(new String[0]);
        }
        int fit = Math.max(0, (int) ((bottom - 6 * density - ly) / lh) + 1);
        if (lines.length > fit) lines = Arrays.copyOfRange(lines, lines.length - fit, lines.length);
        for (int i = 0; i < lines.length; i++) {
            boolean newest = i == lines.length - 1;
            int age = lines.length - 1 - i;
            log.setColor(newest ? 0xFFF3E9FF : 0xFFB9A7D6);
            log.setAlpha(newest ? 255 : Math.max(50, 160 - age * 40));
            String l = lines[i];
            if (log.measureText(l) > maxW) {
                int n = log.breakText(l, true, maxW - log.measureText("…"), null);
                l = l.substring(0, Math.max(0, n)) + "…";
            }
            c.drawText(l, w / 2f, ly + i * lh, log);
        }
    }

    public static RuneLoadingView attach(Activity activity, String status, float progress) {
        RuneLoadingView v = new RuneLoadingView(activity);
        v.setStatus(status, progress);
        ((ViewGroup) activity.findViewById(android.R.id.content)).addView(v,
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        v.setElevation(1000f);
        return v;
    }

    public void dismiss() {
        post(() -> animate().alpha(0f).setDuration(450).withEndAction(() -> {
            setVisibility(GONE);
            ViewGroup p = (ViewGroup) getParent();
            if (p != null) p.removeView(this);
        }).start());
    }

    private final class Particle {
        float x, y, vx, vy, size, life, max;
        int type, color;

        void draw(Canvas c, Paint p) {
            float a = Math.max(0f, 1f - life / max);
            p.setColor(color);
            p.setAlpha(Math.round(255 * a));
            float tail = Math.min(1f, 0.5f + a);
            c.drawLine(x, y, x - vx * 0.02f * tail, y - vy * 0.02f * tail, p);
            p.setAlpha(Math.round(200 * a));
            c.drawCircle(x, y, size * (0.5f + 0.5f * a), p);
        }
    }

    private static final class Rune {
        float x, y;
        int color;
        boolean burst;
        long respawnAt;
    }
}
