package com.example.smsguard

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Blocked(val sender: String, val body: String, val time: Long)

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("smsguard", Context.MODE_PRIVATE)

    fun rules(): List<Rule> {
        val raw = sp.getString("rules", null) ?: return seed()
        val arr = JSONArray(raw)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Rule(RuleType.valueOf(o.getString("t")), o.getString("v"))
        }
    }

    private fun seed(): List<Rule> {
        val d = listOf(
            Rule(RuleType.PREFIX, "3000"), Rule(RuleType.PREFIX, "2000"),
            Rule(RuleType.PREFIX, "5000"), Rule(RuleType.PREFIX, "9000"),
            Rule(RuleType.KEYWORD, "لغو 11"), Rule(RuleType.KEYWORD, "کد تخفیف"),
            Rule(RuleType.ALLOW, "رمز یکبار مصرف"), Rule(RuleType.ALLOW, "رمز پویا"),
            Rule(RuleType.ALLOW, "کد تایید"), Rule(RuleType.ALLOW, "کد تأیید")
        )
        saveRules(d); return d
    }

    fun saveRules(list: List<Rule>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("t", it.type.name).put("v", it.value)) }
        sp.edit().putString("rules", arr.toString()).apply()
    }

    fun blocked(): List<Blocked> {
        val arr = JSONArray(sp.getString("blocked", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Blocked(o.getString("s"), o.getString("b"), o.getLong("d"))
        }
    }

    @Synchronized
    fun addBlocked(sender: String, body: String) {
        val arr = JSONArray(sp.getString("blocked", "[]"))
        val out = JSONArray()
        out.put(JSONObject().put("s", sender).put("b", body).put("d", System.currentTimeMillis()))
        for (i in 0 until minOf(arr.length(), 199)) out.put(arr.get(i))
        sp.edit().putString("blocked", out.toString()).apply()
    }

    fun clearBlocked() = sp.edit().remove("blocked").apply()
}
