package kr.co.pocketledger;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

/* loaded from: classes.dex */
final class ReceiptViewer extends LedgerScreen {

    private static final class ZoomImage extends ImageView {
        private float lastX;
        private float lastY;
        private final ScaleGestureDetector pinch;
        private float scale;
        private final GestureDetector tap;

        ZoomImage(Context context) {
            super(context);
            this.scale = 1.0f;
            setScaleType(ImageView.ScaleType.FIT_CENTER);
            this.pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() { // from class: kr.co.pocketledger.ReceiptViewer.ZoomImage.1
                @Override // android.view.ScaleGestureDetector.SimpleOnScaleGestureListener, android.view.ScaleGestureDetector.OnScaleGestureListener
                public boolean onScale(ScaleGestureDetector scaleGestureDetector) {
                    ZoomImage zoomImage = ZoomImage.this;
                    zoomImage.scale = Math.max(1.0f, Math.min(5.0f, zoomImage.scale * scaleGestureDetector.getScaleFactor()));
                    ZoomImage zoomImage2 = ZoomImage.this;
                    zoomImage2.setScaleX(zoomImage2.scale);
                    ZoomImage zoomImage3 = ZoomImage.this;
                    zoomImage3.setScaleY(zoomImage3.scale);
                    ZoomImage.this.clamp();
                    return true;
                }
            });
            this.tap = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() { // from class: kr.co.pocketledger.ReceiptViewer.ZoomImage.2
                @Override // android.view.GestureDetector.SimpleOnGestureListener, android.view.GestureDetector.OnDoubleTapListener
                public boolean onDoubleTap(MotionEvent motionEvent) {
                    ZoomImage zoomImage = ZoomImage.this;
                    zoomImage.scale = zoomImage.scale <= 1.0f ? 2.0f : 1.0f;
                    ZoomImage zoomImage2 = ZoomImage.this;
                    zoomImage2.setScaleX(zoomImage2.scale);
                    ZoomImage zoomImage3 = ZoomImage.this;
                    zoomImage3.setScaleY(zoomImage3.scale);
                    ZoomImage.this.setTranslationX(0.0f);
                    ZoomImage.this.setTranslationY(0.0f);
                    return true;
                }

                @Override // android.view.GestureDetector.SimpleOnGestureListener, android.view.GestureDetector.OnGestureListener
                public boolean onDown(MotionEvent motionEvent) {
                    return true;
                }
            });
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void clamp() {
            float width = (getWidth() * (this.scale - 1.0f)) / 2.0f;
            float height = (getHeight() * (this.scale - 1.0f)) / 2.0f;
            setTranslationX(Math.max(-width, Math.min(width, getTranslationX())));
            setTranslationY(Math.max(-height, Math.min(height, getTranslationY())));
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            this.pinch.onTouchEvent(motionEvent);
            this.tap.onTouchEvent(motionEvent);
            boolean track = motionEvent.getActionMasked() == 0;
            if (!track && motionEvent.getActionMasked() == 2 && motionEvent.getPointerCount() == 1 && !this.pinch.isInProgress()) {
                if (this.scale > 1.0f) {
                    setTranslationX((getTranslationX() + motionEvent.getRawX()) - this.lastX);
                    setTranslationY((getTranslationY() + motionEvent.getRawY()) - this.lastY);
                    clamp();
                }
                track = true;
            }
            if (track) {
                this.lastX = motionEvent.getRawX();
                this.lastY = motionEvent.getRawY();
            }
            if (motionEvent.getActionMasked() == 1) {
                performClick();
            }
            return true;
        }

        @Override // android.view.View
        public boolean performClick() {
            return super.performClick();
        }
    }

    ReceiptViewer(final Activity activity, String str) {
        super(activity);
        this.root.setBackgroundColor(-16777216);
        final Uri parse = Uri.parse(str);
        LinearLayout row = row();
        Button button = button("‹", new Runnable() { // from class: kr.co.pocketledger.ReceiptViewer$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                ReceiptViewer.this.dismiss();
            }
        });
        button.setTextColor(-1);
        button.setTextSize(30.0f);
        button.setContentDescription("영수증 닫기");
        row.addView(button, new LinearLayout.LayoutParams(dp(48), dp(48)));
        row.addView(text("영수증", 16, -1), new LinearLayout.LayoutParams(0, -2, 1.0f));
        Button button2 = button("", new Runnable() { // from class: kr.co.pocketledger.ReceiptViewer$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                ReceiptViewer.lambda$new$0(activity, parse);
            }
        });
        button2.setPadding(0, 0, 0, 0);
        button2.setForeground(activity.getDrawable(R.drawable.ic_receipt_download));
        button2.setForegroundGravity(17);
        button2.setStateListAnimator(null);
        button2.setContentDescription("영수증 사진 저장");
        row.addView(button2, new LinearLayout.LayoutParams(dp(48), dp(48)));
        this.root.addView(row);
        ZoomImage zoomImage = new ZoomImage(activity);
        zoomImage.setContentDescription("첨부 영수증 전체 화면, 두 손가락으로 확대");
        try {
            zoomImage.setImageBitmap(ReceiptImages.load(activity, parse, 2048));
        } catch (Exception unused) {
            button2.setEnabled(false);
            failure("사진을 열 수 없습니다. 다시 첨부해주세요.");
        }
        FrameLayout frameLayout = new FrameLayout(activity);
        frameLayout.setClipChildren(true);
        frameLayout.addView(zoomImage, new FrameLayout.LayoutParams(-1, -1));
        this.root.addView(frameLayout, new LinearLayout.LayoutParams(-1, 0, 1.0f));
    }

    static /* synthetic */ void lambda$new$0(Activity activity, Uri uri) {
        if (activity instanceof MainActivity) {
            ((MainActivity) activity).exportReceipt(uri);
        }
    }
}
