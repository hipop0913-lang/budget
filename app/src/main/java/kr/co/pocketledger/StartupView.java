package kr.co.pocketledger;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/* loaded from: classes.dex */
final class StartupView extends FrameLayout {
    static final long DURATION = 2450;
    private final CoinArt art;
    private final GradientDrawable background;
    private final LinearLayout brand;
    Runnable detached;
    private long elapsed;
    private final TextView name;
    private final TextView tagline;

    private static final class CoinArt extends View {
        private final Path body;
        private final Shader coin;
        private final Shader coinTop;
        private final Shader edge;
        long elapsed;
        private final Paint paint;
        private final Shader paper;
        private final RectF rect;
        private final Paint shadow;
        private final Path sparkLarge;
        private final Path sparkSmall;

        CoinArt(Context context) {
            super(context);
            this.paint = new Paint(1);
            Paint paint = new Paint(1);
            this.shadow = paint;
            this.rect = new RectF();
            Path path = new Path();
            this.body = path;
            Path path2 = new Path();
            this.sparkLarge = path2;
            Path path3 = new Path();
            this.sparkSmall = path3;
            this.paper = new LinearGradient(57.0f, 30.0f, 187.0f, 204.0f, new int[]{-522, -3873}, (float[]) null, Shader.TileMode.CLAMP);
            this.edge = new LinearGradient(66.0f, 36.0f, 66.0f, 210.0f, new int[]{-5936, -537427}, (float[]) null, Shader.TileMode.CLAMP);
            this.coin = new LinearGradient(-36.0f, 0.0f, 36.0f, 29.0f, new int[]{-9624, -15546, -415707}, new float[]{0.0f, 0.6f, 1.0f}, Shader.TileMode.CLAMP);
            this.coinTop = new LinearGradient(0.0f, -12.0f, 0.0f, 12.0f, new int[]{-3659, -7288}, (float[]) null, Shader.TileMode.CLAMP);
            setLayerType(1, null);
            paint.setColor(-3873);
            paint.setShadowLayer(9.0f, 0.0f, 9.0f, 951927864);
            path.moveTo(-36.0f, 0.0f);
            path.cubicTo(-36.0f, -6.6f, -19.9f, -12.0f, 0.0f, -12.0f);
            path.cubicTo(19.9f, -12.0f, 36.0f, -6.6f, 36.0f, 0.0f);
            path.lineTo(36.0f, 17.0f);
            path.cubicTo(36.0f, 23.6f, 19.9f, 29.0f, 0.0f, 29.0f);
            path.cubicTo(-19.9f, 29.0f, -36.0f, 23.6f, -36.0f, 17.0f);
            path.close();
            star(path2, 225.0f, 139.0f, 10.0f, 3.0f);
            star(path3, 207.0f, 118.5f, 6.0f, 1.5f);
        }

        private void drawCoin(Canvas canvas) {
            canvas.drawPath(this.body, gradient(this.coin));
            oval(canvas, -36.0f, -12.0f, 36.0f, 12.0f, gradient(this.coinTop));
            oval(canvas, -36.0f, -12.0f, 36.0f, 12.0f, stroke(-12200, 3.0f));
            this.rect.set(-34.0f, 5.0f, 34.0f, 27.0f);
            canvas.drawArc(this.rect, 0.0f, 180.0f, false, stroke(-1712480735, 1.7f));
            stroke(-1275076486, 1.2f);
            canvas.drawLine(-26.0f, 7.0f, -26.0f, 15.0f, this.paint);
            canvas.drawLine(-18.0f, 10.0f, -18.0f, 19.0f, this.paint);
            canvas.drawLine(-8.0f, 12.0f, -8.0f, 21.0f, this.paint);
            canvas.drawLine(3.0f, 12.0f, 3.0f, 21.0f, this.paint);
            canvas.drawLine(15.0f, 10.0f, 15.0f, 19.0f, this.paint);
            canvas.drawLine(26.0f, 7.0f, 26.0f, 15.0f, this.paint);
        }

        private Paint fill(int i) {
            this.paint.setShader(null);
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setColor(i);
            return this.paint;
        }

        private Paint gradient(Shader shader) {
            this.paint.setStyle(Paint.Style.FILL);
            this.paint.setColor(-1);
            this.paint.setShader(shader);
            return this.paint;
        }

