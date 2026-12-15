package com.vbm.money.tracker.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.vbm.money.tracker.core.database.entity.AccountEntity
import com.vbm.money.tracker.core.database.entity.TransactionEntity

data class AccountWithBalance(
    @Embedded val account: AccountEntity,
    @ColumnInfo(name = "current_balance") val currentBalance: Long,
)

data class TransactionRow(
    @Embedded val transaction: TransactionEntity,
    @ColumnInfo(name = "category_name") val categoryName: String?,
    @ColumnInfo(name = "category_icon") val categoryIcon: String?,
    @ColumnInfo(name = "category_color") val categoryColor: String?,
    @ColumnInfo(name = "source_name") val sourceName: String?,
    @ColumnInfo(name = "destination_name") val destinationName: String?,
)

data class TotalsRow(val income: Long, val expense: Long)
