package com.pennypinching.app.supabase

import com.pennypinching.app.model.MoneyTransaction
import com.pennypinching.app.model.UserProfile

enum class SavingGroupMode(val label: String) {
    Competition("比赛模式"),
    Collective("共同存钱")
}

data class SavingGroup(
    val id: String,
    val name: String,
    val mode: SavingGroupMode,
    val inviteCode: String,
    val collectiveTargetAmount: Double?
)

data class GroupMemberProgress(
    val userId: String,
    val displayName: String,
    val savedAmount: Double,
    val targetAmount: Double,
    val progress: Double
)

data class CollectiveGroupProgress(
    val groupId: String,
    val targetAmount: Double,
    val savedAmount: Double,
    val progress: Double
)

interface SupabaseGroupRepository {
    suspend fun signIn(email: String, password: String)
    suspend fun signUp(email: String, password: String)
    suspend fun signOut()
    suspend fun upsertProfile(profile: UserProfile)
    suspend fun syncTransactions(transactions: List<MoneyTransaction>)
    suspend fun createGroup(name: String, mode: SavingGroupMode, collectiveTargetAmount: Double?): SavingGroup
    suspend fun joinGroup(inviteCode: String): SavingGroup
    suspend fun loadMyGroups(): List<SavingGroup>
    suspend fun loadCompetitionProgress(groupId: String): List<GroupMemberProgress>
    suspend fun loadCollectiveProgress(groupId: String): CollectiveGroupProgress
}

