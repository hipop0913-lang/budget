package kr.co.pocketledger;

import android.app.Application;

/* loaded from: classes.dex */
public final class LedgerApplication extends Application {
    @Override // android.app.Application, android.content.ComponentCallbacks2
    public void onTrimMemory(int i) {
        super.onTrimMemory(i);
        if (i >= 20) {
            AppLock.unlocked = false;
        }
    }
}
