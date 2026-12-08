package kr.co.pocketledger;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/* loaded from: classes.dex */
final class StatisticsBar extends View {
    private final long amount;
    private final int color;
    private final Paint paint;
    private float reveal;
    private ValueAnimator revealAnimator;
    private final long total;
    private final int track;

    StatisticsBar(Context context, long j, long j2, int i) {
        super(context);
        this.paint = new Paint(1);
        this.reveal = 1.0f;
        if (j2 <= 0 || j < 0 || j > j2) {
            throw new IllegalArgumentException("막대 금액을 확인해주세요");
        }
        this.amount = j;
        this.total = j2;
        this.color = i;
        this.track = context.getColor(R.color.statistics_track);
        setImportantForAccessibility(2);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onAttachedToWindow$0(ValueAnimator valueAnimator) {
        this.reveal = ((Float) valueAnimator.getAnimatedValue()).floatValue();
        invalidate();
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
        ofFloat.setDuration(650L);
        this.revealAnimator.setInterpolator(new DecelerateInterpolator());
        this.revealAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: kr.co.pocketledger.StatisticsBar$$ExternalSyntheticLambda0
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                StatisticsBar.this.lambda$onAttachedToWindow$0(valueAnimator);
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
        super.onDraw(canvas);
        float height = getHeight() / 2.0f;
        this.paint.setColor(this.track);
        canvas.drawRoundRect(0.0f, 0.0f, getWidth(), getHeight(), height, height, this.paint);
        float width = ((float) ((getWidth() * this.amount) / this.total)) * this.reveal;
        if (width <= 0.0f) {
            return;
        }
        this.paint.setColor(this.color);
        float min = Math.min(height, width / 2.0f);
        canvas.drawRoundRect(0.0f, 0.0f, width, getHeight(), min, min, this.paint);
    }
}
