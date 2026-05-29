package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.api.GeminiClient
import com.example.data.api.GeminiContent
import com.example.data.api.GeminiPart
import com.example.data.api.GeminiRequest
import com.example.data.db.AppDatabase
import com.example.data.model.BankAccount
import com.example.data.model.Budget
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.repository.BudgetRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class BudgetViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = BudgetRepository(db.appDao())

    val bankAccounts: StateFlow<List<BankAccount>> = repository.bankAccounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transactions: StateFlow<List<Transaction>> = repository.transactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val budgets: StateFlow<List<Budget>> = repository.budgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savingsGoals: StateFlow<List<SavingsGoal>> = repository.savingsGoals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _advisorResponse = MutableStateFlow<String?>(null)
    val advisorResponse: StateFlow<String?> = _advisorResponse.asStateFlow()

    private val _advisorLoading = MutableStateFlow(false)
    val advisorLoading: StateFlow<Boolean> = _advisorLoading.asStateFlow()

    init {
        viewModelScope.launch {
            repository.initDefaultBudgetsIfEmpty()
        }
    }

    fun linkAccount(institution: String, accountType: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                repository.linkMockInstitution(institution, accountType)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun deleteBankAccount(id: String) {
        viewModelScope.launch {
            repository.deleteBankAccount(id)
        }
    }

    fun syncAllAccounts() {
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                repository.syncAllAccountsSimulated()
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun addManualTransaction(
        merchantName: String,
        amount: Double,
        category: String,
        description: String,
        accountId: String
    ) {
        viewModelScope.launch {
            val trans = Transaction(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                merchantName = merchantName,
                description = description,
                amount = -amount, // Manual input is usually expense
                category = category,
                dateMillis = System.currentTimeMillis()
            )
            repository.insertTransaction(trans)

            // Deduct from bank account balance
            val currentAccounts = bankAccounts.value
            val match = currentAccounts.find { it.id == accountId }
            if (match != null) {
                val dbDao = db.appDao()
                dbDao.updateAccountBalance(accountId, match.balance - amount, System.currentTimeMillis())
            }
        }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
        }
    }

    fun saveBudget(category: String, limit: Double) {
        viewModelScope.launch {
            repository.saveBudget(Budget(category, limit))
        }
    }

    fun addSavingsGoal(name: String, targetAmount: Double, targetDateMillis: Long) {
        viewModelScope.launch {
            repository.saveSavingsGoal(
                SavingsGoal(
                    name = name,
                    targetAmount = targetAmount,
                    currentAmount = 0.0,
                    targetDateMillis = targetDateMillis
                )
            )
        }
    }

    fun deleteSavingsGoal(id: Long) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(id)
        }
    }

    fun contributeToSavingsGoal(goalId: Long, amount: Double, fromAccountId: String) {
        viewModelScope.launch {
            repository.allocateSavings(goalId, amount, fromAccountId)
            
            // Increment the custom goal amount
            val matchGoal = savingsGoals.value.find { it.id == goalId }
            if (matchGoal != null) {
                db.appDao().updateSavingsGoalProgress(goalId, matchGoal.currentAmount + amount)
            }
        }
    }

    fun fetchAIAdvisory() {
        // Collect credentials
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            _advisorResponse.value = "⚠️ Gemini API key is not configured in the AI Studio Secrets panel. Please enter your GEMINI_API_KEY to receive custom AI financial advice."
            return
        }

        viewModelScope.launch {
            _advisorLoading.value = true
            try {
                val accountsData = bankAccounts.value
                val transData = transactions.value
                val budgetsData = budgets.value
                val goalsData = savingsGoals.value

                // If no accounts linked, give baseline response
                if (accountsData.isEmpty()) {
                    _advisorResponse.value = "Welcome! Link a bank account first to sync transactions and receive deep personalized cashflow advice."
                    return@launch
                }

                // Compile summary for prompt context
                val accountsSummary = accountsData.joinToString("\n") {
                    "- ${it.institutionName} (${it.accountType}): Balance $${String.format("%.2f", it.balance)}"
                }

                // Group transactions by category to find expenditures
                val currentMonthSpend = transData.filter { it.amount < 0 && !it.isSavingsGoalContribution }
                    .groupBy { it.category }
                    .mapValues { entry -> -entry.value.sumOf { it.amount } }

                val spendingSummary = currentMonthSpend.entries.joinToString("\n") { (cat, spend) ->
                    val limit = budgetsData.find { it.category == cat }?.monthlyLimit ?: 0.0
                    if (limit > 0) {
                        "- $cat: Spent $${String.format("%.2f", spend)} of $${String.format("%.2f", limit)} budget (${String.format("%.1f", (spend/limit)*100)}%)"
                    } else {
                        "- $cat: Spent $${String.format("%.2f", spend)}"
                    }
                }

                val goalsSummary = goalsData.joinToString("\n") {
                    "- ${it.name}: Progress $${String.format("%.2f", it.currentAmount)} / $${String.format("%.2f", it.targetAmount)}"
                }

                val prompt = """
                    You are "A.I. CashFlow Coach", a highly compassionate, elite financial helper in an Android app.
                    Based on the following user financial snapshot, generate a short, highly motivating, visual analysis.
                    
                    ACCOUNTS CONNECTED:
                    $accountsSummary
                    
                    MONTHLY SPENDING BY CATEGORY IN THE LAST 30 DAYS:
                    $spendingSummary
                    
                    SAVINGS GOALS:
                    $goalsSummary
                    
                    Respond using short formatting with emoji-focused bullet points (keep under 200 words total). Provide:
                    1. A creative short status heading of their budget (e.g., "Health: Balanced Status 🟢" or "Health: Shopping Alert 🟠").
                    2. Two bullet suggestions on how to optimize spend, save more, or close any gaps.
                    3. One recommended direct micro-goal suggestion (e.g. "Action: Transfer $15 to escape the dining budget creep!").
                    Do not mention raw markdown formatting tags or systems. Be professional, direct, and actionable. Keep it concise!
                """.trimIndent()

                val request = GeminiRequest(
                    contents = listOf(
                        GeminiContent(
                            parts = listOf(
                                GeminiPart(text = prompt)
                            )
                        )
                    )
                )

                val response = GeminiClient.service.generateContent(apiKey, request)
                val adviceText = response.candidates.firstOrNull()?.content?.parts?.firstOrNull()?.text
                _advisorResponse.value = adviceText ?: "No suggestions generated at this time."
            } catch (e: Exception) {
                _advisorResponse.value = "Could not reach CashFlow Coach: ${e.message}"
            } finally {
                _advisorLoading.value = false
            }
        }
    }
}

class BudgetViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BudgetViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BudgetViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
