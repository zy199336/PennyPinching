package com.pennypinching.app.data

import android.content.Context
import com.pennypinching.app.model.MoneyTransaction
import com.pennypinching.app.model.SavingPersona
import com.pennypinching.app.model.TransactionType
import com.pennypinching.app.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject

class PennyRepository(context: Context) {
    private val preferences = context.getSharedPreferences("penny_pinching", Context.MODE_PRIVATE)

    fun loadProfile(): UserProfile? {
        val income = preferences.getFloat(KEY_MONTHLY_INCOME, -1f).toDouble()
        val personaName = preferences.getString(KEY_PERSONA, null)
        val persona = personaName?.let { runCatching { SavingPersona.valueOf(it) }.getOrNull() }
        return if (income > 0.0 && persona != null) UserProfile(income, persona) else null
    }

    fun saveProfile(profile: UserProfile) {
        preferences.edit()
            .putFloat(KEY_MONTHLY_INCOME, profile.monthlyIncome.toFloat())
            .putString(KEY_PERSONA, profile.savingPersona.name)
            .apply()
    }

    fun loadTransactions(): List<MoneyTransaction> {
        val raw = preferences.getString(KEY_TRANSACTIONS, "[]").orEmpty()
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val type = runCatching { TransactionType.valueOf(item.getString("type")) }.getOrNull() ?: continue
                add(
                    MoneyTransaction(
                        id = item.optString("id"),
                        type = type,
                        amount = item.optDouble("amount"),
                        category = item.optString("category"),
                        note = item.optString("note"),
                        happenedAt = item.optLong("happenedAt"),
                        countInBudget = item.optBoolean("countInBudget", true)
                    )
                )
            }
        }.sortedByDescending { it.happenedAt }
    }

    fun saveTransactions(transactions: List<MoneyTransaction>) {
        val array = JSONArray()
        transactions.forEach { transaction ->
            array.put(
                JSONObject()
                    .put("id", transaction.id)
                    .put("type", transaction.type.name)
                    .put("amount", transaction.amount)
                    .put("category", transaction.category)
                    .put("note", transaction.note)
                    .put("happenedAt", transaction.happenedAt)
                    .put("countInBudget", transaction.countInBudget)
            )
        }
        preferences.edit().putString(KEY_TRANSACTIONS, array.toString()).apply()
    }

    fun clearAll() {
        preferences.edit().clear().apply()
    }

    private companion object {
        const val KEY_MONTHLY_INCOME = "monthly_income"
        const val KEY_PERSONA = "saving_persona"
        const val KEY_TRANSACTIONS = "transactions"
    }
}

