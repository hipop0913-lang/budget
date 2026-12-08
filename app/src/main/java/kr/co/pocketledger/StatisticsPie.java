package kr.co.pocketledger;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/* loaded from: classes.dex */
final class StatisticsPie extends View {
    private static final int[] OTHER_COLORS = {-26801, -11451, -5860, -3808439, -9713037, -10363183, -9916197, -7370280, -3043390, -7227035, -3695507};
    static final long REVEAL_DURATION = 650;
    private final RectF circle;
    private final Path connector;
    private List<Label> labelLayout;
    private final List<String> labels;
    private final Paint paint;
    private final UiPalette palette;
    private float reveal;
    private ValueAnimator revealAnimator;
    private int selected;
    private final TextPaint text;
    private final long total;
    private final List<Long> values;

    static final class Label {
        final float angle;
        float desired;
        final int index;
        final boolean left;
        float y;

        Label(int i, boolean z, float f) {
            this.index = i;
            this.left = z;
            this.angle = f;
        }
    }

    StatisticsPie(Context context, List<String> list, List<Long> list2, UiPalette uiPalette) {
        super(context);
        this.paint = new Paint(1);
        this.text = new TextPaint(1);
        this.circle = new RectF();
        this.connector = new Path();
        this.reveal = 1.0f;
        this.labelLayout = Collections.emptyList();
        if (list.isEmpty() || list.size() != list2.size()) {
            throw new IllegalArgumentException("차트 자료를 확인해주세요");
        }
        this.labels = new ArrayList(list);
        this.values = new ArrayList(list2);
        this.palette = uiPalette;
        Iterator<Long> it = list2.iterator();
        long j = 0;
        while (it.hasNext()) {
            long longValue = it.next().longValue();
            if (longValue <= 0) {
                throw new IllegalArgumentException("차트 금액은 양수여야 합니다");
            }
            j = Math.addExact(j, longValue);
        }
        this.total = j;
        setFocusable(true);
        setClickable(true);
        StringBuilder sb = new StringBuilder("분류별 원형 차트");
        for (int i = 0; i < list.size(); i++) {
            sb.append(", ").append(list.get(i)).append(' ').append(String.format(Locale.KOREA, "%.1f%%", Double.valueOf((list2.get(i).longValue() * 100.0d) / this.total)));
        }
        setContentDescription(sb);
    }

    private List<Label> angles() {
        ArrayList arrayList = new ArrayList();
        double d = -90.0d;
        for (int i = 0; i < this.values.size(); i++) {
            double longValue = (this.values.get(i).longValue() * 360.0d) / this.total;
            float radians = (float) Math.toRadians((longValue / 2.0d) + d);
            arrayList.add(new Label(i, Math.cos((double) radians) < 0.0d, radians));
            d += longValue;
        }
        return arrayList;
    }

    static int color(Context context, int i) {
        int[] iArr = OTHER_COLORS;
        int length = i % (iArr.length + 1);
        return length == 0 ? context.getColor(R.color.ledger_red) : iArr[length - 1];
    }

