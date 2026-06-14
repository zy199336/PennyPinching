package com.pennypinching.app.model

import androidx.annotation.DrawableRes
import com.pennypinching.app.R
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

enum class SavingPersona(
    val displayName: String,
    val ratio: Double,
    val description: String,
    @DrawableRes val imageRes: Int
) {
    CoinJar(
        "零钱罐",
        0.20,
        "象征性存一点钱，轻松起步，不给生活太大压力。",
        R.drawable.persona_coin_jar
    ),
    IronRooster(
        "铁公鸡",
        0.50,
        "精打细算，花钱前反复掂量，适合想认真控制预算的人。",
        R.drawable.persona_iron_rooster
    ),
    Pixiu(
        "貔貅精",
        0.80,
        "只进不出，极致吝啬，钱到了手里就别想出去。",
        R.drawable.persona_pixiu
    )
}

enum class TransactionType(val label: String) {
    Expense("支出"),
    Income("收入"),
    Saving("存钱")
}

data class UserProfile(
    val monthlyIncome: Double,
    val savingPersona: SavingPersona
)

data class MoneyTransaction(
    val id: String = UUID.randomUUID().toString(),
    val type: TransactionType,
    val amount: Double,
    val category: String,
    val note: String = "",
    val happenedAt: Long = System.currentTimeMillis(),
    val countInBudget: Boolean = true
)

data class MonthlySummary(
    val profile: UserProfile,
    val month: YearMonth,
    val savedAmount: Double,
    val spentAmount: Double,
    val incomeAmount: Double
) {
    val monthlySavingTarget: Double = profile.monthlyIncome * profile.savingPersona.ratio
    val monthlySpendingBudget: Double = profile.monthlyIncome - monthlySavingTarget
    val remainingToSave: Double = max(monthlySavingTarget - savedAmount, 0.0)
    val remainingSpendingBudget: Double = max(monthlySpendingBudget - spentAmount, 0.0)
    val savingProgress: Double = if (monthlySavingTarget <= 0.0) 0.0 else min(savedAmount / monthlySavingTarget, 1.0)
    val isBudgetExhausted: Boolean = monthlySpendingBudget - spentAmount <= 0.0
    val isTargetReached: Boolean = savingProgress >= 1.0
}

data class RewardBadge(
    val threshold: Double,
    val title: String,
    val description: String,
    val suggestion: String
)

val rewardBadges = listOf(
    RewardBadge(0.25, "小有节制", "你已经完成四分之一目标。", "买一杯喜欢的饮品。"),
    RewardBadge(0.50, "预算守门员", "你已经守住一半存钱计划。", "看一部电影。"),
    RewardBadge(0.75, "钱包防线专家", "本月目标已经很接近了。", "吃一顿预算内的好饭。"),
    RewardBadge(1.00, "本月存钱达成", "目标完成，钱真的留下来了。", "买一个低价愿望清单物品。")
)

val expenseCategories = listOf("餐饮", "交通", "购物", "娱乐", "居住", "医疗", "学习", "其他")
val incomeCategories = listOf("工资", "奖金", "兼职", "投资", "其他")
val savingCategories = listOf("固定存钱", "临时存钱", "小组目标", "奖励后存钱")

fun MoneyTransaction.isIn(month: YearMonth): Boolean {
    val date = Instant.ofEpochMilli(happenedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    return YearMonth.from(date) == month
}

fun MoneyTransaction.localDate(): LocalDate =
    Instant.ofEpochMilli(happenedAt).atZone(ZoneId.systemDefault()).toLocalDate()

fun formatMoney(value: Double): String =
    NumberFormat.getCurrencyInstance(Locale.CHINA).format(value)