        private void oval(Canvas canvas, float f, float f2, float f3, float f4, Paint paint) {
            this.rect.set(f, f2, f3, f4);
            canvas.drawOval(this.rect, paint);
        }

        private static void star(Path path, float f, float f2, float f3, float f4) {
            path.moveTo(f, f2 - f3);
            float f5 = f + f4;
            float f6 = f2 - f4;
            path.lineTo(f5, f6);
            path.lineTo(f + f3, f2);
            float f7 = f2 + f4;
            path.lineTo(f5, f7);
            path.lineTo(f, f2 + f3);
            float f8 = f - f4;
            path.lineTo(f8, f7);
            path.lineTo(f - f3, f2);
            path.lineTo(f8, f6);
            path.close();
        }

        private Paint stroke(int i, float f) {
            fill(i);
            this.paint.setStyle(Paint.Style.STROKE);
            this.paint.setStrokeWidth(f);
            this.paint.setStrokeCap(Paint.Cap.ROUND);
            return this.paint;
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int save = canvas.save();
            canvas.scale(getWidth() / 256.0f, getHeight() / 256.0f);
            float ease = (StartupView.ease(StartupView.progress(this.elapsed, 0L, 450L)) * 0.04f) + 0.96f;
            canvas.scale(ease, ease, 128.0f, 128.0f);
            int saveLayerAlpha = canvas.saveLayerAlpha(0.0f, 0.0f, 256.0f, 256.0f, Math.round(StartupView.progress(this.elapsed, 0L, 180L) * 255.0f));
            canvas.drawRoundRect(57.0f, 30.0f, 187.0f, 204.0f, 21.0f, 21.0f, this.shadow);
            canvas.drawRoundRect(66.0f, 36.0f, 195.0f, 210.0f, 21.0f, 21.0f, gradient(this.edge));
            canvas.drawRoundRect(57.0f, 30.0f, 187.0f, 204.0f, 21.0f, 21.0f, gradient(this.paper));
            canvas.drawLine(95.0f, 51.0f, 95.0f, 184.0f, stroke(-608093, 4.0f));
            Canvas canvas2 = canvas;
            canvas2.drawLine(111.0f, 66.0f, 165.0f, 66.0f, stroke(-673627, 5.0f));
            canvas2.drawLine(111.0f, 94.0f, 165.0f, 94.0f, this.paint);
            canvas2.drawLine(111.0f, 122.0f, 149.0f, 122.0f, this.paint);
            canvas2.drawLine(111.0f, 150.0f, 142.0f, 150.0f, this.paint);
            for (int i = 65; i <= 157; i += 46) {
                canvas2.drawCircle(70.0f, i, 10.0f, fill(-3773102));
                float f = i - 6;
                float f2 = i + 5;
                canvas2.drawRoundRect(40.0f, f, 71.0f, f2, 5.5f, 5.5f, fill(-1555));
                canvas2 = canvas;
                canvas2.drawRoundRect(40.0f, f, 71.0f, f2, 5.5f, 5.5f, stroke(-521, 1.5f));
            }
            canvas2.restoreToCount(saveLayerAlpha);
            int i2 = 0;
            while (i2 < 3) {
                long j = (i2 * 360) + 160;
                long j2 = this.elapsed;
                long j3 = j2 - j;
                float progress = StartupView.progress(j2, j, j + 250);
                float f3 = (1.0f - (progress * progress)) * (-105.0f);
                if (j3 >= 250) {
                    f3 = (-7.0f) * ((float) Math.sin(StartupView.progress(j3, 250L, 360L) * 3.141592653589793d));
                }
                float f4 = f3;
                int saveLayerAlpha2 = canvas2.saveLayerAlpha(0.0f, 0.0f, 256.0f, 256.0f, Math.round(StartupView.progress(this.elapsed, j, j + 55) * 255.0f));
                canvas2.translate(i2 == 0 ? 181.0f : i2 == 1 ? 177.0f : 185.0f, (i2 == 0 ? 203 : i2 == 1 ? 182 : 161) + f4);
                drawCoin(canvas);
                canvas2.restoreToCount(saveLayerAlpha2);
                i2++;
            }
            float progress2 = StartupView.progress(this.elapsed, 1200L, 1370L) * (1.0f - StartupView.progress(this.elapsed, 1550L, 1740L));
            int saveLayerAlpha3 = canvas2.saveLayerAlpha(0.0f, 0.0f, 256.0f, 256.0f, Math.round(255.0f * progress2));
            float f5 = (progress2 * 0.35f) + 0.65f;
            canvas2.scale(f5, f5, 218.0f, 130.0f);
            canvas2.drawPath(this.sparkLarge, fill(-3128));
            canvas2.drawPath(this.sparkSmall, fill(-855641144));
            canvas2.restoreToCount(saveLayerAlpha3);
            canvas2.restoreToCount(save);
        }
    }

