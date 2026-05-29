package com.example.data.repository

import com.example.data.db.AppDao
import com.example.data.model.BankAccount
import com.example.data.model.Budget
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import kotlin.random.Random

class BudgetRepository(private val appDao: AppDao) {

    val bankAccounts: Flow<List<BankAccount>> = appDao.getAllBankAccountsFlow()
    val transactions: Flow<List<Transaction>> = appDao.getAllTransactionsFlow()
    val budgets: Flow<List<Budget>> = appDao.getAllBudgetsFlow()
    val savingsGoals: Flow<List<SavingsGoal>> = appDao.getAllSavingsGoalsFlow()

    // Accounts management
    suspend fun addBankAccount(account: BankAccount) {
        appDao.insertBankAccount(account)
    }

    suspend fun deleteBankAccount(id: String) {
        appDao.deleteBankAccount(id)
        appDao.deleteTransactionsByAccount(id)
    }

    // Transactions management
    suspend fun insertTransaction(transaction: Transaction) {
        appDao.insertTransaction(transaction)
    }

    suspend fun deleteTransaction(id: String) {
        appDao.deleteTransaction(id)
    }

    // Budgets management
    suspend fun saveBudget(budget: Budget) {
        appDao.insertBudget(budget)
    }

    suspend fun deleteBudget(category: String) {
        appDao.deleteBudget(category)
    }

    suspend fun initDefaultBudgetsIfEmpty() {
        val currentBudgets = appDao.getAllBudgetsList()
        if (currentBudgets.isEmpty()) {
            val defaults = listOf(
                Budget("Groceries", 400.0),
                Budget("Dining Out", 300.0),
                Budget("Rent & Utilities", 1800.0),
                Budget("Shopping", 250.0),
                Budget("Entertainment", 150.0)
            )
            appDao.insertBudgets(defaults)
        }
    }

    // Savings goals
    suspend fun saveSavingsGoal(goal: SavingsGoal) {
        appDao.insertSavingsGoal(goal)
    }

    suspend fun deleteSavingsGoal(id: Long) {
        appDao.deleteSavingsGoal(id)
    }

    suspend fun allocateSavings(goalId: Long, amount: Double, fromAccountId: String) {
        // Fetch accounts and subtract balance
        val accounts = appDao.getAllBankAccounts()
        val matchAccount = accounts.find { it.id == fromAccountId } ?: return
        
        // Deduct from account balance
        val newBalance = matchAccount.balance - amount
        appDao.updateAccountBalance(fromAccountId, newBalance, System.currentTimeMillis())

        // Add transaction recording contribution
        val trans = Transaction(
            id = UUID.randomUUID().toString(),
            accountId = fromAccountId,
            merchantName = "Savings Transfer",
            description = "Transferred to goal",
            amount = -amount,
            category = "Savings Contribution",
            dateMillis = System.currentTimeMillis(),
            isSavingsGoalContribution = true,
            savingsGoalId = goalId
        )
        appDao.insertTransaction(trans)
    }

    // --- AUTOMATED BANK SYNCING ENGINE ---
    
    // Simulates connecting to a bank and pre-populating with 30-day realistic transactions
    suspend fun linkMockInstitution(institution: String, accountType: String): BankAccount {
        val last4 = Random.nextInt(1000, 9999).toString()
        val accountId = "${institution.lowercase().replace(" ", "_")}_${accountType.lowercase()}_$last4"
        val initialBalance = if (accountType == "Checking") {
            Random.nextDouble(2500.0, 6800.0)
        } else {
            Random.nextDouble(8000.0, 24000.0)
        }

        val accountName = if (accountType == "Checking") "Preferred Checking" else "High-Yield Savings"
        val newAccount = BankAccount(
            id = accountId,
            institutionName = institution,
            accountName = accountName,
            accountType = accountType,
            balance = initialBalance,
            lastSyncedAt = System.currentTimeMillis(),
            accountNumberMask = "****$last4"
        )

        appDao.insertBankAccount(newAccount)
        
        // Populate historical transactions
        val historyTrans = generateMockHistory(accountId, institution, accountType, initialBalance)
        appDao.insertTransactions(historyTrans)

        // Recalculate account balance based on starting pool + transactions we generated
        val netTransactionSum = historyTrans.sumOf { it.amount }
        // We set the balance to: initial random balance + any future adjustments (but let's make it the initial balance itself for simplicity)
        val finalBalance = initialBalance + netTransactionSum
        appDao.updateAccountBalance(accountId, finalBalance, System.currentTimeMillis())

        return newAccount.copy(balance = finalBalance)
    }

