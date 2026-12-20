package com.iptv.player;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * 广播播放页的动感可视化背景：中央声波扩散圈 + 对称频谱柱 + 圆盘律动。
 * 纯装饰动画（按播放/缓冲状态调整节奏），不依赖录音权限，也不需要真实音频数据。
 */
public class RadioVisualizerView extends View {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static final int ACCENT = 0xFF2E7CF6;
    private static final int ACCENT_LIGHT = 0xFF7FB2FF;
    private static final int BG_TOP = 0xFF0A101C;
    private static final int BG_BOTTOM = 0xFF0E1014;
    private static final int BAR_COUNT = 31;

    private boolean active = false;      // 正在出声
    private boolean buffering = false;   // 缓冲/连接中
    private float t = 0f;                // 动画时间（秒，随能量调速）
    private float energy = 0.22f;        // 平滑能量 0.1~1
    private boolean running = false;
    private long lastNs = 0L;
    private float bottomInset = 0f;       // 底部节目信息条占用的像素，频谱柱避开

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!running) return;
            long now = System.nanoTime();
            float dt = lastNs == 0L ? 0.016f : Math.min(0.05f, (now - lastNs) / 1_000_000_000f);
            lastNs = now;
            float target = active ? 1f : (buffering ? 0.32f : 0.16f);
            energy += (target - energy) * Math.min(1f, dt * 3.5f);
            t += dt * (0.35f + 0.65f * energy);
            invalidate();
            postOnAnimation(this);
        }
    };

    public RadioVisualizerView(Context c) { super(c); init(); }
    public RadioVisualizerView(Context c, AttributeSet a) { super(c, a); init(); }
    public RadioVisualizerView(Context c, AttributeSet a, int d) { super(c, a, d); init(); }

    private void init() {
        setBackgroundColor(BG_BOTTOM);
    }

    /** 是否正在出声（播放中）：决定动画幅度与节奏。 */
    public void setActive(boolean active) {
        this.active = active;
    }

    /** 是否处于缓冲/连接状态：动画降速到小幅度等待。 */
    public void setBuffering(boolean buffering) {
        this.buffering = buffering;
    }

    /** 底部信息条高度（px）：频谱柱底边抬高到它上方。 */
    public void setBottomInset(float px) {
        float v = Math.max(0f, px);
        if (Math.abs(bottomInset - v) > 0.5f) {
            bottomInset = v;
            invalidate();
        }
    }

    private void syncRunning() {
        boolean should = isAttachedToWindow() && getVisibility() == VISIBLE && getWindowVisibility() == VISIBLE;
        if (should && !running) {
            running = true;
            lastNs = 0L;
            postOnAnimation(ticker);
        } else if (!should && running) {
            running = false;
            removeCallbacks(ticker);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        syncRunning();
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(ticker);
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        syncRunning();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        syncRunning();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private static int blend(int c1, int c2, float f) {
        f = Math.max(0f, Math.min(1f, f));
        int r = (int) (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f);
        int g = (int) (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f);
        int b = (int) (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f);
        return Color.rgb(r, g, b);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        boolean land = w > h * 1.15f;
        float cx = w * 0.5f;
        float cy = h * (land ? 0.31f : 0.30f);
        float minDim = Math.min(w, h);
        float maxR = Math.min(minDim * 0.24f, dp(land ? 118f : 140f));
        float e = Math.max(0.08f, Math.min(1f, energy));

        // 背景渐变
        fill.setShader(new LinearGradient(0, 0, 0, h, BG_TOP, BG_BOTTOM, Shader.TileMode.CLAMP));
        fill.setStyle(Paint.Style.FILL);
        canvas.drawRect(0, 0, w, h, fill);
        fill.setShader(null);

        // 中心柔光
        fill.setShader(new RadialGradient(cx, cy, maxR * 2.1f,
                new int[]{
                        Color.argb((int) (70 * e), 46, 124, 246),
                        Color.argb((int) (26 * e), 46, 124, 246),
                        0x000E1014
                },
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, maxR * 2.1f, fill);
        fill.setShader(null);

        // 扩散声波圈
        stroke.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 4; i++) {
            float p = (t * 0.16f + i * 0.25f) % 1f;
            float r = maxR * (0.24f + 0.86f * p);
            int alpha = (int) ((1f - p) * (1f - p) * (60 + 140 * e));
            stroke.setColor(Color.argb(alpha, 127, 178, 255));
            stroke.setStrokeWidth(dp(2.4f) * (1f - 0.55f * p));
            canvas.drawCircle(cx, cy, r, stroke);
        }

        // 中心圆盘（随能量轻微呼吸）
        float discR = maxR * 0.21f * (1f + 0.045f * e * (float) Math.sin(t * 4.4f));
        fill.setShader(new RadialGradient(cx, cy, discR,
                new int[]{ACCENT_LIGHT, ACCENT, 0xFF122A52},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, discR, fill);
        fill.setShader(null);

        // 圆盘内 5 根白色律动条
        int inner = 5;
        float innerMaxH = discR * 0.78f;
        float iw = dp(3.2f);
        float igap = dp(3.6f);
        float totalIw = inner * iw + (inner - 1) * igap;
        barPaint.setColor(Color.argb(235, 255, 255, 255));
        for (int i = 0; i < inner; i++) {
            float k = Math.abs(i - inner / 2);
            float v = 0.5f + 0.5f * (float) Math.sin(t * (4.6f + k * 1.9f) + i * 1.7f);
            float bh = dp(4.5f) + innerMaxH * (0.25f + 0.75f * v) * (0.45f + 0.55f * e);
            float left = cx - totalIw / 2f + i * (iw + igap);
            RectF r = new RectF(left, cy - bh / 2f, left + iw, cy + bh / 2f);
            canvas.drawRoundRect(r, iw / 2f, iw / 2f, barPaint);
        }

        // 底部对称频谱柱（避开底部节目信息条）
        float barBottom = Math.min(h * 0.875f, h - Math.max(0f, bottomInset) - dp(8f));
        float barTop = h * 0.655f;
        if (barBottom < barTop + dp(24f)) barBottom = Math.min(h - dp(4f), barTop + dp(24f));
        float maxBarH = Math.max(dp(24f), barBottom - barTop);
        float totalW = Math.min(w * 0.80f, dp(560f));
        float slot = totalW / BAR_COUNT;
        float bw = slot * 0.56f;
        float x0 = cx - totalW / 2f + (slot - bw) / 2f;
        int half = BAR_COUNT / 2;
        float amp = 0.16f + 0.84f * e;
        for (int i = 0; i < BAR_COUNT; i++) {
            int k = Math.abs(i - half);
            float sp = 1.7f + k * 0.17f;
            float w1 = 0.5f + 0.5f * (float) Math.sin(t * sp + k * 0.85f);
            float w2 = 0.5f + 0.5f * (float) Math.sin(t * (sp * 1.61f) + k * 1.9f + 1.2f);
            float w3 = 0.5f + 0.5f * (float) Math.sin(t * (sp * 0.63f) + k * 0.47f + 2.5f);
            float raw = 0.46f * w1 + 0.34f * w2 + 0.20f * w3;
            float shape = 1f - 0.62f * (k / (float) half);
            float hFrac = (0.07f + 0.93f * raw) * shape * amp + 0.03f;
            float bh = Math.max(dp(3f), Math.min(1f, hFrac) * maxBarH);
            float left = x0 + i * slot;
            int col = blend(ACCENT_LIGHT, ACCENT, k / (float) half);
            int alpha = (int) (255 * (0.5f + 0.5f * e));
            barPaint.setColor(Color.argb(alpha, Color.red(col), Color.green(col), Color.blue(col)));
            RectF r = new RectF(left, barBottom - bh, left + bw, barBottom);
            canvas.drawRoundRect(r, bw * 0.5f, bw * 0.5f, barPaint);
        }
    }
}
