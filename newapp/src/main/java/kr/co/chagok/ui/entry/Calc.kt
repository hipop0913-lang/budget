package kr.co.chagok.ui.entry

import kr.co.chagok.ui.common.num

/**
 * 금액 칸 계산기.
 * 식은 "12000+3500*2" 처럼 숫자와 + - * / 로만 저장한다. 0.56.0 부터 소수점도 (예산 × 0.8 같은 계산, 소수 둘째 자리까지).
 * 곱하기·나누기를 먼저 계산하고, 결과는 원 단위에서 반올림한다.
 */
object Calc {
    const val MAX = 999_999_999_999L
    private val OPS = setOf('+', '-', '*', '/')

    /** 계산이 필요한 식인지 (연산자나 소수점이 있음) */
    fun hasOp(expr: String): Boolean = expr.any { it in OPS || it == '.' }

    /** 소수점 아래로 칠 수 있는 자릿수 */
    const val DECIMALS = 2

    /** 키 하나를 눌렀을 때 다음 식 */
    fun press(cur: String, key: String): String = when (key) {
        "C" -> ""
        "⌫" -> cur.dropLast(1)
        "+", "-", "*", "/" -> when {
            cur.isEmpty() -> cur
            cur.last() in OPS -> cur.dropLast(1) + key
            else -> cur + key
        }
        "=" -> eval(cur)?.toString() ?: cur
        "." -> {
            val head = cur.dropLastWhile { it.isDigit() || it == '.' }
            val last = cur.substring(head.length)
            when {
                '.' in last -> cur // 한 숫자에 점은 하나
                last.isEmpty() -> cur + "0."
                else -> cur + "."
            }
        }
        else -> { // 숫자, 00
            val head = cur.dropLastWhile { it.isDigit() || it == '.' }
            val last = cur.substring(head.length)
            val dot = last.indexOf('.')
            if (dot >= 0) {
                // 소수점 아래는 그대로 붙이되 자릿수까지만
                val frac = last.substring(dot + 1) + key
                if (frac.length > DECIMALS) cur else head + last.substring(0, dot + 1) + frac
            } else {
                val next = (last + key).trimStart('0')
                if (next.length > 12) cur else head + next
            }
        }
    }

    /** 식 계산. 결과가 1원 미만이거나 너무 크면 null */
    fun eval(expr: String): Long? {
        val e = expr.trimEnd { it in OPS }
        if (e.isEmpty()) return null
        val nums = ArrayList<Double>()
        val ops = ArrayList<Char>()
        val sb = StringBuilder()
        for (ch in e) {
            if (ch.isDigit() || ch == '.') sb.append(ch)
            else if (ch in OPS) {
                if (sb.isEmpty()) return null
                nums += sb.toString().toDoubleOrNull() ?: return null; sb.clear(); ops += ch
            } else return null
        }
        if (sb.isEmpty()) return null
        nums += sb.toString().toDoubleOrNull() ?: return null
        // 곱하기·나누기 먼저
        val n2 = ArrayList<Double>(); val o2 = ArrayList<Char>()
        n2 += nums[0]
        for (i in ops.indices) {
            when (ops[i]) {
                '*' -> n2[n2.size - 1] = n2.last() * nums[i + 1]
                '/' -> { if (nums[i + 1] == 0.0) return null; n2[n2.size - 1] = n2.last() / nums[i + 1] }
                else -> { o2 += ops[i]; n2 += nums[i + 1] }
            }
        }
        var r = n2[0]
        for (i in o2.indices) r = if (o2[i] == '+') r + n2[i + 1] else r - n2[i + 1]
        val v = Math.round(r)
        return if (v in 1..MAX) v else null
    }

    /** 화면용: 12,000 ＋ 3,500 × 2 */
    fun pretty(expr: String): String {
        val out = StringBuilder()
        val sb = StringBuilder()
        fun flush() {
            if (sb.isEmpty()) return
            val t = sb.toString(); val dot = t.indexOf('.')
            if (dot < 0) out.append(num(t.toLong()))
            else out.append(num(t.substring(0, dot).toLongOrNull() ?: 0)).append(t.substring(dot)) // 0.8 · 12.
            sb.clear()
        }
        for (ch in expr) {
            if (ch.isDigit() || ch == '.') sb.append(ch) else {
                flush()
                out.append(when (ch) { '+' -> " + "; '-' -> " − "; '*' -> " × "; else -> " ÷ " })
            }
        }
        flush()
        return out.toString()
    }
}
