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
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/* loaded from: classes.dex */
final class CategoryOrderView extends FrameLayout {
    private static final long MOVE_DURATION = 160;
    private final Map<View, ValueAnimator> animations;
    private final Runnable autoScroll;
    private List<Item> before;
    private final Commit commit;
    private float downX;
    private float downY;
    private Item dragged;
    private float grab;
    private final Runnable hold;
    private final List<Item> items;
    private float lastX;
    private float lastY;
    private final ScrollView scroll;
    private boolean scrollPosted;
    private Item tracking;

    interface Commit {
        boolean move(String str, int i, int i2, List<String> list);
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class Item {
        final View handle;
        final String key;
        final View view;

        Item(String str, View view, View view2) {
            this.key = str;
            this.view = view;
            this.handle = view2;
        }
    }

    CategoryOrderView(Context context, ScrollView scrollView, Commit commit) {
        super(context);
        this.items = new ArrayList();
        this.animations = new IdentityHashMap();
        this.hold = new Runnable() { // from class: kr.co.pocketledger.CategoryOrderView$$ExternalSyntheticLambda2
            @Override // java.lang.Runnable
            public final void run() {
                CategoryOrderView.this.lambda$new$0();
            }
        };
        this.autoScroll = new Runnable() { // from class: kr.co.pocketledger.CategoryOrderView.1
            @Override // java.lang.Runnable
            public void run() {
                int scrollStep;
                CategoryOrderView.this.scrollPosted = false;
                if (CategoryOrderView.this.dragged == null || (scrollStep = CategoryOrderView.this.scrollStep()) == 0) {
                    return;
                }
                int scrollY = CategoryOrderView.this.scroll.getScrollY();
                CategoryOrderView.this.scroll.scrollBy(0, scrollStep);
                if (scrollY != CategoryOrderView.this.scroll.getScrollY()) {
                    CategoryOrderView categoryOrderView = CategoryOrderView.this;
                    categoryOrderView.update(categoryOrderView.lastY);
                    CategoryOrderView.this.scheduleScroll();
                }
            }
        };
        this.scroll = scrollView;
        this.commit = commit;
        setClipChildren(false);
        setClipToPadding(false);
        setContentDescription("분류 순서 목록");
    }

    private void begin(Item item, float f) {
        if (this.dragged != null || item.view.getHeight() == 0) {
            return;
        }
        removeCallbacks(this.hold);
        this.before = new ArrayList(this.items);
        this.dragged = item;
        stop(item.view);
        this.grab = (f - screenTop(this)) - item.view.getY();
        item.view.setElevation(dp(8));
        item.view.bringToFront();
        item.handle.setPressed(false);
        item.handle.performHapticFeedback(0);
        follow(f);
        scheduleScroll();
    }

    private void clearTouch() {
        removeCallbacks(this.hold);
        removeCallbacks(this.autoScroll);
        this.scrollPosted = false;
        this.scroll.requestDisallowInterceptTouchEvent(false);
        Item item = this.tracking;
        if (item != null) {
            item.handle.setPressed(false);
        }
        this.tracking = null;
    }

    private int dp(int i) {
        return Math.round(i * getResources().getDisplayMetrics().density);
    }

    private void finish(boolean z, boolean z2) {
        Item item = this.dragged;
        List<Item> list = this.before;
        ArrayList arrayList = new ArrayList(this.items);
        clearTouch();
        this.dragged = null;
        this.before = null;
        if (item == null) {
            return;
        }
        int indexOf = list.indexOf(item);
        int indexOf2 = arrayList.indexOf(item);
        if (z && indexOf != indexOf2) {
            ArrayList arrayList2 = new ArrayList();
            Iterator<Item> it = list.iterator();
            while (it.hasNext()) {
                arrayList2.add(it.next().key);
            }
            z = this.commit.move(item.key, indexOf, indexOf2, Collections.unmodifiableList(arrayList2));
        }
        if (z) {
            settle(item.view, z2);
        } else {
            reflow(list, z2);
        }
    }

    private void follow(float f) {
        Item item = this.dragged;
        if (item != null) {
            item.view.setTranslationY(((f - screenTop(this)) - this.grab) - this.dragged.view.getTop());
        }
    }

