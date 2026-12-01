package kr.co.chagok.ui.entry

import kr.co.chagok.ui.common.num

/**
 * 금액 칸 계산기.
 * 식은 "12000+3500*2" 처럼 숫자와 + - * / 로만 저장한다.
 * 곱하기·나누기를 먼저 계산하고, 나누기는 원 단위에서 반올림한다.
 */
object Calc {
    const val MAX = 999_999_999_999L
    private val OPS = setOf('+', '-', '*', '/')

    fun hasOp(expr: String): Boolean = expr.any { it in OPS }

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
        else -> { // 숫자, 00
            val head = cur.dropLastWhile { it.isDigit() }
            val last = cur.substring(head.length)
            val next = (last + key).trimStart('0')
            if (next.length > 12) cur else head + next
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
            if (ch.isDigit()) sb.append(ch)
            else if (ch in OPS) {
                if (sb.isEmpty()) return null
                nums += sb.toString().toDouble(); sb.clear(); ops += ch
            } else return null
        }
        if (sb.isEmpty()) return null
        nums += sb.toString().toDouble()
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
        fun flush() { if (sb.isNotEmpty()) { out.append(num(sb.toString().toLong())); sb.clear() } }
        for (ch in expr) {
            if (ch.isDigit()) sb.append(ch) else {
                flush()
                out.append(when (ch) { '+' -> " + "; '-' -> " − "; '*' -> " × "; else -> " ÷ " })
            }
        }
        flush()
        return out.toString()
    }
}
