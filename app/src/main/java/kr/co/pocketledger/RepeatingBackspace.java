package kr.co.pocketledger;

import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import java.util.function.BooleanSupplier;

/* loaded from: classes.dex */
final class RepeatingBackspace implements View.OnTouchListener, View.OnAttachStateChangeListener {
    static final long INTERVAL = 80;
    private boolean again;
    private boolean holding;
    private final Button key;
    private final Runnable start;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable repeat = new Runnable() { // from class: kr.co.pocketledger.RepeatingBackspace.1
        @Override // java.lang.Runnable
        public void run() {
            if (!RepeatingBackspace.this.active() || !RepeatingBackspace.this.click()) {
                RepeatingBackspace.this.cancel();
            } else if (RepeatingBackspace.this.active()) {
                RepeatingBackspace.this.handler.postDelayed(this, RepeatingBackspace.INTERVAL);
            }
        }
    };

    RepeatingBackspace(final Button button, final BooleanSupplier booleanSupplier) {
        this.key = button;
        this.start = new Runnable() { // from class: kr.co.pocketledger.RepeatingBackspace$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                RepeatingBackspace.this.lambda$new$0(button);
            }
        };
        button.setOnClickListener(new View.OnClickListener() { // from class: kr.co.pocketledger.RepeatingBackspace$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                RepeatingBackspace.this.lambda$new$1(booleanSupplier, view);
            }
        });
        button.setOnTouchListener(this);
        button.addOnAttachStateChangeListener(this);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean active() {
        return this.holding && this.key.isPressed() && this.key.isEnabled() && this.key.isShown();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public boolean click() {
        this.again = false;
        this.key.performClick();
        return this.again;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(Button button) {
        if (!active()) {
            cancel();
        } else {
            button.performHapticFeedback(0);
            this.repeat.run();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1(BooleanSupplier booleanSupplier, View view) {
        this.again = booleanSupplier.getAsBoolean();
    }

    void cancel() {
        this.holding = false;
        this.handler.removeCallbacks(this.start);
        this.handler.removeCallbacks(this.repeat);
        this.key.setPressed(false);
        if (this.key.getParent() != null) {
            this.key.getParent().requestDisallowInterceptTouchEvent(false);
        }
    }

    @Override // android.view.View.OnTouchListener
    public boolean onTouch(View view, MotionEvent motionEvent) {
        if (motionEvent.getActionMasked() == 0) {
            cancel();
            if (!this.key.isEnabled()) {
                return false;
            }
            this.holding = true;
            this.key.setPressed(true);
            if (this.key.getParent() != null) {
                this.key.getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (click() && active()) {
                this.handler.postDelayed(this.start, ViewConfiguration.getLongPressTimeout());
            } else {
                cancel();
            }
            return true;
        }
        if (motionEvent.getPointerCount() != 1) {
            cancel();
            return true;
        }
        int actionMasked = motionEvent.getActionMasked();
        if (actionMasked == 2) {
            float f = -ViewConfiguration.get(this.key.getContext()).getScaledTouchSlop();
            if (motionEvent.getX() < f || motionEvent.getY() < f || motionEvent.getX() >= this.key.getWidth() - f || motionEvent.getY() >= this.key.getHeight() - f) {
                cancel();
            }
        } else if (actionMasked == 1 || actionMasked == 3 || actionMasked == 4) {
            cancel();
        }
        return true;
    }

    @Override // android.view.View.OnAttachStateChangeListener
    public void onViewAttachedToWindow(View view) {
    }

    @Override // android.view.View.OnAttachStateChangeListener
    public void onViewDetachedFromWindow(View view) {
        cancel();
    }
}