    private float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    private void drawLabel(Canvas canvas, Label label, float f, float f2, float f3, float f4) {
        float f5;
        float f6 = label.left ? -1.0f : 1.0f;
        float width = f + (((getWidth() * 0.18f) + dp(16.0f)) * f6);
        float cos = f + (((float) Math.cos(label.angle)) * f3);
        float sin = f2 + (((float) Math.sin(label.angle)) * f3);
        float cos2 = f + (((float) Math.cos(label.angle)) * (f3 + dp(20.0f)));
        float sin2 = f2 + (((float) Math.sin(label.angle)) * (f3 + dp(20.0f)));
        float dp = width - (dp(18.0f) * f6);
        this.connector.reset();
        this.connector.moveTo(cos, sin);
        int i = 1;
        while (true) {
            if (i >= 32) {
                f5 = 3.0f;
                this.connector.cubicTo(cos2, sin2, dp, label.y, width, label.y);
                break;
            }
            float f7 = i / 32.0f;
            float f8 = 1.0f - f7;
            float f9 = f8 * f8 * f8;
            float f10 = f8 * 3.0f;
            float f11 = f8 * f10 * f7;
            float f12 = f10 * f7 * f7;
            float f13 = f7 * f7 * f7;
            float f14 = ((((f9 * cos) + (f11 * cos2)) + (f12 * dp)) + (f13 * width)) - f;
            float f15 = ((((f9 * sin) + (f11 * sin2)) + (f12 * label.y)) + (f13 * label.y)) - f2;
            if ((f14 * f14) + (f15 * f15) < (f3 - dp(0.5f)) * (f3 - dp(0.5f))) {
                float cos3 = f + (((float) Math.cos(label.angle)) * (f3 + dp(10.0f)));
                float sin3 = f2 + (((float) Math.sin(label.angle)) * (f3 + dp(10.0f)));
                float dp2 = width - (dp(5.0f) * f6);
                float f16 = label.y - sin3;
                float min = Math.min(dp(5.0f), Math.abs(f16) / 2.0f);
                this.connector.lineTo(cos3, sin3);
                if (min > dp(1.0f)) {
                    this.connector.lineTo(dp2 - (dp(5.0f) * f6), sin3);
                    this.connector.quadTo(dp2, sin3, dp2, (Math.signum(f16) * min) + sin3);
                    this.connector.lineTo(dp2, label.y - (Math.signum(f16) * min));
                    this.connector.quadTo(dp2, label.y, width, label.y);
                } else {
                    this.connector.lineTo(width, label.y);
                }
                f5 = 3.0f;
            } else {
                i++;
            }
        }
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeWidth(dp(0.8f));
        this.paint.setColor(color(getContext(), label.index));
        this.paint.setAlpha(Math.round(215.0f * f4));
        canvas.drawPath(this.connector, this.paint);
        float dp3 = width + (f6 * dp(6.0f));
        float dp4 = label.left ? dp3 - dp(12.0f) : (getWidth() - dp(12.0f)) - dp3;
        this.text.setColor(this.palette.ink);
        this.text.setAlpha(Math.round(255.0f * f4));
        this.text.setTextAlign(label.left ? Paint.Align.RIGHT : Paint.Align.LEFT);
        this.text.setTypeface(Typeface.create("sans-serif", 1));
        this.text.setTextSize(sp(12.0f));
        CharSequence ellipsize = TextUtils.ellipsize(this.labels.get(label.index), this.text, Math.max(0.0f, dp4), TextUtils.TruncateAt.END);
        canvas.drawText(ellipsize, 0, ellipsize.length(), dp3, label.y - dp(f5), this.text);
        this.text.setTypeface(Typeface.create("sans-serif", 0));
        this.text.setTextSize(sp(11.0f));
        canvas.drawText(String.format(Locale.KOREA, "%.1f %%", Double.valueOf((this.values.get(label.index).longValue() * 100.0d) / this.total)), dp3, label.y + sp(11.0f) + dp(1.0f), this.text);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onAttachedToWindow$0(ValueAnimator valueAnimator) {
        this.reveal = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        invalidate();
    }

    private void positionLabels(int i, int i2) {
        this.labelLayout = angles();
        float f = i * 0.18f;
        float f2 = i2;
        float f3 = 0.49f * f2;
        float labelHeight = labelHeight() / 2.0f;
        float dp = dp(18.0f) + labelHeight;
        float dp2 = (f2 - dp(18.0f)) - labelHeight;
        float labelHeight2 = labelHeight() + dp(7.0f);
        Iterator<Label> it = this.labelLayout.iterator();
        while (it.hasNext()) {
            Label r4 = it.next();
            r4.desired = (((float) Math.sin(r4.angle)) * (dp(10.0f) + f)) + f3;
        }
        boolean[] zArr = {true, false};
        for (int i3 = 0; i3 < 2; i3++) {
            boolean z = zArr[i3];
            ArrayList<Label> arrayList = new ArrayList();
            for (Label label : this.labelLayout) {
                if (label.left == z) {
                    arrayList.add(label);
                }
            }
            arrayList.sort(Comparator.comparingDouble(new ToDoubleFunction() { // from class: kr.co.pocketledger.StatisticsPie$$ExternalSyntheticLambda0
                /*  JADX ERROR: JadxRuntimeException in pass: ModVisitor
                    jadx.core.utils.exceptions.JadxRuntimeException: Can't remove SSA var: r0v0 double, still in use, count: 1, list:
                      (r0v0 double) from 0x0006: RETURN (r0v0 double)
                    	at jadx.core.utils.InsnRemover.removeSsaVar(InsnRemover.java:162)
                    	at jadx.core.utils.InsnRemover.unbindResult(InsnRemover.java:127)
                    	at jadx.core.utils.InsnRemover.unbindInsn(InsnRemover.java:91)
                    	at jadx.core.utils.InsnRemover.addAndUnbind(InsnRemover.java:57)
                    	at jadx.core.dex.visitors.ModVisitor.removeStep(ModVisitor.java:452)
                    	at jadx.core.dex.visitors.ModVisitor.visit(ModVisitor.java:96)
                    */
                @Override // java.util.function.ToDoubleFunction
                public final double applyAsDouble(java.lang.Object r3) {
                    return ((Label) r3).desired;
                }
            }));
            float f4 = dp - labelHeight2;
            for (Label label2 : arrayList) {
                label2.y = Math.max(f4 + labelHeight2, Math.min(dp2, label2.desired));
                f4 = label2.y;
            }
            if (!arrayList.isEmpty()) {
                float f5 = 0.0f;
                for (Label label3 : arrayList) {
                    f5 += label3.desired - label3.y;
                }
                float max = Math.max(dp - ((Label) arrayList.get(0)).y, Math.min(dp2 - ((Label) arrayList.get(arrayList.size() - 1)).y, f5 / arrayList.size()));
                Iterator it2 = arrayList.iterator();
                while (it2.hasNext()) {
                    ((Label) it2.next()).y += max;
                }
            }
        }
    }

    private float sp(float f) {
        return f * getResources().getDisplayMetrics().scaledDensity;
    }

    float labelHeight() {
        this.text.setTypeface(Typeface.create("sans-serif", 1));
        this.text.setTextSize(sp(12.0f));
        float f = this.text.getFontMetrics().descent - this.text.getFontMetrics().ascent;
        this.text.setTypeface(Typeface.create("sans-serif", 0));
        this.text.setTextSize(sp(11.0f));
        return ((f + this.text.getFontMetrics().descent) - this.text.getFontMetrics().ascent) + dp(3.0f);
    }

    @Override // android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (!ValueAnimator.areAnimatorsEnabled()) {
            this.reveal = 1.0f;
            invalidate();
            return;
        }
        this.reveal = 0.0f;
        ValueAnimator ofFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        this.revealAnimator = ofFloat;
        ofFloat.setDuration(REVEAL_DURATION);
        this.revealAnimator.setInterpolator(new DecelerateInterpolator());
        this.revealAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: kr.co.pocketledger.StatisticsPie$$ExternalSyntheticLambda1
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                StatisticsPie.this.lambda$onAttachedToWindow$0(valueAnimator);
            }
        });
        this.revealAnimator.start();
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        ValueAnimator valueAnimator = this.revealAnimator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
            this.revealAnimator.removeAllUpdateListeners();
            this.revealAnimator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float f;
        float f2;
        super.onDraw(canvas);
        float width = getWidth();
        float f3 = width / 2.0f;
        float height = 0.49f * getHeight();
        float f4 = width * 0.18f * this.reveal;
        this.circle.set(f3 - f4, height - f4, f3 + f4, height + f4);
        this.paint.setAlpha(255);
        this.paint.setStyle(Paint.Style.FILL);
        float f5 = -90.0f;
        int i = 0;
        float f6 = -90.0f;
        while (true) {
            f = 90.0f;
            f2 = 360.0f;
            if (i >= this.values.size()) {
                break;
            }
            float longValue = (float) ((this.values.get(i).longValue() * 360.0d) / this.total);
            float max = Math.max(0.0f, Math.min(longValue, (this.reveal * 360.0f) - (90.0f + f6)));
            this.paint.setColor(color(getContext(), i));
            if (max > 0.0f) {
                canvas.drawArc(this.circle, f6, max, true, this.paint);
            }
            f6 += longValue;
            i++;
        }
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setColor(this.palette.surface);
        this.paint.setStrokeWidth(dp(0.6f));
        Iterator<Long> it = this.values.iterator();
        while (it.hasNext()) {
            long longValue2 = it.next().longValue();
            if (f5 + f >= this.reveal * f2) {
                break;
            }
            double radians = Math.toRadians(f5);
            float f7 = height;
            float f8 = f3;
            canvas.drawLine(f8, f7, (((float) Math.cos(radians)) * f4) + f3, (((float) Math.sin(radians)) * f4) + height, this.paint);
            f3 = f8;
            height = f7;
            f5 += (float) ((longValue2 * 360.0d) / this.total);
            f = 90.0f;
            f2 = 360.0f;
        }
        float max2 = Math.max(0.0f, Math.min(1.0f, (this.reveal - 0.7f) / 0.3f));
        if (max2 <= 0.0f) {
            return;
        }
        Iterator<Label> it2 = this.labelLayout.iterator();
        while (it2.hasNext()) {
            float f9 = f4;
            drawLabel(canvas, it2.next(), f3, height, f9, max2);
            f4 = f9;
        }
        this.paint.setAlpha(255);
        this.text.setAlpha(255);
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        int size = View.MeasureSpec.getSize(i);
        List<Label> r0 = angles();
        Iterator<Label> it = r0.iterator();
        int i3 = 0;
        while (it.hasNext()) {
            if (it.next().left) {
                i3++;
            }
        }
        setMeasuredDimension(size, resolveSize(Math.round(Math.max(size * 0.79f, (Math.max(i3, r0.size() - i3) * (labelHeight() + dp(7.0f))) + dp(32.0f))), i2));
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        positionLabels(i, i2);
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (this.reveal >= 1.0f && motionEvent.getAction() == 1) {
            float x = motionEvent.getX() - this.circle.centerX();
            float y = motionEvent.getY() - this.circle.centerY();
            if ((x * x) + (y * y) <= (this.circle.width() * this.circle.width()) / 4.0f) {
                double degrees = (Math.toDegrees(Math.atan2(y, x)) + 450.0d) % 360.0d;
                double d = 0.0d;
                int i = 0;
                while (true) {
                    if (i >= this.values.size()) {
                        break;
                    }
                    d += (this.values.get(i).longValue() * 360.0d) / this.total;
                    if (degrees < d) {
                        this.selected = i;
                        break;
                    }
                    i++;
                }
                performClick();
            }
        }
        return true;
    }

    @Override // android.view.View
    public boolean performClick() {
        super.performClick();
        announceForAccessibility(this.labels.get(this.selected) + " " + String.format(Locale.KOREA, "%.1f%%", Double.valueOf((this.values.get(this.selected).longValue() * 100.0d) / this.total)));
        return true;
    }
}
