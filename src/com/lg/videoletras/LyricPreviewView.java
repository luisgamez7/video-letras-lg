package com.lg.videoletras;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

public class LyricPreviewView extends View {
    public interface OnPreviewListener {
        void onTogglePlay();
        void onPosYChanged(float newPosY);
    }

    private final LyricCanvasRenderer renderer = new LyricCanvasRenderer();
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private LyricProject project;
    private long positionMs = 0L;
    private float energy = 0.25f;
    private OnPreviewListener listener;

    private float downY;
    private float startPosY;
    private boolean dragging = false;

    public LyricPreviewView(Context ctx) {
        super(ctx);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2f * ctx.getResources().getDisplayMetrics().density);
        borderPaint.setColor(Color.argb(70, 255, 255, 255));
    }

    public void setListener(OnPreviewListener l) {
        this.listener = l;
    }

    public void setProject(LyricProject p) {
        this.project = p;
        invalidate();
    }

    public void setPlaybackState(long posMs, float audioEnergy) {
        this.positionMs = posMs;
        this.energy = audioEnergy;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int maxW = MeasureSpec.getSize(widthMeasureSpec);
        int maxH = MeasureSpec.getSize(heightMeasureSpec);
        float targetRatio = 9f / 16f;
        if (project != null) {
            if ("16:9".equals(project.aspectRatio)) targetRatio = 16f / 9f;
            else if ("1:1".equals(project.aspectRatio)) targetRatio = 1f;
        }
        int w, h;
        if (maxH <= 0) {
            w = maxW;
            h = Math.round(w / targetRatio);
        } else {
            if (maxW / (float) maxH > targetRatio) {
                h = maxH;
                w = Math.round(h * targetRatio);
            } else {
                w = maxW;
                h = Math.round(w / targetRatio);
            }
        }
        setMeasuredDimension(Math.max(100, w), Math.max(100, h));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (project == null) return;
        renderer.drawFrame(canvas, getWidth(), getHeight(), project, positionMs, energy);
        canvas.drawRect(new RectF(1, 1, getWidth() - 1, getHeight() - 1), borderPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (project == null) return super.onTouchEvent(ev);
        float slop = 14f * getResources().getDisplayMetrics().density;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = ev.getY();
                startPosY = project.posY;
                dragging = false;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dy = ev.getY() - downY;
                if (Math.abs(dy) > slop) {
                    dragging = true;
                }
                if (dragging && getHeight() > 0) {
                    float ny = Math.max(0.14f, Math.min(0.86f, startPosY + dy / getHeight()));
                    project.posY = ny;
                    invalidate();
                    if (listener != null) listener.onPosYChanged(ny);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (!dragging && listener != null) {
                    listener.onTogglePlay();
                }
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        renderer.release();
    }
}
