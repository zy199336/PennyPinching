package com.pennypinching.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pennypinching.app.data.PennyRepository
import com.pennypinching.app.model.MoneyTransaction
import com.pennypinching.app.model.MonthlySummary
import com.pennypinching.app.model.SavingPersona
import com.pennypinching.app.model.TransactionType
import com.pennypinching.app.model.UserProfile
import com.pennypinching.app.model.expenseCategories
import com.pennypinching.app.model.formatMoney
import com.pennypinching.app.model.incomeCategories
import com.pennypinching.app.model.isIn
import com.pennypinching.app.model.localDate
import com.pennypinching.app.model.rewardBadges
import com.pennypinching.app.model.savingCategories
import com.pennypinching.app.supabase.CollectiveGroupProgress
import com.pennypinching.app.supabase.GroupMemberProgress
import com.pennypinching.app.supabase.SavingGroup
import com.pennypinching.app.supabase.SavingGroupMode
import com.pennypinching.app.supabase.SupabaseRestRepository
import kotlinx.coroutines.launch
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PennyPinchingApp(PennyRepository(this), SupabaseRestRepository(this))
        }
    }
}

private enum class Tab(val label: String) {
    Home("首页"),
    Details("明细"),
    Rewards("奖励"),
    Groups("小组"),
    Settings("设置")
}

