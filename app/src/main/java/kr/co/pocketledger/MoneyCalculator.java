package kr.co.pocketledger;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/* loaded from: classes.dex */
final class MoneyCalculator {
    MoneyCalculator() {
    }

    static long evaluate(String str) {
        String replace = str.replace(" ", "").replace((char) 8722, '-').replace((char) 215, '*').replace((char) 247, '/');
        if (replace.isEmpty() || replace.length() > 120) {
            throw new IllegalArgumentException("계산식을 확인해주세요");
        }
        try {
            BigDecimal bigDecimal = BigDecimal.ZERO;
            BigDecimal bigDecimal2 = null;
            int i = 0;
            int i2 = 0;
            char c = '+';
            while (i <= replace.length()) {
                char charAt = i == replace.length() ? '#' : replace.charAt(i);
                if ((charAt < '0' || charAt > '9') && charAt != '.') {
                    if (i == i2 || !(i >= replace.length() || charAt == '+' || charAt == '-' || charAt == '*' || charAt == '/')) {
                        throw new IllegalArgumentException("계산식을 확인해주세요");
                    }
                    BigDecimal bigDecimal3 = new BigDecimal(replace.substring(i2, i));
                    if (c == '+') {
                        if (bigDecimal2 != null) {
                            bigDecimal = bigDecimal.add(bigDecimal2);
                        }
                    } else if (c == '-') {
                        if (bigDecimal2 != null) {
                            bigDecimal = bigDecimal.add(bigDecimal2);
                        }
                        bigDecimal3 = bigDecimal3.negate();
                    } else {
                        bigDecimal3 = c == '*' ? bigDecimal2.multiply(bigDecimal3) : bigDecimal2.divide(bigDecimal3, MathContext.DECIMAL128);
                    }
                    i2 = i + 1;
                    c = charAt;
                    bigDecimal2 = bigDecimal3;
                }
                i++;
            }
            BigDecimal scale = bigDecimal.add(bigDecimal2).setScale(0, RoundingMode.HALF_UP);
            if (scale.signum() < 0 || scale.compareTo(new BigDecimal("999999999999")) > 0) {
                throw new IllegalArgumentException("금액 범위를 확인해주세요");
            }
            return scale.longValueExact();
        } catch (ArithmeticException | NumberFormatException unused) {
            throw new IllegalArgumentException("계산식을 확인해주세요");
        }
    }
}
