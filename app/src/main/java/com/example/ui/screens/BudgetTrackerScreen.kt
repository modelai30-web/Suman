package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.BankAccount
import com.example.data.model.Budget
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.ui.theme.*
import com.example.ui.viewmodel.BudgetViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class Tab {
    Overview, Budgets, Savings, AICoach
}

// Utility formatting
fun formatCurrency(amount: Double): String {
    val absAmount = abs(amount)
    val formatted = String.format("%.2f", absAmount)
    return if (amount < 0) "-$$formatted" else "$$formatted"
}

@Composable
fun BudgetTrackerScreen(
    viewModel: BudgetViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(Tab.Overview) }
    var showLinkBankDialog by remember { mutableStateOf(false) }
    var showAddManualTxDialog by remember { mutableStateOf(false) }
    var showAllocateSavingsDialog by remember { mutableStateOf(false) }
    var selectedGoalForAllocation by remember { mutableStateOf<SavingsGoal?>(null) }

    val bankAccounts by viewModel.bankAccounts.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val budgets by viewModel.budgets.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            BottomNavBar(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                Tab.Overview -> {
                    DashboardTab(
                        viewModel = viewModel,
                        onLinkAccountClick = { showLinkBankDialog = true },
                        onAddTransactionClick = { showAddManualTxDialog = true }
                    )
                }
                Tab.Budgets -> {
                    BudgetsTab(viewModel = viewModel)
                }
                Tab.Savings -> {
                    SavingsTab(
                        viewModel = viewModel,
                        onContributeClick = { goal ->
                            selectedGoalForAllocation = goal
                            showAllocateSavingsDialog = true
                        }
                    )
                }
                Tab.AICoach -> {
                    AICoachTab(viewModel = viewModel)
                }
            }
        }
    }

    // Dialogs
    if (showLinkBankDialog) {
        LinkBankDialog(
            viewModel = viewModel,
            onDismiss = { showLinkBankDialog = false }
        )
    }

    if (showAddManualTxDialog) {
        AddManualTransactionDialog(
            viewModel = viewModel,
            bankAccounts = bankAccounts,
            onDismiss = { showAddManualTxDialog = false }
        )
    }

    if (showAllocateSavingsDialog && selectedGoalForAllocation != null) {
        AllocateSavingsDialog(
            viewModel = viewModel,
            goal = selectedGoalForAllocation!!,
            bankAccounts = bankAccounts.filter { it.accountType == "Checking" },
            onDismiss = {
                showAllocateSavingsDialog = false
                selectedGoalForAllocation = null
            }
        )
    }
}

@Composable
fun BottomNavBar(
    selectedTab: Tab,
    onTabSelected: (Tab) -> Unit
) {
    NavigationBar(
        modifier = Modifier.testTag("bottom_nav_bar")
    ) {
        NavigationBarItem(
            icon = { Icon(Icons.Default.Home, contentDescription = "Overview") },
            label = { Text("Overview") },
            selected = selectedTab == Tab.Overview,
            onClick = { onTabSelected(Tab.Overview) },
            modifier = Modifier.testTag("tab_overview")
        )
        NavigationBarItem(
            icon = { Icon(Icons.Default.List, contentDescription = "Budgets") },
            label = { Text("Budgets") },
            selected = selectedTab == Tab.Budgets,
            onClick = { onTabSelected(Tab.Budgets) },
            modifier = Modifier.testTag("tab_budgets")
        )
        NavigationBarItem(
            icon = { Icon(Icons.Default.CheckCircle, contentDescription = "Savings") },
            label = { Text("Savings") },
            selected = selectedTab == Tab.Savings,
            onClick = { onTabSelected(Tab.Savings) },
            modifier = Modifier.testTag("tab_savings")
        )
        NavigationBarItem(
            icon = { Icon(Icons.Default.Face, contentDescription = "AI Coach") },
            label = { Text("AI Coach") },
            selected = selectedTab == Tab.AICoach,
            onClick = { onTabSelected(Tab.AICoach) },
            modifier = Modifier.testTag("tab_ai_coach")
        )
    }
}