@Composable
fun PennyPinchingApp(repository: PennyRepository, supabaseRepository: SupabaseRestRepository) {
    var profile by remember { mutableStateOf<UserProfile?>(repository.loadProfile()) }
    val transactions = remember { mutableStateListOf<MoneyTransaction>() }
    var currentTab by rememberSaveable { mutableStateOf(Tab.Home) }
    var selectedMonth by remember { mutableStateOf(YearMonth.now()) }
    var editingTransaction by remember { mutableStateOf<MoneyTransaction?>(null) }
    var addingType by remember { mutableStateOf<TransactionType?>(null) }

    LaunchedEffect(Unit) {
        transactions.clear()
        transactions.addAll(repository.loadTransactions())
    }

    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = Color(0xFF2F6F62),
            secondary = Color(0xFF8E5EA2),
            tertiary = Color(0xFFE0A53A),
            background = Color(0xFFF7F7F2),
            surface = Color(0xFFFFFFFF)
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val currentProfile = profile
            if (currentProfile == null) {
                OnboardingScreen { newProfile ->
                    repository.saveProfile(newProfile)
                    profile = newProfile
                }
                return@Surface
            }

            val summary = remember(currentProfile, transactions.toList(), selectedMonth) {
                buildMonthlySummary(currentProfile, transactions, selectedMonth)
            }

            Scaffold(
                topBar = { AppTopBar(selectedMonth, onPrevious = { selectedMonth = selectedMonth.minusMonths(1) }, onNext = { selectedMonth = selectedMonth.plusMonths(1) }) },
                bottomBar = { BottomNav(currentTab) { currentTab = it } },
                floatingActionButton = {
                    if (currentTab == Tab.Home || currentTab == Tab.Details) {
                        FloatingActionButton(onClick = { addingType = TransactionType.Expense }) {
                            Text("+", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.padding(padding)) {
                    when (currentTab) {
                        Tab.Home -> HomeScreen(summary, onQuickAdd = { addingType = it }, onOpenGroups = { currentTab = Tab.Groups })
                        Tab.Details -> DetailsScreen(
                            transactions = transactions.filter { it.isIn(selectedMonth) },
                            onEdit = { editingTransaction = it },
                            onDelete = {
                                transactions.removeAll { item -> item.id == it.id }
                                repository.saveTransactions(transactions)
                            }
                        )
                        Tab.Rewards -> RewardsScreen(summary)
                        Tab.Groups -> GroupsScreen(
                            profile = currentProfile,
                            transactions = transactions.toList(),
                            supabaseRepository = supabaseRepository
                        )
                        Tab.Settings -> SettingsScreen(
                            profile = currentProfile,
                            onSave = {
                                repository.saveProfile(it)
                                profile = it
                            },
                            onClearData = {
                                repository.clearAll()
                                transactions.clear()
                                profile = null
                            }
                        )
                    }
                }
            }
        }

        val transactionForForm = editingTransaction
        val typeForForm = addingType
        if (transactionForForm != null || typeForForm != null) {
            TransactionDialog(
                initialType = transactionForForm?.type ?: typeForForm ?: TransactionType.Expense,
                initial = transactionForForm,
                onDismiss = {
                    editingTransaction = null
                    addingType = null
                },
                onSave = { saved ->
                    val existingIndex = transactions.indexOfFirst { it.id == saved.id }
                    if (existingIndex >= 0) transactions[existingIndex] = saved else transactions.add(0, saved)
                    repository.saveTransactions(transactions.sortedByDescending { it.happenedAt })
                    editingTransaction = null
                    addingType = null
                }
            )
        }
    }
}

private fun buildMonthlySummary(
    profile: UserProfile,
    transactions: List<MoneyTransaction>,
    month: YearMonth
): MonthlySummary {
    val monthly = transactions.filter { it.isIn(month) }
    return MonthlySummary(
        profile = profile,
        month = month,
        savedAmount = monthly.filter { it.type == TransactionType.Saving }.sumOf { it.amount },
        spentAmount = monthly.filter { it.type == TransactionType.Expense && it.countInBudget }.sumOf { it.amount },
        incomeAmount = monthly.filter { it.type == TransactionType.Income }.sumOf { it.amount }
    )
}

@Composable
private fun OnboardingScreen(onComplete: (UserProfile) -> Unit) {
    var incomeText by rememberSaveable { mutableStateOf("") }
    var persona by rememberSaveable { mutableStateOf(SavingPersona.CoinJar) }
    val income = incomeText.toDoubleOrNull() ?: 0.0
    val target = income * persona.ratio

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("PennyPinching", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("先确定月收入，再选择你的省钱形象。")
        OutlinedTextField(
            value = incomeText,
            onValueChange = { incomeText = it.filter { char -> char.isDigit() || char == '.' } },
            label = { Text("月收入") },
            prefix = { Text("¥") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        PersonaChooser(selected = persona, onSelected = { persona = it })
        MetricCard("推荐每月存钱", formatMoney(target), "本月可花 ${formatMoney(income - target)}")
        Button(
            onClick = { onComplete(UserProfile(income, persona)) },
            enabled = income > 0.0,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("开始存钱")
        }
    }
}

@Composable
private fun PersonaChooser(selected: SavingPersona, onSelected: (SavingPersona) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("选择省钱形象", fontWeight = FontWeight.SemiBold)
        SavingPersona.entries.forEach { persona ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelected(persona) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected == persona) Color(0xFFE2F0EC) else Color.White
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(persona.imageRes), contentDescription = persona.displayName, modifier = Modifier.size(72.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${persona.displayName} · ${(persona.ratio * 100).toInt()}%", fontWeight = FontWeight.Bold)
                        Text(persona.description, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppTopBar(month: YearMonth, onPrevious: () -> Unit, onNext: () -> Unit) {
    CenterAlignedTopAppBar(
        title = { Text("${month.year}年${month.monthValue}月") },
        navigationIcon = { TextButton(onClick = onPrevious) { Text("上月") } },
        actions = { TextButton(onClick = onNext) { Text("下月") } }
    )
}

@Composable
private fun BottomNav(current: Tab, onSelected: (Tab) -> Unit) {
    NavigationBar {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = current == tab,
                onClick = { onSelected(tab) },
                icon = { Text(tab.label.first().toString(), fontWeight = FontWeight.Bold) },
                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }
    }
}

@Composable
private fun HomeScreen(summary: MonthlySummary, onQuickAdd: (TransactionType) -> Unit, onOpenGroups: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF3EF))) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(summary.profile.savingPersona.imageRes), contentDescription = null, modifier = Modifier.size(86.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(summary.profile.savingPersona.displayName, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(summary.profile.savingPersona.description, fontSize = 13.sp)
                    }
                }
            }
        }
        item {
            MetricCard(
                title = "本月还能花",
                value = formatMoney(summary.remainingSpendingBudget),
                supporting = if (summary.isBudgetExhausted) "预算已经用完，后面每一笔都要慎重。" else "本月可花预算 ${formatMoney(summary.monthlySpendingBudget)}"
            )
        }
        item {
            ProgressBlock(summary)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { onQuickAdd(TransactionType.Expense) }, modifier = Modifier.weight(1f)) { Text("记支出") }
                OutlinedButton(onClick = { onQuickAdd(TransactionType.Saving) }, modifier = Modifier.weight(1f)) { Text("记存钱") }
                OutlinedButton(onClick = { onQuickAdd(TransactionType.Income) }, modifier = Modifier.weight(1f)) { Text("记收入") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("月收入", formatMoney(summary.profile.monthlyIncome), null, Modifier.weight(1f))
                MetricCard("已支出", formatMoney(summary.spentAmount), null, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("已存钱", formatMoney(summary.savedAmount), null, Modifier.weight(1f))
                MetricCard("还差", formatMoney(summary.remainingToSave), null, Modifier.weight(1f))
            }
        }
        item {
            OutlinedButton(onClick = onOpenGroups, modifier = Modifier.fillMaxWidth()) {
                Text("加入或创建存钱小组")
            }
        }
    }
}

