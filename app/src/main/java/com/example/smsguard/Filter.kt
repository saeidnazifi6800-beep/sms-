package com.example.smsguard

enum class RuleType(val label: String) {
    PREFIX("پیش‌شماره"),
    SENDER("سرشماره/نام"),
    KEYWORD("متن"),
    ALLOW("لیست سفید (متن)")
}

data class Rule(val type: RuleType, val value: String)

object Filter {
    private val fa = "۰۱۲۳۴۵۶۷۸۹"
    private val ar = "٠١٢٣٤٥٦٧٨٩"

    fun norm(s: String): String = buildString {
        for (c in s) append(
            when (val i = fa.indexOf(c).takeIf { it >= 0 } ?: ar.indexOf(c)) {
                in 0..9 -> '0' + i
                else -> c
            }
        )
    }.lowercase().trim()

    fun isSpam(sender: String, body: String, rules: List<Rule>): Boolean {
        val s = norm(sender)
        val sLocal = s.removePrefix("+98").removePrefix("0098")
        val b = norm(body)

        if (rules.any { it.type == RuleType.ALLOW && b.contains(norm(it.value)) }) return false

        return rules.any { r ->
            val v = norm(r.value)
            if (v.isEmpty()) return@any false
            when (r.type) {
                RuleType.PREFIX -> s.startsWith(v) || sLocal.startsWith(v)
                RuleType.SENDER -> s == v || sLocal == v
                RuleType.KEYWORD -> b.contains(v)
                RuleType.ALLOW -> false
            }
        }
    }
}
