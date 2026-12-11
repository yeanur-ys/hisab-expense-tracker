package com.hisab.app.domain

import com.hisab.app.data.db.Category
import com.hisab.app.data.db.Entry
import com.hisab.app.data.db.EntryType

/** A category's total in a range. [category] is null for transactions whose category was deleted. */
data class CategoryTotal(val category: Category?, val amount: Long, val count: Int) {
    val name: String get() = category?.name ?: "Uncategorized"
}

object Reports {

    /**
     * Totals for every category of [type], including ones with nothing recorded, largest first.
     * Uncategorized appears only when it has transactions.
     */
    fun categoryTotals(rangeEntries: List<Entry>, categories: List<Category>, type: EntryType): List<CategoryTotal> {
        val ofType = rangeEntries.filter { it.type == type }
        val grouped = ofType.groupBy { it.categoryId }
        val known = categories.filter { it.type == type }
        val knownIds = known.map { it.id }.toSet()
        val rows = known.map { c ->
            val list = grouped[c.id].orEmpty()
            CategoryTotal(c, list.sumOf { it.amount }, list.size)
        }
        val orphans = ofType.filter { it.categoryId == null || it.categoryId !in knownIds }
        val uncategorized = if (orphans.isEmpty()) emptyList() else listOf(CategoryTotal(null, orphans.sumOf { it.amount }, orphans.size))
        return (rows + uncategorized).sortedWith(
            compareByDescending<CategoryTotal> { it.amount }.thenBy { it.category?.sortOrder ?: Int.MAX_VALUE },
        )
    }
}