@Composable
private fun ProgressBlock(summary: MonthlySummary) {
    Card(shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("存钱完成度", fontWeight = FontWeight.Bold)
                Text("${(summary.savingProgress * 100).toInt()}%")
            }
            LinearProgressIndicator(progress = { summary.savingProgress.toFloat() }, modifier = Modifier.fillMaxWidth())
            Text(
                if (summary.isTargetReached) "本月存钱目标达成。" else "目标 ${formatMoney(summary.monthlySavingTarget)}，还差 ${formatMoney(summary.remainingToSave)}。"
            )
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, supporting: String?, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontSize = 13.sp, color = Color(0xFF59615E))
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            if (supporting != null) Text(supporting, fontSize = 13.sp)
        }
    }
}

@Composable
private fun DetailsScreen(
    transactions: List<MoneyTransaction>,
    onEdit: (MoneyTransaction) -> Unit,
    onDelete: (MoneyTransaction) -> Unit
) {
    if (transactions.isEmpty()) {
        EmptyState("这个月还没有记录。")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(transactions, key = { it.id }) { transaction ->
            Card(shape = RoundedCornerShape(8.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${transaction.type.label} · ${transaction.category}", fontWeight = FontWeight.Bold)
                        Text("${transaction.localDate()} ${transaction.note}".trim(), fontSize = 13.sp, color = Color(0xFF59615E))
                    }
                    Text(formatMoney(transaction.amount), fontWeight = FontWeight.Bold)
                    IconButton(onClick = { onEdit(transaction) }) {
                        Text("改")
                    }
                    IconButton(onClick = { onDelete(transaction) }) {
                        Text("删")
                    }
                }
            }
        }
    }
}

@Composable
private fun RewardsScreen(summary: MonthlySummary) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            ProgressBlock(summary)
        }
        items(rewardBadges) { reward ->
            val unlocked = summary.savingProgress >= reward.threshold
            Card(
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(containerColor = if (unlocked) Color(0xFFFFF5D6) else Color.White)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (unlocked) "OK" else "--", fontWeight = FontWeight.Bold, color = if (unlocked) Color(0xFFE0A53A) else Color(0xFF9AA19D))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${(reward.threshold * 100).toInt()}% · ${reward.title}", fontWeight = FontWeight.Bold)
                        Text(if (unlocked) "${reward.description} 奖励建议：${reward.suggestion}" else "达成后解锁。", fontSize = 13.sp)
                    }
                }
            }
        }
        item {
            Text("奖励预算建议来自剩余可花预算，不应该破坏本月存钱目标。", fontSize = 13.sp, color = Color(0xFF59615E))
        }
    }
}

