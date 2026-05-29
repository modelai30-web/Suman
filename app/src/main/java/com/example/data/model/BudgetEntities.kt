package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bank_accounts")
data class BankAccount(
    @PrimaryKey val id: String, // e.g. "chase_checking_1234"
    val institutionName: String, // e.g. "Chase Bank"
    val accountName: String, // e.g. "Total Checking"
    val accountType: String, // "Checking" or "Savings"
    val balance: Double,
    val lastSyncedAt: Long,
    val accountNumberMask: String // e.g. "****5824"
)

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey val id: String, // UUID
    val accountId: String,
    val merchantName: String,
    val description: String,
    val amount: Double, // Double: Negative for expenses (e.g., -12.50), positive for income/transfer-in
    val category: String, // "Groceries", "Dining Out", "Utilities", "Shopping", "Entertainment", "Income", "Savings Contribution"
    val dateMillis: Long,
    val isPending: Boolean = false,
    val isSavingsGoalContribution: Boolean = false,
    val savingsGoalId: Long? = null
)

@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey val category: String, // Grouped by category (Groceries, Dining Out, Utilities, Shopping, Entertainment)
    val monthlyLimit: Double
)

@Entity(tableName = "savings_goals")
data class SavingsGoal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Double,
    val currentAmount: Double,
    val targetDateMillis: Long
)