    private boolean inside(float f, float f2) {
        int[] iArr = new int[2];
        this.scroll.getLocationOnScreen(iArr);
        if (f >= iArr[0] && f <= iArr[0] + this.scroll.getWidth()) {
            if (f2 >= iArr[1] && f2 <= iArr[1] + this.scroll.getHeight()) {
                return true;
            }
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$addRow$1(Item item, View view) {
        if (this.tracking == item) {
            begin(item, this.lastY);
            return true;
        }
        view.performClick();
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ boolean lambda$addRow$2(Item item, View view, MotionEvent motionEvent) {
        return touch(item, motionEvent);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0() {
        Item item = this.tracking;
        if (item == null || this.dragged != null) {
            return;
        }
        item.handle.performLongClick();
    }

    private void layoutRows() {
        int i = 0;
        for (Item item : this.items) {
            int measuredHeight = item.view.getMeasuredHeight() + i;
            item.view.layout(0, i, getMeasuredWidth(), measuredHeight);
            i = measuredHeight;
        }
    }

    private void reflow(List<Item> list, boolean z) {
        IdentityHashMap identityHashMap = new IdentityHashMap();
        for (Item item : this.items) {
            identityHashMap.put(item.view, Float.valueOf(item.view.getY()));
        }
        this.items.clear();
        this.items.addAll(list);
        layoutRows();
        for (Item item2 : this.items) {
            if (item2 != this.dragged) {
                item2.view.setTranslationY(((Float) identityHashMap.get(item2.view)).floatValue() - item2.view.getTop());
                settle(item2.view, z);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void scheduleScroll() {
        if (this.scrollPosted || scrollStep() == 0) {
            return;
        }
        this.scrollPosted = true;
        postOnAnimation(this.autoScroll);
    }

    private float screenTop(View view) {
        int[] r0 = new int[2];
        view.getLocationOnScreen(r0);
        return r0[1];
    }

    /* JADX INFO: Access modifiers changed from: private */
    public int scrollStep() {
        if (this.dragged != null && this.scroll.getHeight() != 0) {
            float screenTop = screenTop(this.scroll);
            float height = this.scroll.getHeight() + screenTop;
            float dp = dp(48);
            float f = this.lastY;
            float f2 = screenTop + dp;
            int i = f < f2 ? -1 : f > height - dp ? 1 : 0;
            if (i != 0 && this.scroll.canScrollVertically(i)) {
                return i * Math.max(1, Math.round(dp(12) * Math.min(1.0f, (i < 0 ? f2 - this.lastY : (this.lastY - height) + dp) / dp)));
            }
        }
        return 0;
    }

    private void settle(final View view, boolean z) {
        stop(view);
        float translationY = view.getTranslationY();
        if (!z || !ValueAnimator.areAnimatorsEnabled() || Math.abs(translationY) < 0.1f) {
            view.setTranslationY(0.0f);
            view.setElevation(0.0f);
            return;
        }
        ValueAnimator ofFloat = ValueAnimator.ofFloat(translationY, 0.0f);
        this.animations.put(view, ofFloat);
        ofFloat.setDuration(MOVE_DURATION);
        ofFloat.setInterpolator(new DecelerateInterpolator());
        ofFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: kr.co.pocketledger.CategoryOrderView$$ExternalSyntheticLambda3
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public final void onAnimationUpdate(ValueAnimator valueAnimator) {
                view.setTranslationY(((Float) valueAnimator.getAnimatedValue()).floatValue());
            }
        });
        ofFloat.addListener(new AnimatorListenerAdapter() { // from class: kr.co.pocketledger.CategoryOrderView.2
            @Override // android.animation.AnimatorListenerAdapter, android.animation.Animator.AnimatorListener
            public void onAnimationEnd(Animator animator) {
                if (CategoryOrderView.this.animations.get(view) == animator) {
                    CategoryOrderView.this.animations.remove(view);
                    view.setTranslationY(0.0f);
                    if (CategoryOrderView.this.dragged == null || CategoryOrderView.this.dragged.view != view) {
                        view.setElevation(0.0f);
                    }
                }
            }
        });
        ofFloat.start();
    }

    private void stop(View view) {
        ValueAnimator remove = this.animations.remove(view);
        if (remove != null) {
            remove.removeAllListeners();
            remove.removeAllUpdateListeners();
            remove.cancel();
        }
    }

    private boolean touch(Item item, MotionEvent motionEvent) {
        if (motionEvent.getActionMasked() == 0) {
            cancelDrag();
            this.tracking = item;
            float rawX = motionEvent.getRawX();
            this.lastX = rawX;
            this.downX = rawX;
            float rawY = motionEvent.getRawY();
            this.lastY = rawY;
            this.downY = rawY;
            this.scroll.requestDisallowInterceptTouchEvent(true);
            item.handle.setPressed(true);
            postDelayed(this.hold, ViewConfiguration.getLongPressTimeout());
            return true;
        }
        if (this.tracking != item) {
            return false;
        }
        if (motionEvent.getPointerCount() != 1) {
            finish(false, true);
            return true;
        }
        this.lastX = motionEvent.getRawX();
        this.lastY = motionEvent.getRawY();
        int actionMasked = motionEvent.getActionMasked();
        if (actionMasked == 1) {
            if (this.dragged != null) {
                update(this.lastY);
                finish(inside(this.lastX, this.lastY), true);
            } else {
                clearTouch();
                item.handle.performClick();
            }
            return true;
        }
        if (actionMasked != 2) {
            if (actionMasked != 3) {
                return true;
            }
            finish(false, true);
            return true;
        }
        if (this.dragged == null && Math.hypot(this.lastX - this.downX, this.lastY - this.downY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            begin(item, this.downY);
        }
        if (this.dragged != null) {
            update(this.lastY);
            scheduleScroll();
        }
        return true;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void update(float f) {
        if (this.dragged == null) {
            return;
        }
        float screenTop = ((f - screenTop(this)) - this.grab) + (this.dragged.view.getHeight() / 2.0f);
        Iterator<Item> it = this.items.iterator();
        int i = 0;
        while (it.hasNext()) {
            Item r4 = it.next();
            if (r4 != this.dragged && screenTop > r4.view.getTop() + (r4.view.getHeight() / 2.0f)) {
                i++;
            }
        }
        if (this.items.indexOf(this.dragged) != i) {
            ArrayList arrayList = new ArrayList(this.items);
            arrayList.remove(this.dragged);
            arrayList.add(i, this.dragged);
            reflow(arrayList, true);
        }
        follow(f);
    }

    void addRow(String str, View view, View view2) {
        final Item item = new Item(str, view, view2);
        this.items.add(item);
        addView(view, new FrameLayout.LayoutParams(-1, -2));
        view2.setOnLongClickListener(new View.OnLongClickListener() { // from class: kr.co.pocketledger.CategoryOrderView$$ExternalSyntheticLambda0
            @Override // android.view.View.OnLongClickListener
            public final boolean onLongClick(View view3) {
                boolean lambda$addRow$1;
                lambda$addRow$1 = CategoryOrderView.this.lambda$addRow$1(item, view3);
                return lambda$addRow$1;
            }
        });
        view2.setOnTouchListener(new View.OnTouchListener() { // from class: kr.co.pocketledger.CategoryOrderView$$ExternalSyntheticLambda1
            @Override // android.view.View.OnTouchListener
            public final boolean onTouch(View view3, MotionEvent motionEvent) {
                boolean lambda$addRow$2;
                lambda$addRow$2 = CategoryOrderView.this.lambda$addRow$2(item, view3, motionEvent);
                return lambda$addRow$2;
            }
        });
    }

    void cancelDrag() {
        finish(false, false);
    }

    boolean dragging() {
        return this.dragged != null;
    }

    @Override // android.view.ViewGroup, android.view.View
    protected void onDetachedFromWindow() {
        cancelDrag();
        Iterator it = new ArrayList(this.animations.keySet()).iterator();
        while (it.hasNext()) {
            View view = (View) it.next();
            stop(view);
            view.setTranslationY(0.0f);
            view.setElevation(0.0f);
        }
        super.onDetachedFromWindow();
    }

    @Override // android.widget.FrameLayout, android.view.ViewGroup, android.view.View
    protected void onLayout(boolean z, int i, int i2, int i3, int i4) {
        layoutRows();
        if (this.dragged != null) {
            follow(this.lastY);
        }
    }

    @Override // android.widget.FrameLayout, android.view.View
    protected void onMeasure(int i, int i2) {
        int size = View.MeasureSpec.getSize(i);
        int i3 = 0;
        for (Item item : this.items) {
            item.view.measure(View.MeasureSpec.makeMeasureSpec(size, 1073741824), View.MeasureSpec.makeMeasureSpec(0, 0));
            i3 += item.view.getMeasuredHeight();
        }
        setMeasuredDimension(resolveSize(size, i), resolveSize(i3, i2));
    }

    @Override // android.view.View
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z) {
            return;
        }
        cancelDrag();
    }

    @Override // android.view.View
    protected void onWindowVisibilityChanged(int i) {
        super.onWindowVisibilityChanged(i);
        if (i != 0) {
            cancelDrag();
        }
    }

    List<String> order() {
        ArrayList arrayList = new ArrayList();
        Iterator<Item> it = this.items.iterator();
        while (it.hasNext()) {
            arrayList.add(it.next().key);
        }
        return arrayList;
    }
}