@Composable
private fun GroupsScreen(
    profile: UserProfile,
    transactions: List<MoneyTransaction>,
    supabaseRepository: SupabaseRestRepository
) {
    val scope = rememberCoroutineScope()
    var isSignedIn by remember { mutableStateOf(supabaseRepository.isSignedIn) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var groupName by rememberSaveable { mutableStateOf("我的存钱小组") }
    var inviteCode by rememberSaveable { mutableStateOf("") }
    var targetText by rememberSaveable { mutableStateOf("20000") }
    var mode by rememberSaveable { mutableStateOf(SavingGroupMode.Competition) }
    var groups by remember { mutableStateOf<List<SavingGroup>>(emptyList()) }
    var selectedGroup by remember { mutableStateOf<SavingGroup?>(null) }
    var competitionProgress by remember { mutableStateOf<List<GroupMemberProgress>>(emptyList()) }
    var collectiveProgress by remember { mutableStateOf<CollectiveGroupProgress?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("未登录 PennyPinching 账号") }

    fun runRemote(successMessage: String, block: suspend () -> Unit) {
        scope.launch {
            isBusy = true
            message = "处理中..."
            runCatching { block() }
                .onSuccess { message = successMessage }
                .onFailure { message = it.message ?: "操作失败" }
            isSignedIn = supabaseRepository.isSignedIn
            isBusy = false
        }
    }

    fun refreshGroups() {
        runRemote("小组数据已刷新") {
            groups = supabaseRepository.loadMyGroups()
            selectedGroup = groups.firstOrNull()
            selectedGroup?.let { group ->
                if (group.mode == SavingGroupMode.Competition) {
                    competitionProgress = supabaseRepository.loadCompetitionProgress(group.id)
                    collectiveProgress = null
                } else {
                    collectiveProgress = supabaseRepository.loadCollectiveProgress(group.id)
                    competitionProgress = emptyList()
                }
            }
        }
    }

    LaunchedEffect(isSignedIn) {
        if (isSignedIn) {
            isBusy = true
            message = "正在加载小组..."
            runCatching {
                val loadedGroups = supabaseRepository.loadMyGroups()
                groups = loadedGroups
                selectedGroup = loadedGroups.firstOrNull()
                selectedGroup?.let { group ->
                    if (group.mode == SavingGroupMode.Competition) {
                        competitionProgress = supabaseRepository.loadCompetitionProgress(group.id)
                        collectiveProgress = null
                    } else {
                        collectiveProgress = supabaseRepository.loadCollectiveProgress(group.id)
                        competitionProgress = emptyList()
                    }
                }
            }.onSuccess {
                message = "PennyPinching 账号已登录"
            }.onFailure {
                message = it.message ?: "小组加载失败"
            }
            isBusy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("联机存钱小组", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(message, fontSize = 13.sp, color = Color(0xFF59615E))

        if (!isSignedIn) {
            Card(shape = RoundedCornerShape(8.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("登录 PennyPinching", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("邮箱") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                runRemote("PennyPinching 注册并登录成功") {
                                    supabaseRepository.signUp(email, password)
                                    supabaseRepository.upsertProfile(profile)
                                    supabaseRepository.syncTransactions(transactions)
                                    groups = supabaseRepository.loadMyGroups()
                                }
                            },
                            enabled = !isBusy && email.isNotBlank() && password.length >= 6,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("注册")
                        }
                        OutlinedButton(
                            onClick = {
                                runRemote("PennyPinching 登录成功") {
                                    supabaseRepository.signIn(email, password)
                                    supabaseRepository.upsertProfile(profile)
                                    supabaseRepository.syncTransactions(transactions)
                                    groups = supabaseRepository.loadMyGroups()
                                }
                            },
                            enabled = !isBusy && email.isNotBlank() && password.length >= 6,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("登录")
                        }
                    }
                }
            }
            return@Column
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    runRemote("本地资料和记账已同步") {
                        supabaseRepository.upsertProfile(profile)
                        supabaseRepository.syncTransactions(transactions)
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Text("同步本机数据")
            }
            OutlinedButton(
                onClick = {
                    runRemote("已退出登录") {
                        supabaseRepository.signOut()
                        groups = emptyList()
                        selectedGroup = null
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Text("退出")
            }
        }

        Card(shape = RoundedCornerShape(8.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("创建小组", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("小组名称") },
                    modifier = Modifier.fillMaxWidth()
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SavingGroupMode.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = mode == item,
                            onClick = { mode = item },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = SavingGroupMode.entries.size)
                        ) {
                            Text(item.label)
                        }
                    }
                }
                if (mode == SavingGroupMode.Collective) {
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it.filter { char -> char.isDigit() || char == '.' } },
                        label = { Text("共同目标金额") },
                        prefix = { Text("¥") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Button(
                    onClick = {
                        runRemote("小组创建成功") {
                            val created = supabaseRepository.createGroup(
                                name = groupName.ifBlank { "我的存钱小组" },
                                mode = mode,
                                collectiveTargetAmount = targetText.toDoubleOrNull()
                            )
                            groups = supabaseRepository.loadMyGroups()
                            selectedGroup = created
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("创建小组")
                }
            }
        }

        Card(shape = RoundedCornerShape(8.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("通过邀请码加入", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = inviteCode,
                    onValueChange = { inviteCode = it.uppercase() },
                    label = { Text("邀请码") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        runRemote("已加入小组") {
                            val joined = supabaseRepository.joinGroup(inviteCode)
                            groups = supabaseRepository.loadMyGroups()
                            selectedGroup = joined
                        }
                    },
                    enabled = !isBusy && inviteCode.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("加入小组")
                }
            }
        }

        Button(onClick = { refreshGroups() }, enabled = !isBusy, modifier = Modifier.fillMaxWidth()) {
            Text("刷新小组进度")
        }

        if (groups.isEmpty()) {
            EmptyState("还没有加入任何小组。")
        } else {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("我的小组", fontWeight = FontWeight.Bold)
                groups.forEach { group ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedGroup = group
                                if (group.mode == SavingGroupMode.Competition) {
                                    runRemote("排行榜已加载") {
                                        competitionProgress = supabaseRepository.loadCompetitionProgress(group.id)
                                        collectiveProgress = null
                                    }
                                } else {
                                    runRemote("共同进度已加载") {
                                        collectiveProgress = supabaseRepository.loadCollectiveProgress(group.id)
                                        competitionProgress = emptyList()
                                    }
                                }
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedGroup?.id == group.id) Color(0xFFE2F0EC) else Color.White
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(group.name, fontWeight = FontWeight.Bold)
                            Text("${group.mode.label} · 邀请码 ${group.inviteCode}", fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        selectedGroup?.let { group ->
            if (group.mode == SavingGroupMode.Competition) {
                Card(shape = RoundedCornerShape(8.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("比赛排行榜", fontWeight = FontWeight.Bold)
                        if (competitionProgress.isEmpty()) {
                            Text("点击小组或刷新后加载排行榜。", fontSize = 13.sp)
                        } else {
                            competitionProgress.forEachIndexed { index, row ->
                                Text("${index + 1}. ${row.displayName.ifBlank { "成员" }} · ${(row.progress * 100).toInt()}% · 已存 ${formatMoney(row.savedAmount)} / ${formatMoney(row.targetAmount)}")
                            }
                        }
                    }
                }
            } else {
                Card(shape = RoundedCornerShape(8.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("共同存钱进度", fontWeight = FontWeight.Bold)
                        val progress = collectiveProgress
                        if (progress == null) {
                            Text("点击小组或刷新后加载共同进度。", fontSize = 13.sp)
                        } else {
                            LinearProgressIndicator(progress = { progress.progress.toFloat() }, modifier = Modifier.fillMaxWidth())
                            Text("已存 ${formatMoney(progress.savedAmount)} / 目标 ${formatMoney(progress.targetAmount)}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(profile: UserProfile, onSave: (UserProfile) -> Unit, onClearData: () -> Unit) {
    var incomeText by rememberSaveable(profile.monthlyIncome) { mutableStateOf(profile.monthlyIncome.toString()) }
    var persona by rememberSaveable(profile.savingPersona) { mutableStateOf(profile.savingPersona) }
    val income = incomeText.toDoubleOrNull() ?: 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("设置", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = incomeText,
            onValueChange = { incomeText = it.filter { char -> char.isDigit() || char == '.' } },
            label = { Text("月收入") },
            prefix = { Text("¥") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        PersonaChooser(selected = persona, onSelected = { persona = it })
        Button(onClick = { onSave(UserProfile(income, persona)) }, enabled = income > 0.0, modifier = Modifier.fillMaxWidth()) {
            Text("保存设置")
        }
        OutlinedButton(onClick = onClearData, modifier = Modifier.fillMaxWidth()) {
            Text("清空本地数据并重新开始")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionDialog(
    initialType: TransactionType,
    initial: MoneyTransaction?,
    onDismiss: () -> Unit,
    onSave: (MoneyTransaction) -> Unit
) {
    var type by rememberSaveable { mutableStateOf(initialType) }
    var amountText by rememberSaveable { mutableStateOf(initial?.amount?.toString().orEmpty()) }
    var note by rememberSaveable { mutableStateOf(initial?.note.orEmpty()) }
    var category by rememberSaveable(type) { mutableStateOf(initial?.category ?: categoriesFor(type).first()) }
    var expanded by remember { mutableStateOf(false) }
    val amount = amountText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        MoneyTransaction(
                            id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                            type = type,
                            amount = amount,
                            category = category,
                            note = note,
                            happenedAt = initial?.happenedAt ?: System.currentTimeMillis(),
                            countInBudget = true
                        )
                    )
                },
                enabled = amount > 0.0
            ) {
                Text("保存")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        title = { Text(if (initial == null) "记一笔" else "编辑记录") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    TransactionType.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = type == item,
                            onClick = {
                                type = item
                                category = categoriesFor(item).first()
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = TransactionType.entries.size)
                        ) {
                            Text(item.label)
                        }
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { char -> char.isDigit() || char == '.' } },
                    label = { Text("金额") },
                    prefix = { Text("¥") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("分类") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        categoriesFor(type).forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item) },
                                onClick = {
                                    category = item
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth())
            }
        }
    )
}

private fun categoriesFor(type: TransactionType): List<String> = when (type) {
    TransactionType.Expense -> expenseCategories
    TransactionType.Income -> incomeCategories
    TransactionType.Saving -> savingCategories
}

@Composable
private fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("PennyPinching", fontWeight = FontWeight.Bold, color = Color(0xFF8A928E))
            Spacer(Modifier.height(8.dp))
            Text(text, color = Color(0xFF59615E))
        }
    }
}