// ==========================================
// OVERVIEW TAB (DASHBOARD)
// ==========================================
@Composable
fun DashboardTab(
    viewModel: BudgetViewModel,
    onLinkAccountClick: () -> Unit,
    onAddTransactionClick: () -> Unit
) {
    val bankAccounts by viewModel.bankAccounts.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val budgets by viewModel.budgets.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    var searchQuery by remember { mutableStateOf("") }

    val coroutineScope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App Header Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Wealth Dashboard",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Automated Synced Intelligence",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = { viewModel.syncAllAccounts() },
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                        .testTag("sync_all_button")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Sync Now",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Totals Card (Aggregated Balance)
        item {
            val totalBalance = bankAccounts.sumOf { it.balance }
            val checkingSum = bankAccounts.filter { it.accountType == "Checking" }.sumOf { it.balance }
            val savingsSum = bankAccounts.filter { it.accountType == "Savings" }.sumOf { it.balance }

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "TOTAL NET BALANCE",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    Text(
                        text = formatCurrency(totalBalance),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Divider(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "Checking Accounts",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Text(
                                formatCurrency(checkingSum),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "Savings Assets",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Text(
                                formatCurrency(savingsSum),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Bank Accounts horizontal scroller (Dynamic or Linked)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Linked Bank Feeds",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = onLinkAccountClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("link_bank_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Link Feed", fontSize = 12.sp)
                }
            }
        }

        if (bankAccounts.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "No linked bank accounts found",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Connect a simulated financial portal (Chase, BoA, Wells Fargo) to retrieve historical feeds instantly.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    bankAccounts.forEach { account ->
                        Card(
                            modifier = Modifier
                                .width(160.dp)
                                .height(110.dp)
                                .clickable { },
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = account.institutionName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = account.accountType,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteBankAccount(account.id) },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Unlink Feed",
                                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }

                                Column {
                                    Text(
                                        text = formatCurrency(account.balance),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = account.accountNumberMask,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // INTUITIVE MONTHLY BUDGET VISUALIZATION
        item {
            Text(
                text = "Budget Visualization & Share State",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Current Month Outflows By Category",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    // Draw our incredible custom SpendDonutChart
                    SpendDonutChart(
                        transactions = transactions,
                        budgets = budgets
                    )
                }
            }
        }

        // Custom Balance Bar Comparison
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Income vs Spending Dynamics (Current Month)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    
                    SpendBarChart(transactions = transactions)
                }
            }
        }

        // Recent Transaction Header + Add Transaction Trigger
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Transactions Ledger",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (bankAccounts.isNotEmpty()) {
                    Button(
                        onClick = onAddTransactionClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("add_transaction_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Manual", fontSize = 12.sp)
                    }
                }
            }
        }

        // Search Input Fields
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search transactions...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transaction_search_input"),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                )
            )
        }

        val filteredTransactions = transactions.filter {
            it.merchantName.contains(searchQuery, ignoreCase = true) ||
                    it.category.contains(searchQuery, ignoreCase = true) ||
                    it.description.contains(searchQuery, ignoreCase = true)
        }

        if (filteredTransactions.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No matches. Sync from Linked Banks or add local cash flows.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(filteredTransactions.take(15)) { transaction ->
                TransactionRow(
                    transaction = transaction,
                    onDelete = { viewModel.deleteTransaction(transaction.id) }
                )
            }
        }
    }
}

