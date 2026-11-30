package kr.co.pocketledger;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.util.Base64;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/* loaded from: classes.dex */
final class AppLock {
    private static WeakReference<LedgerScreen> showing = new WeakReference<>(null);
    static boolean unlocked;

    AppLock() {
    }

    static boolean enabled(Context context) {
        return !AppSettings.value(context, "lock_hash", "").isEmpty();
    }

    static void enforce(final Activity activity) {
        if (enabled(activity)) {
            activity.getWindow().addFlags(8192);
        } else {
            activity.getWindow().clearFlags(8192);
        }
        if (!enabled(activity) || unlocked) {
            return;
        }
        LedgerScreen ledgerScreen = showing.get();
        if (ledgerScreen != null && ledgerScreen.activity == activity && ledgerScreen.isShowing()) {
            return;
        }
        final LedgerScreen ledgerScreen2 = new LedgerScreen(activity);
        showing = new WeakReference<>(ledgerScreen2);
        ledgerScreen2.setCancelable(false);
        ledgerScreen2.root.setPadding(ledgerScreen2.dp(24), ledgerScreen2.dp(80), ledgerScreen2.dp(24), 0);
        ledgerScreen2.root.addView(ledgerScreen2.text("차곡 가계부 잠금", 22, ledgerScreen2.colors.ink));
        final EditText editText = new EditText(activity);
        editText.setInputType(18);
        editText.setHint("비밀번호");
        editText.setContentDescription("잠금 비밀번호");
        ledgerScreen2.root.addView(editText);
        ledgerScreen2.root.addView(ledgerScreen2.button("잠금 해제", new Runnable() { // from class: kr.co.pocketledger.AppLock$$ExternalSyntheticLambda0
            @Override // java.lang.Runnable
            public final void run() {
                AppLock.lambda$enforce$0(activity, editText, ledgerScreen2);
            }
        }), new LinearLayout.LayoutParams(-1, ledgerScreen2.dp(48)));
        ledgerScreen2.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: kr.co.pocketledger.AppLock$$ExternalSyntheticLambda1
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                AppLock.lambda$enforce$1(ledgerScreen2, dialogInterface);
            }
        });
        ledgerScreen2.show();
        ledgerScreen2.keyboard(editText);
    }

    static String hash(String str, byte[] bArr) {
        try {
            return Base64.encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(str.toCharArray(), bArr, 100000, 256)).getEncoded(), 2);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static /* synthetic */ void lambda$enforce$0(Activity activity, EditText editText, LedgerScreen ledgerScreen) {
        if (!matches(activity, editText.getText().toString())) {
            editText.setError("비밀번호를 확인해주세요");
        } else {
            unlocked = true;
            ledgerScreen.dismiss();
        }
    }

    static /* synthetic */ void lambda$enforce$1(LedgerScreen ledgerScreen, DialogInterface dialogInterface) {
        if (showing.get() == ledgerScreen) {
            showing.clear();
        }
    }

    static boolean matches(Context context, String str) {
        try {
            return MessageDigest.isEqual(hash(str, Base64.decode(AppSettings.value(context, "lock_salt", ""), 2)).getBytes(StandardCharsets.UTF_8), AppSettings.value(context, "lock_hash", "").getBytes(StandardCharsets.UTF_8));
        } catch (Exception unused) {
            return false;
        }
    }

    static void set(Context context, String str) {
        if (!str.matches("[0-9]{4,12}")) {
            throw new IllegalArgumentException("비밀번호는 숫자 4~12자리입니다");
        }
        byte[] bArr = new byte[16];
        new SecureRandom().nextBytes(bArr);
        AppSettings.prefs(context).edit().putString("lock_salt", Base64.encodeToString(bArr, 2)).putString("lock_hash", hash(str, bArr)).apply();
        unlocked = true;
    }
}
