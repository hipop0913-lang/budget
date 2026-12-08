package kr.co.pocketledger;

import android.icu.text.BreakIterator;
import java.util.Locale;

/* loaded from: classes.dex */
final class CategoryNames {

    static final class Parsed {
        final String icon;
        final String name;

        Parsed(String str, String str2) {
            this.name = str;
            this.icon = str2;
        }
    }

    CategoryNames() {
    }

    static Parsed parse(String str) {
        String str2 = "";
        String trim = str == null ? "" : str.trim();
        if (!trim.isEmpty()) {
            BreakIterator characterInstance = BreakIterator.getCharacterInstance(Locale.KOREA);
            characterInstance.setText(trim);
            int next = characterInstance.next();
            if (next != -1) {
                int codePointAt = trim.codePointAt(0);
                if (Character.getType(codePointAt) == 28 || codePointAt >= 126976) {
                    str2 = trim.substring(0, next);
                    trim = trim.substring(next).trim();
                }
            }
        }
        if (trim.isEmpty() || trim.codePointCount(0, trim.length()) > 20 || trim.contains("›")) {
            throw new IllegalArgumentException("분류 이름은 1~20자로 입력하세요");
        }
        return new Parsed(trim, str2);
    }
}
