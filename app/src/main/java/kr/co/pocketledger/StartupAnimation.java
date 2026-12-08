package kr.co.pocketledger;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.window.SplashScreen;
import android.window.SplashScreenView;

/* loaded from: classes.dex */
final class StartupAnimation {
    private final int accessibility;
    private final Activity activity;
    private ValueAnimator animator;
    private final Runnable completed;
    private final View content;
    private boolean finished;
    private final FrameLayout host;
    private final int navigationColor;
    private boolean started;
    private final int statusColor;
    private final int systemFlags;
    final StartupView view;

    StartupAnimation(Activity activity, Runnable runnable) {
        this.activity = activity;
        this.completed = runnable;
        FrameLayout frameLayout = (FrameLayout) activity.findViewById(android.R.id.content);
        this.host = frameLayout;
        View childAt = frameLayout.getChildAt(0);
        this.content = childAt;
        this.accessibility = childAt.getImportantForAccessibility();
        childAt.setImportantForAccessibility(4);
        StartupView startupView = new StartupView(activity);
        this.view = startupView;
        startupView.detached = new Runnable() { // from class: kr.co.pocketledger.StartupAnimation$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                StartupAnimation.this.lambda$new$0();
            }
        };
        Window window = activity.getWindow();
        this.statusColor = window.getStatusBarColor();
        this.navigationColor = window.getNavigationBarColor();
        int systemUiVisibility = window.getDecorView().getSystemUiVisibility();
        this.systemFlags = systemUiVisibility;
        int color = activity.getColor(R.color.startup_background);
        window.setStatusBarColor(color);
        window.setNavigationBarColor(color);
        window.getDecorView().setSystemUiVisibility(systemUiVisibility & (-8209));
        frameLayout.addView(startupView, new FrameLayout.LayoutParams(-1, -1));
        startupView.requestFocus();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void finish(boolean z) {
        if (this.finished) {
            return;
        }
        this.finished = true;
        ValueAnimator valueAnimator = this.animator;
        if (valueAnimator != null) {
            valueAnimator.removeAllListeners();
            this.animator.removeAllUpdateListeners();
            this.animator.cancel();
        }
        this.view.detached = null;
        if (z) {
            this.host.removeView(this.view);
        }
        this.content.setImportantForAccessibility(this.accessibility);
        Window window = this.activity.getWindow();
        window.setStatusBarColor(this.statusColor);
        window.setNavigationBarColor(this.navigationColor);
        window.getDecorView().setSystemUiVisibility(this.systemFlags);
        this.completed.run();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$launch$1(SplashScreenView splashScreenView) {
        splashScreenView.remove();
        this.view.post(new StartupAnimation$$ExternalSyntheticLambda0(this));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0() {
        finish(false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$start$2(ValueAnimator valueAnimator) {
        this.view.setElapsed(Math.round(((Float) valueAnimator.getAnimatedValue()).floatValue() * 2450.0f));
    }

    static boolean shouldShow(Intent intent, Bundle bundle) {
        return bundle == null && intent != null && "android.intent.action.MAIN".equals(intent.getAction()) && intent.hasCategory("android.intent.category.LAUNCHER") && !intent.getBooleanExtra("quick_entry", false) && ValueAnimator.areAnimatorsEnabled();
    }

    void cancel() {
        finish(true);
    }

    void launch() {
        if (Build.VERSION.SDK_INT >= 31) {
            this.activity.getSplashScreen().setOnExitAnimationListener(new SplashScreen.OnExitAnimationListener() { // from class: kr.co.pocketledger.StartupAnimation$$ExternalSyntheticLambda1
                @Override // android.window.SplashScreen.OnExitAnimationListener
                public final void onSplashScreenExit(SplashScreenView splashScreenView) {
                    StartupAnimation.this.lambda$launch$1(splashScreenView);
                }
            });
        } else {
            this.view.post(new StartupAnimation$$ExternalSyntheticLambda0(this));
        }
    }

    void start() {
        if (this.started || this.finished) {
            return;
        }
        this.started = true;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            cancel();
            return;
        }
        ValueAnimator ofFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        this.animator = ofFloat;
        ofFloat.setDuration(2450L);
        this.animator.setInterpolator(new LinearInterpolator());
        this.animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: kr.co.pocketledger.StartupAnimation$$ExternalSyntheticLambda3
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                StartupAnimation.this.lambda$start$2(valueAnimator);
            }
        });
        this.animator.addListener(new AnimatorListenerAdapter() { // from class: kr.co.pocketledger.StartupAnimation.1
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                StartupAnimation.this.finish(true);
            }
        });
        this.animator.start();
    }
}