    StartupView(Context context) {
        super(context);
        setTag("startup_animation");
        setContentDescription("차곡 가계부 시작 화면");
        setClickable(true);
        setFocusableInTouchMode(true);
        setImportantForAccessibility(4);
        GradientDrawable gradientDrawable = new GradientDrawable();
        this.background = gradientDrawable;
        gradientDrawable.setGradientType(1);
        gradientDrawable.setGradientCenter(0.28f, 0.16f);
        gradientDrawable.setColors(new int[]{context.getColor(R.color.startup_highlight), context.getColor(R.color.startup_background), context.getColor(R.color.startup_edge)});
        setBackground(gradientDrawable);
        LinearLayout linearLayout = new LinearLayout(context);
        this.brand = linearLayout;
        linearLayout.setOrientation(1);
        linearLayout.setGravity(1);
        addView(linearLayout, new FrameLayout.LayoutParams(-1, -2));
        CoinArt coinArt = new CoinArt(context);
        this.art = coinArt;
        linearLayout.addView(coinArt, new LinearLayout.LayoutParams(dp(184.0f), dp(184.0f)));
        TextView label = label("차곡 가계부", 29, -1);
        this.name = label;
        label.setTypeface(null, 1);
        label.setLetterSpacing(-0.037931036f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, dp(40.0f));
        layoutParams.topMargin = dp(23.0f);
        linearLayout.addView(label, layoutParams);
        TextView label2 = label("하루하루, 차곡차곡", 12, -2833);
        this.tagline = label2;
        label2.setLetterSpacing(0.041666668f);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, dp(18.0f));
        layoutParams2.topMargin = dp(10.0f);
        linearLayout.addView(label2, layoutParams2);
        setElapsed(0L);
    }

    private int dp(float f) {
        return Math.round(f * getResources().getDisplayMetrics().density);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static float ease(float f) {
        return 1.0f - ((float) Math.pow(1.0f - f, 3.0d));
    }

    private TextView label(String str, int i, int i2) {
        TextView textView = new TextView(getContext());
        textView.setText(str);
        textView.setTextSize(i);
        textView.setTextColor(i2);
        textView.setIncludeFontPadding(false);
        textView.setGravity(17);
        return textView;
    }

    static float progress(long j, long j2, long j3) {
        return Math.max(0.0f, Math.min(1.0f, (j - j2) / (j3 - j2)));
    }

    long elapsed() {
        return this.elapsed;
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        Runnable runnable = this.detached;
        if (runnable != null) {
            runnable.run();
        }
    }

    @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
    protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
        super.onLayout(z, i, i2, i3, i4);
        int round = Math.round((getHeight() * 0.465f) - (this.brand.getMeasuredHeight() / 2.0f));
        this.brand.layout(0, round, getWidth(), this.brand.getMeasuredHeight() + round);
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        this.background.setGradientRadius(Math.max(i, i2) * 1.05f);
    }

    void setElapsed(long j) {
        long max = Math.max(0L, Math.min(DURATION, j));
        this.elapsed = max;
        setAlpha(1.0f - progress(max, 2150L, DURATION));
        this.art.elapsed = this.elapsed;
        this.art.invalidate();
        float ease = ease(progress(this.elapsed, 900L, 1300L));
        this.name.setAlpha(ease);
        this.name.setTranslationY(dp(8.0f) * (1.0f - ease));
        float progress = progress(this.elapsed, 1100L, 1450L);
        this.tagline.setAlpha(0.88f * progress);
        this.tagline.setTranslationY(dp(5.0f) * (1.0f - progress));
    }
}