// Custom Row representing Transaction with icon mapping
@Composable
fun TransactionRow(
    transaction: Transaction,
    onDelete: () -> Unit
) {
    val categoryIcon = when (transaction.category) {
        "Groceries" -> Icons.Default.ShoppingCart
        "Dining Out" -> Icons.Default.Star
        "Rent & Utilities" -> Icons.Default.Home
        "Shopping" -> Icons.Default.ShoppingCart
        "Entertainment" -> Icons.Default.PlayArrow
        "Income" -> Icons.Default.Add
        "Savings Contribution" -> Icons.Default.CheckCircle
        else -> Icons.Default.Info
    }

    val iconContainerColor = if (transaction.amount > 0) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
    } else {
        MaterialTheme.colorScheme.error.copy(alpha = 0.1f)
    }

    val iconColor = if (transaction.amount > 0) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = { onDelete() }
                )
            }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(iconContainerColor, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    categoryIcon,
                    contentDescription = transaction.category,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = transaction.merchantName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = transaction.category,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "•",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Text(
                        text = transaction.description,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Text(
            text = formatCurrency(transaction.amount),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = if (transaction.amount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

// Custom Donut Chart for Categorical Expenditures
@Composable
fun SpendDonutChart(
    transactions: List<Transaction>,
    budgets: List<Budget>
) {
    // Current month expenses (amount < 0)
    val expenses = transactions.filter { it.amount < 0 && !it.isSavingsGoalContribution }
    val totalSpend = -expenses.sumOf { it.amount }

    if (totalSpend <= 0) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No outflow transactions available to visualize. Link an account to start syncing data.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }

    // Categorized sums
    val categorySums = expenses.groupBy { it.category }
        .mapValues { entry -> -entry.value.sumOf { it.amount } }
        .toList()
        .sortedByDescending { it.second }

    // Color mapper
    val colorMap = mapOf(
        "Groceries" to Color(0xFF10B981),      // Emerald green
        "Dining Out" to Color(0xFFFF9800),     // Orange-Amber
        "Rent & Utilities" to Color(0xFF2196F3),// Ocean blue
        "Shopping" to Color(0xFF9C27B0),         // Purple
        "Entertainment" to Color(0xFFE91E63)   // Pink-Rose
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left side: Donut Canvas
        Box(
            modifier = Modifier.size(150.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                var startAngle = -90f
                categorySums.forEach { (cat, spend) ->
                    val sweepAngle = (spend / totalSpend).toFloat() * 360f
                    val sliceColor = colorMap[cat] ?: Color(0xFF64748B) // Fallback slate

                    drawArc(
                        color = sliceColor,
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        style = Stroke(width = 28.dp.toPx(), cap = StrokeCap.Round),
                        size = Size(size.width - 28.dp.toPx(), size.height - 28.dp.toPx()),
                        topLeft = Offset(14.dp.toPx(), 14.dp.toPx())
                    )
                    startAngle += sweepAngle
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Total Month", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = String.format("$%.0f", totalSpend),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Right side: Categorical Legend
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categorySums.take(5).forEach { (cat, spend) ->
                val sliceColor = colorMap[cat] ?: Color(0xFF64748B)
                val percent = (spend / totalSpend) * 100

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(sliceColor, CircleShape)
                        )
                        Text(
                            text = cat,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = String.format("$%.0f (%d%%)", spend, percent.toInt()),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// Custom bar comparison (Inflows vs Outflows)
@Composable
fun SpendBarChart(transactions: List<Transaction>) {
    val currentMonthInflows = transactions.filter { it.amount > 0 }.sumOf { it.amount }
    val currentMonthOutflows = -transactions.filter { it.amount < 0 && !it.isSavingsGoalContribution }.sumOf { it.amount }

    if (currentMonthInflows == 0.0 && currentMonthOutflows == 0.0) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Awaiting transaction data stream", fontSize = 11.sp)
        }
        return
    }

    val maxAmount = maxOf(currentMonthInflows, currentMonthOutflows)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Inflow Bar
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Income Inflow", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(formatCurrency(currentMonthInflows), fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
            ) {
                val ratio = if (maxAmount > 0) (currentMonthInflows / maxAmount).toFloat() else 0f
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio)
                        .background(
                            Brush.horizontalGradient(
                                listOf(MaterialTheme.colorScheme.primary, Color(0xFF34D399))
                            ), RoundedCornerShape(4.dp)
                        )
                )
            }
        }

        // Outflow Bar
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Spending Outflow", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(formatCurrency(-currentMonthOutflows), fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
            ) {
                val ratio = if (maxAmount > 0) (currentMonthOutflows / maxAmount).toFloat() else 0f
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio)
                        .background(
                            Brush.horizontalGradient(
                                listOf(MaterialTheme.colorScheme.error, Color(0xFFF87171))
                            ), RoundedCornerShape(4.dp)
                        )
                )
            }
        }
    }
}

