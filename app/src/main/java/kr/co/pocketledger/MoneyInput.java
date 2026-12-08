package kr.co.pocketledger;

import android.text.Editable;
import android.text.InputFilter;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.widget.EditText;

/* loaded from: classes.dex */
final class MoneyInput {
    private MoneyInput() {
    }

    static void attach(EditText editText, boolean z) {
        attach(editText, z, false);
    }

    static void attach(final EditText editText, final boolean z, final boolean z2) {
        editText.setKeyListener(DigitsKeyListener.getInstance(z ? z2 ? "0123456789,-원" : "0123456789,-" : z2 ? "0123456789,원" : "0123456789,"));
        editText.setRawInputType((z ? 4096 : 0) | 2);
        editText.setFilters(new InputFilter[]{new InputFilter() { // from class: kr.co.pocketledger.MoneyInput$$ExternalSyntheticLambda0
            @Override // android.text.InputFilter
            public final CharSequence filter(CharSequence charSequence, int i, int i2, Spanned spanned, int i3, int i4) {
                return MoneyInput.lambda$attach$0(charSequence, i, i2, spanned, i3, i4);
            }
        }});
        editText.addTextChangedListener(new TextWatcher() { // from class: kr.co.pocketledger.MoneyInput.1
            int added;
            int changeStart;
            String old = "";
            int removed;
            boolean updating;

            @Override // android.text.TextWatcher
            public void afterTextChanged(Editable editable) {
                int i;
                if (this.updating) {
                    return;
                }
                String obj = editable.toString();
                int selectionStart = editText.getSelectionStart();
                int selectionEnd = editText.getSelectionEnd();
                if (selectionStart < 0) {
                    selectionStart = obj.length();
                }
                if (selectionEnd < 0) {
                    selectionEnd = selectionStart;
                }
                boolean z3 = true;
                if (this.removed == 1 && this.added == 0 && (i = this.changeStart) > 0 && i < this.old.length() && this.old.charAt(this.changeStart) == ',' && this.changeStart <= obj.length()) {
                    obj = obj.substring(0, this.changeStart - 1) + obj.substring(this.changeStart);
                    selectionStart = Math.max(0, selectionStart - 1);
                    selectionEnd = Math.max(0, selectionEnd - 1);
                }
                int count = MoneyInput.count(obj, 0, Math.min(selectionStart, obj.length()));
                int count2 = MoneyInput.count(obj, 0, Math.min(selectionEnd, obj.length()));
                boolean z4 = z && obj.startsWith("-");
                StringBuilder sb = new StringBuilder();
                for (int i2 = 0; i2 < obj.length(); i2++) {
                    if (Character.isDigit(obj.charAt(i2))) {
                        sb.append(obj.charAt(i2));
                    }
                }
                int i3 = 0;
                while (i3 < sb.length() - 1 && sb.charAt(i3) == '0') {
                    i3++;
                }
                String substring = sb.substring(i3);
                StringBuilder sb2 = new StringBuilder();
                if (z4) {
                    sb2.append('-');
                }
                for (int i4 = 0; i4 < substring.length(); i4++) {
                    if (i4 > 0 && (substring.length() - i4) % 3 == 0) {
                        sb2.append(',');
                    }
                    sb2.append(substring.charAt(i4));
                }
                if (z2 && !substring.isEmpty()) {
                    sb2.append("원");
                }
                String sb3 = sb2.toString();
                if (sb3.contentEquals(editable)) {
                    return;
                }
                this.updating = true;
                try {
                    editable.replace(0, editable.length(), sb3);
                    EditText editText2 = editText;
                    int position = MoneyInput.position(sb3, Math.max(0, count - i3), z4 && selectionStart > 0);
                    int max = Math.max(0, count2 - i3);
                    if (!z4 || selectionEnd <= 0) {
                        z3 = false;
                    }
                    editText2.setSelection(position, MoneyInput.position(sb3, max, z3));
                } finally {
                    this.updating = false;
                }
            }

            @Override // android.text.TextWatcher
            public void beforeTextChanged(CharSequence charSequence, int i, int i2, int i3) {
                if (this.updating) {
                    return;
                }
                this.old = charSequence.toString();
            }

            @Override // android.text.TextWatcher
            public void onTextChanged(CharSequence charSequence, int i, int i2, int i3) {
                if (this.updating) {
                    return;
                }
                this.changeStart = i;
                this.removed = i2;
                this.added = i3;
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static int count(CharSequence charSequence, int i, int i2) {
        int i3 = 0;
        while (i < i2) {
            if (Character.isDigit(charSequence.charAt(i))) {
                i3++;
            }
            i++;
        }
        return i3;
    }

    static void key(EditText editText, String str) {
        int selectionStart = editText.getSelectionStart();
        int selectionEnd = editText.getSelectionEnd();
        if (selectionStart < 0) {
            selectionStart = editText.length();
        }
        if (selectionEnd < 0) {
            selectionEnd = selectionStart;
        }
        if (selectionStart > selectionEnd) {
            int i = selectionEnd;
            selectionEnd = selectionStart;
            selectionStart = i;
        }
        String obj = editText.getText().toString();
        int length = obj.endsWith("원") ? obj.length() - 1 : obj.length();
        int min = Math.min(selectionStart, length);
        int min2 = Math.min(selectionEnd, length);
        if (str.equals("⌫")) {
            if (min == min2) {
                while (min > 0 && obj.charAt(min - 1) == ',') {
                    min--;
                }
                if (min == 0) {
                    return;
                }
                min--;
            } else if (min2 - min == 1 && obj.charAt(min) == ',' && min > 0) {
                min--;
            }
            str = "";
        }
        String str2 = obj.substring(0, min) + str + obj.substring(min2);
        if (count(str2, 0, str2.length()) > 12) {
            return;
        }
        int count = count(str2, 0, str.length() + min);
        String replace = raw(str2).replace("-", "");
        int i2 = 0;
        while (i2 < replace.length() - 1 && replace.charAt(i2) == '0') {
            i2++;
        }
        editText.getText().replace(min, min2, str);
        editText.setSelection(position(editText.getText().toString(), Math.max(0, count - i2), str2.startsWith("-") && min + str.length() > 0));
    }

    static /* synthetic */ CharSequence lambda$attach$0(CharSequence charSequence, int i, int i2, Spanned spanned, int i3, int i4) {
        if (count(spanned, 0, i3) + count(spanned, i4, spanned.length()) + count(charSequence, i, i2) > 12) {
            return "";
        }
        return null;
    }

    static long number(CharSequence charSequence) {
        return Long.parseLong(raw(charSequence));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static int position(String str, int i, boolean z) {
        if (i == 0) {
            return (z && str.startsWith("-")) ? 1 : 0;
        }
        int i2 = 0;
        for (int i3 = 0; i3 < str.length(); i3++) {
            if (Character.isDigit(str.charAt(i3)) && (i2 = i2 + 1) == i) {
                return i3 + 1;
            }
        }
        return str.length();
    }

    static String raw(CharSequence charSequence) {
        return charSequence.toString().replace(",", "").replace("원", "").trim();
    }
}
