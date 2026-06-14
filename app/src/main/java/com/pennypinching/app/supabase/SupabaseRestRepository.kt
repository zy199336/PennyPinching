package com.pennypinching.app.supabase

import android.content.Context
import com.pennypinching.app.model.MoneyTransaction
import com.pennypinching.app.model.SavingPersona
import com.pennypinching.app.model.TransactionType
import com.pennypinching.app.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

class SupabaseRestRepository(context: Context) : SupabaseGroupRepository {
    private val preferences = context.getSharedPreferences("penny_supabase", Context.MODE_PRIVATE)
    private var accessToken: String? = preferences.getString(KEY_ACCESS_TOKEN, null)
    private var userId: String? = preferences.getString(KEY_USER_ID, null)

    val isSignedIn: Boolean
        get() = !accessToken.isNullOrBlank() && !userId.isNullOrBlank()

    override suspend fun signIn(email: String, password: String) {
        val body = JSONObject()
            .put("email", email)
            .put("password", password)
        val response = request("/auth/v1/token?grant_type=password", "POST", body = body)
        saveSession(response)
    }

    override suspend fun signUp(email: String, password: String) {
        val body = JSONObject()
            .put("email", email)
            .put("password", password)
        val response = request("/auth/v1/signup", "POST", body = body)
        saveSession(response)
    }

    override suspend fun signOut() {
        accessToken = null
        userId = null
        preferences.edit().clear().apply()
    }

    override suspend fun upsertProfile(profile: UserProfile) {
        val uid = requireUserId()
        val item = JSONObject()
            .put("id", uid)
            .put("display_name", "Penny 用户")
            .put("monthly_income", profile.monthlyIncome)
            .put("saving_persona", profile.savingPersona.toRemote())
        request(
            path = "/rest/v1/profiles?on_conflict=id",
            method = "POST",
            body = JSONArray().put(item),
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
    }

    override suspend fun syncTransactions(transactions: List<MoneyTransaction>) {
        val uid = requireUserId()
        if (transactions.isEmpty()) return
        val rows = JSONArray()
        transactions.forEach { transaction ->
            rows.put(
                JSONObject()
                    .put("id", transaction.id)
                    .put("user_id", uid)
                    .put("type", transaction.type.toRemote())
                    .put("amount", transaction.amount)
                    .put("category", transaction.category)
                    .put("note", transaction.note)
                    .put("happened_at", Instant.ofEpochMilli(transaction.happenedAt).toString())
                    .put("count_in_budget", transaction.countInBudget)
            )
        }
        request(
            path = "/rest/v1/transactions?on_conflict=id",
            method = "POST",
            body = rows,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
    }

    override suspend fun createGroup(
        name: String,
        mode: SavingGroupMode,
        collectiveTargetAmount: Double?
    ): SavingGroup {
        val body = JSONObject()
            .put("group_name", name)
            .put("group_mode", mode.toRemote())
            .put("target_amount", if (mode == SavingGroupMode.Collective) collectiveTargetAmount ?: 1000.0 else JSONObject.NULL)
        val response = request("/rest/v1/rpc/create_saving_group", "POST", body = body)
        return response.asArray().getJSONObject(0).toSavingGroup()
    }

    override suspend fun joinGroup(inviteCode: String): SavingGroup {
        val body = JSONObject().put("target_invite_code", inviteCode.trim().uppercase())
        val response = request("/rest/v1/rpc/join_group_by_invite", "POST", body = body)
        return response.asArray().getJSONObject(0).toSavingGroup()
    }

    override suspend fun loadMyGroups(): List<SavingGroup> {
        val response = request(
            "/rest/v1/group_members?select=saving_groups(id,name,mode,invite_code,collective_target_amount)&order=joined_at.desc",
            "GET"
        )
        val array = response.asArray()
        return buildList {
            for (index in 0 until array.length()) {
                val group = array.getJSONObject(index).optJSONObject("saving_groups") ?: continue
                add(group.toSavingGroup())
            }
        }
    }

    override suspend fun loadCompetitionProgress(groupId: String): List<GroupMemberProgress> {
        val response = request(
            "/rest/v1/group_member_monthly_progress?group_id=eq.$groupId&select=*&order=progress.desc",
            "GET"
        )
        val array = response.asArray()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    GroupMemberProgress(
                        userId = item.getString("user_id"),
                        displayName = item.optString("display_name", "成员"),
                        savedAmount = item.optDouble("saved_amount"),
                        targetAmount = item.optDouble("monthly_saving_target"),
                        progress = item.optDouble("progress")
                    )
                )
            }
        }
    }

    override suspend fun loadCollectiveProgress(groupId: String): CollectiveGroupProgress {
        val response = request(
            "/rest/v1/group_collective_monthly_progress?group_id=eq.$groupId&select=*",
            "GET"
        )
        val array = response.asArray()
        if (array.length() == 0) {
            return CollectiveGroupProgress(groupId, 0.0, 0.0, 0.0)
        }
        val item = array.getJSONObject(0)
        return CollectiveGroupProgress(
            groupId = groupId,
            targetAmount = item.optDouble("collective_target_amount"),
            savedAmount = item.optDouble("group_saved_amount"),
            progress = item.optDouble("group_progress")
        )
    }

    private suspend fun request(
        path: String,
        method: String,
        body: Any? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): JsonResult = withContext(Dispatchers.IO) {
        val connection = (URL("${SupabaseConfig.url}$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("apikey", SupabaseConfig.publishableKey)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            accessToken?.let { setRequestProperty("Authorization", "Bearer $it") }
            extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
            if (body != null) {
                doOutput = true
                OutputStreamWriter(outputStream).use { it.write(body.toString()) }
            }
        }

        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        if (status !in 200..299) {
            val message = runCatching { JSONObject(text).optString("message") }.getOrNull()
                ?.toUserFacingMessage()
            error(message?.takeIf { it.isNotBlank() } ?: "PennyPinching 云端请求失败：HTTP $status")
        }
        JsonResult(text)
    }

    private fun saveSession(response: JsonResult) {
        val json = response.asObject()
        val token = json.optString("access_token")
        val uid = json.optJSONObject("user")?.optString("id").orEmpty()
        if (token.isBlank() || uid.isBlank()) {
            error("登录失败：没有拿到用户会话。请稍后重试。")
        }
        accessToken = token
        userId = uid
        preferences.edit()
            .putString(KEY_ACCESS_TOKEN, token)
            .putString(KEY_USER_ID, uid)
            .apply()
    }

    private fun requireUserId(): String = userId ?: error("请先登录 PennyPinching。")

    private companion object {
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_USER_ID = "user_id"
        val returnRepresentation = mapOf("Prefer" to "return=representation")
    }
}

