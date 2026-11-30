package kr.co.pocketledger;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.ScrollView;

/* loaded from: classes.dex */
final class SavedEntryFeedback {
    static final long HIGHLIGHT_DURATION = 1200;
    static final long SCROLL_DURATION = 400;
    private ValueAnimator animator;
    private int color;
    private GradientDrawable overlay;
    private Drawable previousForeground;
    private Runnable revealed;
    private View row;
    private ScrollView scroll;
    private final Runnable reveal = new Runnable() { // from class: kr.co.pocketledger.SavedEntryFeedback$$ExternalSyntheticLambda0
        @Override // java.lang.Runnable
        public final void run() {
            SavedEntryFeedback.this.reveal();
        }
    };
    private final Runnable clear = new Runnable() { // from class: kr.co.pocketledger.SavedEntryFeedback$$ExternalSyntheticLambda1
        @Override // java.lang.Runnable
        public final void run() {
            SavedEntryFeedback.this.cancel();
        }
    };
    private final ViewTreeObserver.OnGlobalLayoutListener layout = new ViewTreeObserver.OnGlobalLayoutListener() { // from class: kr.co.pocketledger.SavedEntryFeedback$$ExternalSyntheticLambda2
        @Override // android.view.ViewTreeObserver.OnGlobalLayoutListener
        public final void onGlobalLayout() {
            SavedEntryFeedback.this.reveal();
        }
    };
    private final View.OnAttachStateChangeListener attachment = new View.OnAttachStateChangeListener() { // from class: kr.co.pocketledger.SavedEntryFeedback.1
        @Override // android.view.View.OnAttachStateChangeListener
        public void onViewAttachedToWindow(View view) {
        }

        @Override // android.view.View.OnAttachStateChangeListener
        public void onViewDetachedFromWindow(View view) {
            SavedEntryFeedback.this.cancel();
        }
    };

    SavedEntryFeedback() {
    }

    private int dp(int i) {
        return Math.round(i * this.row.getResources().getDisplayMetrics().density);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void highlight() {
        View view = this.row;
        if (view == null) {
            return;
        }
        this.previousForeground = view.getForeground();
        GradientDrawable gradientDrawable = new GradientDrawable();
        this.overlay = gradientDrawable;
        gradientDrawable.setColor((this.color & 16777215) | 805306368);
        this.overlay.setStroke(dp(1), (16777215 & this.color) | (-1728053248));
        this.row.setForeground(this.overlay);
        this.row.announceForAccessibility("저장한 내역으로 이동했습니다");
        if (!ValueAnimator.areAnimatorsEnabled()) {
            this.row.postDelayed(this.clear, HIGHLIGHT_DURATION);
            return;
        }
        ValueAnimator ofInt = ValueAnimator.ofInt(255, 0);
        this.animator = ofInt;
        ofInt.setDuration(HIGHLIGHT_DURATION);
        this.animator.setInterpolator(new LinearInterpolator());
        this.animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: kr.co.pocketledger.SavedEntryFeedback$$ExternalSyntheticLambda4
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                SavedEntryFeedback.this.lambda$highlight$1(valueAnimator);
            }
        });
        this.animator.addListener(new AnimatorListenerAdapter() { // from class: kr.co.pocketledger.SavedEntryFeedback.3
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                SavedEntryFeedback.this.animator = null;
                SavedEntryFeedback.this.cancel();
            }
        });
        this.animator.start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$highlight$1(ValueAnimator valueAnimator) {
        this.overlay.setAlpha(((Integer) valueAnimator.getAnimatedValue()).intValue());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$reveal$0(ValueAnimator valueAnimator) {
        this.scroll.scrollTo(0, ((Integer) valueAnimator.getAnimatedValue()).intValue());
    }

    private void removeLayout() {
        ScrollView scrollView = this.scroll;
        if (scrollView == null || !scrollView.getViewTreeObserver().isAlive()) {
            return;
        }
        this.scroll.getViewTreeObserver().removeOnGlobalLayoutListener(this.layout);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void reveal() {
        View view = this.row;
        if (view == null || view.getHeight() == 0 || this.scroll.getHeight() == 0 || this.scroll.isLayoutRequested()) {
            return;
        }
        removeLayout();
        this.scroll.removeCallbacks(this.reveal);
        Runnable runnable = this.revealed;
        this.revealed = null;
        if (runnable != null) {
            runnable.run();
        }
        Rect rect = new Rect();
        this.row.getDrawingRect(rect);
        this.scroll.offsetDescendantRectToMyCoords(this.row, rect);
        View view2 = (View) this.row.getParent();
        Rect rect2 = new Rect();
        view2.getDrawingRect(rect2);
        this.scroll.offsetDescendantRectToMyCoords(view2, rect2);
        int max = Math.max(this.row.getHeight(), this.scroll.getHeight() - dp(80));
        int dp = rect2.top - dp(8);
        if (rect.bottom - dp > max) {
            dp = rect.top - dp(56);
        }
        int max2 = Math.max(0, Math.min(Math.max(0, (this.scroll.getChildAt(0).getHeight() - this.scroll.getHeight()) + this.scroll.getPaddingTop() + this.scroll.getPaddingBottom()), dp));
        int scrollY = this.scroll.getScrollY();
        if (scrollY == max2 || !ValueAnimator.areAnimatorsEnabled()) {
            this.scroll.scrollTo(0, max2);
            highlight();
            return;
        }
        ValueAnimator ofInt = ValueAnimator.ofInt(scrollY, max2);
        this.animator = ofInt;
        ofInt.setDuration(SCROLL_DURATION);
        this.animator.setInterpolator(new DecelerateInterpolator());
        this.animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: kr.co.pocketledger.SavedEntryFeedback$$ExternalSyntheticLambda3
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                SavedEntryFeedback.this.lambda$reveal$0(valueAnimator);
            }
        });
        this.animator.addListener(new AnimatorListenerAdapter() { // from class: kr.co.pocketledger.SavedEntryFeedback.2
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                SavedEntryFeedback.this.animator = null;
                SavedEntryFeedback.this.highlight();
            }
        });
        this.animator.start();
    }

    void cancel() {
        removeLayout();
        ScrollView scrollView = this.scroll;
        if (scrollView != null) {
            scrollView.removeCallbacks(this.reveal);
        }
        ValueAnimator valueAnimator = this.animator;
        if (valueAnimator != null) {
            this.animator = null;
            valueAnimator.removeAllListeners();
            valueAnimator.removeAllUpdateListeners();
            valueAnimator.cancel();
        }
        View view = this.row;
        if (view != null) {
            view.removeCallbacks(this.clear);
            this.row.removeOnAttachStateChangeListener(this.attachment);
            if (this.overlay != null && this.row.getForeground() == this.overlay) {
                this.row.setForeground(this.previousForeground);
            }
        }
        this.row = null;
        this.scroll = null;
        this.revealed = null;
        this.overlay = null;
        this.previousForeground = null;
    }

    void show(ScrollView scrollView, View view, int i, Runnable runnable) {
        if (this.row == view) {
            return;
        }
        cancel();
        this.scroll = scrollView;
        this.row = view;
        this.color = i;
        this.revealed = runnable;
        view.addOnAttachStateChangeListener(this.attachment);
        scrollView.getViewTreeObserver().addOnGlobalLayoutListener(this.layout);
        scrollView.post(this.reveal);
    }
}
