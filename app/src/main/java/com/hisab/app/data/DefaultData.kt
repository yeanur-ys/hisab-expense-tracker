package com.hisab.app.data

import androidx.sqlite.db.SupportSQLiteDatabase
import com.hisab.app.data.db.Account
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.EntryType
import com.hisab.app.data.db.Uids

/**
 * What a fresh install starts with. Edit freely: names, icons (see ui/components/AppIcons.kt)
 * and colors. These only apply on first launch or after "Erase all data".
 */
object DefaultData {

    val accounts = listOf(
        Account(name = "Cash", icon = "cash", color = 0xFF0F766E.toInt(), sortOrder = 0),
        Account(name = "Bank", icon = "bank", color = 0xFF1D4ED8.toInt(), sortOrder = 1),
        Account(name = "bKash", icon = "phone", color = 0xFFBE185D.toInt(), sortOrder = 2),
        Account(name = "Nagad", icon = "phone", color = 0xFFE8590C.toInt(), sortOrder = 3),
    ).map { it.copy(uid = Uids.account(it.name)) }

    private val expense = listOf(
        Triple("Food & Dining", "food", 0xFFE07A5F),
        Triple("Groceries", "grocery", 0xFF6A994E),
        Triple("Transport", "transport", 0xFF3D85C6),
        Triple("Rent", "rent", 0xFF6D597A),
        Triple("Bills & Utilities", "bolt", 0xFFE09F3E),
        Triple("Mobile & Internet", "wifi", 0xFF4A90A4),
        Triple("Shopping", "shopping", 0xFFD1495B),
        Triple("Health", "health", 0xFF2A9D8F),
        Triple("Education", "education", 0xFF577590),
        Triple("Entertainment", "movie", 0xFF9C6ADE),
        Triple("Family", "family", 0xFFE9967A),
        Triple("Gifts & Donations", "gift", 0xFFC06C84),
        Triple("Personal Care", "spa", 0xFFB5838D),
        Triple("Travel", "flight", 0xFF00838F),
        Triple("Other", "other", 0xFF8D99AE),
    )

    private val income = listOf(
        Triple("Salary", "work", 0xFF2E7D32),
        Triple("Business", "business", 0xFF00796B),
        Triple("Freelance", "laptop", 0xFF3949AB),
        Triple("Gifts", "gift", 0xFFC06C84),
        Triple("Profit & Interest", "savings", 0xFFE09F3E),
        Triple("Other", "other", 0xFF8D99AE),
    )

    val categories: List<Category> = (
        expense.mapIndexed { i, (name, icon, color) ->
            Category(name = name, type = EntryType.EXPENSE, icon = icon, color = color.toInt(), sortOrder = i)
        } + income.mapIndexed { i, (name, icon, color) ->
            Category(name = name, type = EntryType.INCOME, icon = icon, color = color.toInt(), sortOrder = i)
        }
        ).map { it.copy(uid = Uids.category(it.type, it.name)) }

    /** Runs once, when the database file is first created. */
    fun seed(db: SupportSQLiteDatabase) {
        accounts.forEach { a ->
            db.execSQL(
                "INSERT INTO accounts (name, icon, color, openingBalance, sortOrder, uid, updatedAt) VALUES (?, ?, ?, ?, ?, ?, 0)",
                arrayOf<Any>(a.name, a.icon, a.color, a.openingBalance, a.sortOrder, a.uid),
            )
        }
        categories.forEach { c ->
            db.execSQL(
                "INSERT INTO categories (name, type, icon, color, sortOrder, uid, updatedAt) VALUES (?, ?, ?, ?, ?, ?, 0)",
                arrayOf<Any>(c.name, c.type.name, c.icon, c.color, c.sortOrder, c.uid),
            )
        }
    }
}