private class JsonResult(private val text: String) {
    fun asObject(): JSONObject = if (text.isBlank()) JSONObject() else JSONObject(text)
    fun asArray(): JSONArray = if (text.isBlank()) JSONArray() else JSONArray(text)
}

private fun SavingPersona.toRemote(): String = when (this) {
    SavingPersona.CoinJar -> "coin_jar"
    SavingPersona.IronRooster -> "iron_rooster"
    SavingPersona.Pixiu -> "pixiu"
}

private fun TransactionType.toRemote(): String = when (this) {
    TransactionType.Expense -> "expense"
    TransactionType.Income -> "income"
    TransactionType.Saving -> "saving"
}

private fun SavingGroupMode.toRemote(): String = when (this) {
    SavingGroupMode.Competition -> "competition"
    SavingGroupMode.Collective -> "collective"
}

private fun String.toGroupMode(): SavingGroupMode =
    if (this == "collective") SavingGroupMode.Collective else SavingGroupMode.Competition

private fun JSONObject.toSavingGroup(): SavingGroup = SavingGroup(
    id = getString("id"),
    name = getString("name"),
    mode = getString("mode").toGroupMode(),
    inviteCode = getString("invite_code"),
    collectiveTargetAmount = if (isNull("collective_target_amount")) null else optDouble("collective_target_amount")
)

private fun String.toUserFacingMessage(): String =
    if (contains("infinite recursion", ignoreCase = true) && contains("group_members", ignoreCase = true)) {
        "小组云端权限需要修复。请在 Supabase SQL Editor 执行 docs/supabase_rls_fix.sql。"
    } else {
        this
    }