// ==========================================
// BUDGETS TAB
// ==========================================
@Composable
fun BudgetsTab(viewModel: BudgetViewModel) {
    val budgets by viewModel.budgets.collectAsState()
    val transactions by viewModel.transactions.collectAsState()

    var showAddBudgetDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Category Allowances",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Customize and manage monthly expenditure thresholds.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { showAddBudgetDialog = true },
                    modifier = Modifier.testTag("add_budget_limit_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "")
                    Spacer(Modifier.width(4.dp))
                    Text("Limit")
                }
            }
        }

        items(budgets) { budget ->
            // Calculate actual spend for this category
            val actualSpend = -transactions
                .filter { it.category == budget.category && it.amount < 0 && !it.isSavingsGoalContribution }
                .sumOf { it.amount }

            val progressRatio = if (budget.monthlyLimit > 0) (actualSpend / budget.monthlyLimit).toFloat() else 0f

            val progressColor = when {
                progressRatio >= 1.0f -> MaterialTheme.colorScheme.error
                progressRatio >= 0.8f -> AccentAmber
                else -> MaterialTheme.colorScheme.primary
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = budget.category,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "${formatCurrency(actualSpend)} / ${formatCurrency(budget.monthlyLimit)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = progressColor
                        )
                    }

                    // Progress Bar representation
                    LinearProgressIndicator(
                        progress = { progressRatio.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = progressColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val remaining = maxOf(0.0, budget.monthlyLimit - actualSpend)
                        Text(
                            text = if (remaining > 0) "${formatCurrency(remaining)} remaining" else "Exceeded budget allowance",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (remaining > 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )

                        Text(
                            text = String.format("%d%% spent", (progressRatio * 100).toInt()),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = progressColor
                        )
                    }
                }
            }
        }
    }

    if (showAddBudgetDialog) {
        AddBudgetDialog(
            viewModel = viewModel,
            onDismiss = { showAddBudgetDialog = false }
        )
    }
}

// Dialog to add or edit budget allowance
@Composable
fun AddBudgetDialog(
    viewModel: BudgetViewModel,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf("Groceries") }
    var limitInput by remember { mutableStateOf("") }

    val categories = listOf("Groceries", "Dining Out", "Rent & Utilities", "Shopping", "Entertainment")

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Configure Budget Limit",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                // Category Selection Carousel
                Text("Select Category", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                // Limit input
                OutlinedTextField(
                    value = limitInput,
                    onValueChange = { limitInput = it },
                    label = { Text("Monthly Limit Allowance ($)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("budget_limit_input"),
                    singleLine = true
                )

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val limit = limitInput.toDoubleOrNull() ?: 0.0
                            if (limit > 0) {
                                viewModel.saveBudget(selectedCategory, limit)
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("submit_budget_button")
                    ) {
                        Text("Save Threshold")
                    }
                }
            }
        }
    }
}

