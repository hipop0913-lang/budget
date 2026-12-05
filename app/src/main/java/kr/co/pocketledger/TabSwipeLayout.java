package kr.co.pocketledger;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

/* loaded from: classes.dex */
final class TabSwipeLayout extends FrameLayout {
    private View adjacent;
    private ValueAnimator animator;
    private boolean blocked;
    private float downX;
    private float downY;
    private boolean dragging;
    private final Listener listener;
    private final Preview preview;
    private boolean settling;
    private int side;
    private final float slop;

    interface Listener {
        void move(int i);
    }

    interface Preview {
        View create(int i);
    }

    public TabSwipeLayout(final Context context) {
        this(context, new Listener() { // from class: kr.co.pocketledger.TabSwipeLayout$$ExternalSyntheticLambda1
            @Override // kr.co.pocketledger.TabSwipeLayout.Listener
            public final void move(int i) {
                TabSwipeLayout.lambda$new$0(i);
            }
        }, new Preview() { // from class: kr.co.pocketledger.TabSwipeLayout$$ExternalSyntheticLambda2
            @Override // kr.co.pocketledger.TabSwipeLayout.Preview
            public final View create(int i) {
                return TabSwipeLayout.lambda$new$1(context, i);
            }
        });
    }

    TabSwipeLayout(Context context, Listener listener, Preview preview) {
        super(context);
        this.listener = listener;
        this.preview = preview;
        this.slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClipChildren(true);
    }

    private void finish(final boolean z) {
        if (this.adjacent == null) {
            reset();
            return;
        }
        this.settling = true;
        final int i = this.side;
        ValueAnimator ofFloat = ValueAnimator.ofFloat(getChildAt(0).getTranslationX(), z ? (-this.side) * getWidth() : 0.0f);
        this.animator = ofFloat;
        ofFloat.setDuration(220L);
        this.animator.setInterpolator(new DecelerateInterpolator());
        this.animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: kr.co.pocketledger.TabSwipeLayout$$ExternalSyntheticLambda0
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                TabSwipeLayout.this.lambda$finish$2(valueAnimator);
            }
        });
        this.animator.addListener(new AnimatorListenerAdapter() { // from class: kr.co.pocketledger.TabSwipeLayout.1
            private boolean cancelled;

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationCancel(Animator animator) {
                this.cancelled = true;
            }

            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                TabSwipeLayout.this.reset();
                if (!z || this.cancelled) {
                    return;
                }
                TabSwipeLayout.this.listener.move(i);
            }
        });
        this.animator.start();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$finish$2(ValueAnimator valueAnimator) {
        position(((Float) valueAnimator.getAnimatedValue()).floatValue());
    }

    static /* synthetic */ void lambda$new$0(int i) {
    }

    static /* synthetic */ View lambda$new$1(Context context, int i) {
        return new View(context);
    }

    private void position(float f) {
        if (getChildCount() == 0 || getWidth() == 0) {
            return;
        }
        int i = f == 0.0f ? this.side : f < 0.0f ? 1 : -1;
        View view = this.adjacent;
        if (view == null || i != this.side) {
            if (view != null) {
                removeView(view);
            }
            this.side = i;
            View create = this.preview.create(i);
            this.adjacent = create;
            addView(create, new FrameLayout.LayoutParams(-1, -1));
            this.adjacent.measure(View.MeasureSpec.makeMeasureSpec(getWidth(), 1073741824), View.MeasureSpec.makeMeasureSpec(getHeight(), 1073741824));
            this.adjacent.layout(0, 0, getWidth(), getHeight());
        }
        getChildAt(0).setTranslationX(f);
        this.adjacent.setTranslationX(f + (this.side * getWidth()));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void reset() {
        if (getChildCount() > 0) {
            getChildAt(0).setTranslationX(0.0f);
        }
        View view = this.adjacent;
        if (view != null) {
            removeView(view);
        }
        this.adjacent = null;
        this.settling = false;
        this.dragging = false;
    }

    private void track(MotionEvent motionEvent) {
        if (motionEvent.getActionMasked() == 0) {
            this.downX = motionEvent.getX();
            this.downY = motionEvent.getY();
            this.dragging = false;
            this.blocked = false;
            return;
        }
        if (motionEvent.getPointerCount() > 1 || motionEvent.getActionMasked() == 5) {
            this.blocked = true;
            return;
        }
        if (motionEvent.getActionMasked() != 2 || this.blocked || this.dragging) {
            return;
        }
        float abs = Math.abs(motionEvent.getX() - this.downX);
        float abs2 = Math.abs(motionEvent.getY() - this.downY);
        float f = this.slop;
        if (abs2 > f && abs2 >= abs) {
            this.blocked = true;
        } else {
            if (abs <= f * 2.0f || abs <= abs2 * 1.5f) {
                return;
            }
            this.dragging = true;
        }
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        ValueAnimator valueAnimator = this.animator;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        reset();
        super.onDetachedFromWindow();
    }

    @Override // android.view.ViewGroup
    public boolean onInterceptTouchEvent(MotionEvent motionEvent) {
        if (!isEnabled()) {
            return false;
        }
        if (this.settling) {
            return true;
        }
        track(motionEvent);
        if (this.dragging && !this.blocked && motionEvent.getActionMasked() == 2) {
            position(Math.max(-getWidth(), Math.min(getWidth(), motionEvent.getX() - this.downX)));
        }
        return this.dragging && !this.blocked;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        boolean z = false;
        if (!isEnabled()) {
            return false;
        }
        if (this.settling) {
            return true;
        }
        track(motionEvent);
        float x = motionEvent.getX() - this.downX;
        float y = motionEvent.getY() - this.downY;
        if (motionEvent.getActionMasked() == 2 && this.dragging && !this.blocked) {
            position(Math.max(-getWidth(), Math.min(getWidth(), x)));
        }
        if (motionEvent.getActionMasked() == 1) {
            boolean z2 = !this.dragging && !this.blocked && Math.abs(x) < this.slop && Math.abs(y) < this.slop;
            if (this.dragging && !this.blocked && Math.abs(x) >= Math.max(this.slop * 2.0f, getWidth() * 0.22f) && Math.abs(x) > Math.abs(y) * 1.5f) {
                z = true;
            }
            this.blocked = true;
            if (this.adjacent != null) {
                finish(z);
            } else if (z2) {
                performClick();
            }
        } else if (motionEvent.getActionMasked() == 3) {
            this.blocked = true;
            finish(false);
        }
        return true;
    }

    @Override // android.view.View
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