    // Refresh synchronization: adds 2-3 NEW transactions since the last sync
    suspend fun syncAllAccountsSimulated(): Int {
        val accounts = appDao.getAllBankAccounts()
        var newTransactionsCount = 0

        for (account in accounts) {
            val count = Random.nextInt(1, 4) // 1 to 3 new transactions
            val list = mutableListOf<Transaction>()
            var balanceAdjustment = 0.0

            val recentTemplates = mockExpenses.shuffled()
            for (i in 0 until count) {
                val t = recentTemplates[i % recentTemplates.size]
                val amt = -t.amount // Negative because they're expenses
                balanceAdjustment += amt
                
                // Timestamp within the last 4 hours
                val timeOffset = Random.nextLong(10 * 60 * 1000, 4 * 60 * 60 * 1000)
                
                list.add(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        accountId = account.id,
                        merchantName = t.merchant,
                        description = t.description,
                        amount = amt,
                        category = t.category,
                        dateMillis = System.currentTimeMillis() - timeOffset,
                        isPending = false
                    )
                )
            }

            // Sometimes Savings accounts get a passive interest payment on Sync!
            if (account.accountType == "Savings" && Random.nextBoolean()) {
                val interest = Random.nextDouble(5.0, 25.0)
                balanceAdjustment += interest
                list.add(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        accountId = account.id,
                        merchantName = "${account.institutionName} Interest",
                        description = "Recurring Monthly APY Interest Payment",
                        amount = interest,
                        category = "Income",
                        dateMillis = System.currentTimeMillis() - 5000,
                        isPending = false
                    )
                )
            }