// ==========================================
// SAVINGS & GOALS TAB
// ==========================================
@Composable
fun SavingsTab(
    viewModel: BudgetViewModel,
    onContributeClick: (SavingsGoal) -> Unit
) {
    val savingsGoals by viewModel.savingsGoals.collectAsState()
    var showCreateGoalDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Savings Multiplier",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Fulfill objectives by making structured allocations",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { showCreateGoalDialog = true },
                    modifier = Modifier.testTag("add_savings_goal_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "")
                    Spacer(Modifier.width(4.dp))
                    Text("Target")
                }
            }
        }

        if (savingsGoals.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No active savings goals set up. Click 'Target' to define your next milestones.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(savingsGoals) { goal ->
                val ratio = if (goal.targetAmount > 0) (goal.currentAmount / goal.targetAmount).toFloat() else 0f

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTapGestures(onLongPress = { viewModel.deleteSavingsGoal(goal.id) })
                        },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = String.format("%d%%", (ratio * 100).toInt()),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = goal.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${formatCurrency(goal.currentAmount)} / ${formatCurrency(goal.targetAmount)}",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            
                            // Visual bar
                            LinearProgressIndicator(
                                progress = { ratio.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }

                        // Allocation prompt
                        Button(
                            onClick = { onContributeClick(goal) },
                            modifier = Modifier.testTag("allocate_goal_${goal.id}")
                        ) {
                            Text("Fund", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (showCreateGoalDialog) {
        CreateSavingsGoalDialog(
            viewModel = viewModel,
            onDismiss = { showCreateGoalDialog = false }
        )
    }
}

// Dialog to create a savings goal
@Composable
fun CreateSavingsGoalDialog(
    viewModel: BudgetViewModel,
    onDismiss: () -> Unit
) {
    var goalName by remember { mutableStateOf("") }
    var targetInput by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Establish Savings Goal",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = goalName,
                    onValueChange = { goalName = it },
                    label = { Text("Goal Specifics (e.g., Emergency Fund)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("savings_goal_name_input"),
                    singleLine = true
                )

                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { targetInput = it },
                    label = { Text("Target Threshold ($)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("savings_goal_target_input"),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Discard")
                    }
                    Button(
                        onClick = {
                            val target = targetInput.toDoubleOrNull() ?: 0.0
                            if (goalName.isNotEmpty() && target > 0) {
                                // Default set target to 90 days from now
                                val targetTime = System.currentTimeMillis() + (90 * 24 * 60 * 60 * 1000L)
                                viewModel.addSavingsGoal(goalName, target, targetTime)
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("submit_savings_goal_button")
                    ) {
                        Text("Create")
                    }
                }
            }
        }
    }
}

// Dialog to allocate checking funds to savings goal
@Composable
fun AllocateSavingsDialog(
    viewModel: BudgetViewModel,
    goal: SavingsGoal,
    bankAccounts: List<BankAccount>,
    onDismiss: () -> Unit
) {
    var selectedAccountId by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }

    LaunchedEffect(bankAccounts) {
        if (bankAccounts.isNotEmpty()) {
            selectedAccountId = bankAccounts.first().id
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Allocate to ${goal.name}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                if (bankAccounts.isEmpty()) {
                    Text(
                        "Please link checking bank feeds to allocate funds.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                } else {
                    Text("Select Funding Feed Source", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        bankAccounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                                label = { Text("${acc.institutionName} ($${String.format("%.0f", acc.balance)})") }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("Allocation Amount ($)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("savings_fund_amount_input"),
                        singleLine = true
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val amount = amountInput.toDoubleOrNull() ?: 0.0
                            if (amount > 0 && selectedAccountId.isNotEmpty()) {
                                viewModel.contributeToSavingsGoal(goal.id, amount, selectedAccountId)
                                onDismiss()
                            }
                        },
                        enabled = bankAccounts.isNotEmpty() && amountInput.isNotEmpty(),
                        modifier = Modifier.testTag("submit_allocation_button")
                    ) {
                        Text("Transfer Funds")
                    }
                }
            }
        }
    }
}

// ==========================================
// AI COACH ADVISOR TAB
// ==========================================
@Composable
fun AICoachTab(viewModel: BudgetViewModel) {
    val response by viewModel.advisorResponse.collectAsState()
    val isLoading by viewModel.advisorLoading.collectAsState()
    val bankAccounts by viewModel.bankAccounts.collectAsState()

    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "A.I. CashFlow Coach",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Secure Gemini reasoning analyzed over synced statements.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Face,
                        contentDescription = "AI face coach",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Text(
                    text = "Personal Budget Strategist",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Request a bespoke assessment. Gemini retrieves dynamic metadata of expenditures instantly and gives tailored strategies.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = { viewModel.fetchAIAdvisory() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trigger_coach_advice_button"),
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Processing Statement Balance Flows...")
                    } else {
                        Text("Bespoke AI Spending Assessment ✨")
                    }
                }
            }
        }

        // Response Sheet Panel
        if (response != null || isLoading) {
            Text(
                text = "Bespoke Coach Analysis Output",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    if (isLoading) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Text(
                                "AI Coach analyzing statement vectors...",
                                style = MaterialTheme.typography.bodySmall,
                                currentTextColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Text(
                            text = response ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("advisor_response_box")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Text(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    currentTextColor: Color,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = style,
        color = currentTextColor,
        modifier = modifier
    )
}

// ==========================================
// BANK CONNECT WALKTHROUGH DIALOGUE (SYNC)
// ==========================================
@Composable
fun LinkBankDialog(
    viewModel: BudgetViewModel,
    onDismiss: () -> Unit
) {
    var selectedBank by remember { mutableStateOf<String?>(null) }
    var onlineUserId by remember { mutableStateOf("") }
    var currentStep by remember { mutableStateOf(0) } // 0: Select Bank, 1: Loading Sync
    var loadingStatusText by remember { mutableStateOf("") }

    val coroutineScope = rememberCoroutineScope()

    val banksList = listOf(
        "Chase Bank" to Color(0xFF115EAC),
        "Bank of America" to Color(0xFFDC143C),
        "Wells Fargo" to Color(0xFFFFD700),
        "Capital One" to Color(0xFF00497E),
        "Fidelity High-Yield" to Color(0xFF32CD32)
    )

    Dialog(onDismissRequest = { if (currentStep == 0) onDismiss() }) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (currentStep == 0) {
                    Text(
                        text = "Connect Bank Account",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Select an institution to link your live transaction feed via simulated OAuth.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Bank Horizontal Scroller or columns
                    Column(
                        modifier = Modifier.fillMaxWidth().height(160.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        banksList.forEach { (bankName, color) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedBank = bankName }
                                    .background(
                                        if (selectedBank == bankName) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        width = if (selectedBank == bankName) 2.dp else 1.dp,
                                        color = if (selectedBank == bankName) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .background(color, CircleShape)
                                    )
                                    Text(
                                        text = bankName,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                }
                                if (selectedBank == bankName) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Online User credentials field
                    OutlinedTextField(
                        value = onlineUserId,
                        onValueChange = { onlineUserId = it },
                        label = { Text("Online ID / Username") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("online_banking_username_field"),
                        singleLine = true
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                if (selectedBank != null && onlineUserId.isNotEmpty()) {
                                    currentStep = 1
                                    coroutineScope.launch {
                                        loadingStatusText = "Connecting secure Plaid gateway..."
                                        delay(1000)
                                        loadingStatusText = "Hashing credentials & mapping balance..."
                                        delay(1000)
                                        loadingStatusText = "Retrieving transaction statement vector (30-day feed)..."
                                        delay(1000)
                                        loadingStatusText = "Database compilation final checks..."
                                        delay(500)
                                        viewModel.linkAccount(selectedBank!!, "Checking")
                                        
                                        // Some banks automatically supply a Savings Account as well!
                                        if (Random.nextBoolean()) {
                                            viewModel.linkAccount(selectedBank!!, "Savings")
                                        }
                                        onDismiss()
                                    }
                                }
                            },
                            enabled = selectedBank != null && onlineUserId.isNotEmpty(),
                            modifier = Modifier.testTag("submit_bank_link_button")
                        ) {
                            Text("Establish Connection")
                        }
                    }
                } else {
                    // Loading Steps
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 4.dp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Automated Bank Linking Integration",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = loadingStatusText,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

// Dialog to add simple manual transaction
@Composable
fun AddManualTransactionDialog(
    viewModel: BudgetViewModel,
    bankAccounts: List<BankAccount>,
    onDismiss: () -> Unit
) {
    var merchant by remember { mutableStateOf("") }
    var isChecking by remember { mutableStateOf(true) }
    var selectedAccountId by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Groceries") }
    var description by remember { mutableStateOf("") }

    val categories = listOf("Groceries", "Dining Out", "Rent & Utilities", "Shopping", "Entertainment")

    LaunchedEffect(bankAccounts) {
        if (bankAccounts.isNotEmpty()) {
            selectedAccountId = bankAccounts.first().id
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Add Manual Ledger Entry",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                // Select associated checking/savings feed
                Text("Associated Target Account", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bankAccounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = { selectedAccountId = acc.id },
                            label = { Text("${acc.institutionName} (${acc.accountType})") }
                        )
                    }
                }

                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Merchant / Entity Name") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_tx_merchant_input"),
                    singleLine = true
                )

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Expenditure Outflow Amount ($)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_tx_amount_input"),
                    singleLine = true
                )

                // Category selection
                Text("Budget Category Mapping", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Brief Memo Notes") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Discard")
                    }
                    Button(
                        onClick = {
                            val amt = amountInput.toDoubleOrNull() ?: 0.0
                            if (merchant.isNotEmpty() && amt > 0 && selectedAccountId.isNotEmpty()) {
                                viewModel.addManualTransaction(
                                    merchantName = merchant,
                                    amount = amt,
                                    category = selectedCategory,
                                    description = description,
                                    accountId = selectedAccountId
                                )
                                onDismiss()
                            }
                        },
                        enabled = merchant.isNotEmpty() && amountInput.isNotEmpty() && selectedAccountId.isNotEmpty(),
                        modifier = Modifier.testTag("submit_transaction_button")
                    ) {
                        Text("Add Outflow")
                    }
                }
            }
        }
    }
}

// Simple random helper
object Random {
    fun nextBoolean() = kotlin.random.Random.nextBoolean()
}