            if (list.isNotEmpty()) {
                appDao.insertTransactions(list)
                appDao.updateAccountBalance(
                    id = account.id,
                    newBalance = account.balance + balanceAdjustment,
                    syncedAt = System.currentTimeMillis()
                )
                newTransactionsCount += list.size
            }
        }
        return newTransactionsCount
    }

    // Mock models to assist generation
    private data class MockDef(
        val merchant: String,
        val description: String,
        val amount: Double,
        val category: String
    )

    private val mockExpenses = listOf(
        MockDef("Whole Foods Market", "Weekly Organic Groceries", 112.45, "Groceries"),
        MockDef("Starbucks Coffee", "Latte & Croissant", 8.40, "Dining Out"),
        MockDef("Netflix", "Monthly Premium Subscription", 22.99, "Rent & Utilities"),
        MockDef("Uber Eats", "Dinner Delivery", 42.50, "Dining Out"),
        MockDef("Trader Joe's", "Grocery run", 64.20, "Groceries"),
        MockDef("Spotify Music", "Family Premium Account", 16.99, "Rent & Utilities"),
        MockDef("Amazon.com", "Household Supplies & Charging Cable", 48.90, "Shopping"),
        MockDef("Target Stores", "Home Organization and Apparel", 78.30, "Shopping"),
        MockDef("AMC Theatres", "Movie Tickets & Popcorn Combo", 34.00, "Entertainment"),
        MockDef("Chevron Gasoline", "Fuel Refill", 45.00, "Rent & Utilities"),
        MockDef("Steam Games", "Video Game Purchase", 29.99, "Entertainment"),
        MockDef("Sweetgreen Salad", "Healthy lunch", 18.50, "Dining Out"),
        MockDef("Apple App Store", "iCloud Storage Sync", 2.99, "Rent & Utilities"),
        MockDef("Home Depot", "DIY Tool Storage", 56.70, "Shopping"),
        MockDef("Chipotle Grills", "Burrito Bowl & Guacamole", 16.20, "Dining Out"),
        MockDef("Retro Diner", "Weekend Family Brunch", 68.00, "Dining Out"),
        MockDef("Local Concert Hall", "Live Music Event Entry", 50.0, "Entertainment"), // default to Entertainment
        MockDef("Apparel Boutique", "Seasonal Jacket", 110.0, "Shopping")
    )

    private fun generateMockHistory(
        accountId: String,
        institution: String,
        accountType: String,
        startingBalance: Double
    ): List<Transaction> {
        val list = mutableListOf<Transaction>()
        val currentTime = System.currentTimeMillis()
        val dayMillis = 24 * 60 * 60 * 1000L

        if (accountType == "Checking") {
            // Include a clean Monthly Salary deposit!
            list.add(
                Transaction(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    merchantName = "Corporate Payroll",
                    description = "Direct Deposit Bi-Weekly Salary",
                    amount = 2800.00,
                    category = "Income",
                    dateMillis = currentTime - (12 * dayMillis)
                )
            )

            list.add(
                Transaction(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    merchantName = "Corporate Payroll",
                    description = "Direct Deposit Bi-Weekly Salary",
                    amount = 2800.00,
                    category = "Income",
                    dateMillis = currentTime - (26 * dayMillis)
                )
            )

            // Monthly Rent rent utility debit
            list.add(
                Transaction(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    merchantName = "Apartment Leasing",
                    description = "Monthly Rent Automated Debit",
                    amount = -1450.00,
                    category = "Rent & Utilities",
                    dateMillis = currentTime - (25 * dayMillis)
                )
            )

            // Power & Electric
            list.add(
                Transaction(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    merchantName = "City Power & Water",
                    description = "Utility Invoice Autopay",
                    amount = -163.40,
                    category = "Rent & Utilities",
                    dateMillis = currentTime - (22 * dayMillis)
                )
            )

            // Add standard recurring expenses scattered over 30 days
            val random = Random(42) // Seeded random for consistency
            for (dayAgo in 1..28) {
                // Skip the rent and payroll days mostly to spread out
                if (dayAgo == 25 || dayAgo == 12 || dayAgo == 26) continue

                // 40% chance of an expense each day
                if (random.nextDouble() < 0.45) {
                    val def = mockExpenses[random.nextInt(mockExpenses.size)]
                    val amount = -def.amount
                    val category = if (def.category.isEmpty()) "Entertainment" else def.category
                    
                    val timeForTx = currentTime - (dayAgo * dayMillis) - random.nextLong(0, dayMillis / 2)
                    list.add(
                        Transaction(
                            id = UUID.randomUUID().toString(),
                            accountId = accountId,
                            merchantName = def.merchant,
                            description = def.description,
                            amount = amount,
                            category = category,
                            dateMillis = timeForTx
                        )
                    )
                }
            }
        } else {
            // Savings account history - sparse, larger sums and transfers in
            list.add(
                Transaction(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    merchantName = "Starting Balance Deposit",
                    description = "Initial high yield opening transfer",
                    amount = startingBalance * 0.9,
                    category = "Income",
                    dateMillis = currentTime - (29 * dayMillis)
                )
            )

            // Periodic transfers to savings
            list.add(
                Transaction(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    merchantName = "Transfer In",
                    description = "Recurring monthly savings contribution",
                    amount = 350.00,
                    category = "Income",
                    dateMillis = currentTime - (15 * dayMillis)
                )
            )

            list.add(
                Transaction(
                    id = UUID.randomUUID().toString(),
                    accountId = accountId,
                    merchantName = "Interest Yield Payment",
                    description = "Monthly APY Savings Yield",
                    amount = 28.50,
                    category = "Income",
                    dateMillis = currentTime - (28 * dayMillis)
                )
            )
        }

        return list
    }
}
