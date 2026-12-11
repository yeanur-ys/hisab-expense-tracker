package com.hisab.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hisab.app.domain.AccountSummary
import com.hisab.app.domain.CategoryTotal
import com.hisab.app.domain.Currency
import com.hisab.app.domain.Money
import com.hisab.app.ui.theme.LocalMoneyColors
import com.hisab.app.ui.theme.tabular

/** Card header: title on the left, a figure on the right. */
@Composable
fun CardHeader(title: String, trailing: String? = null, trailingColor: Color = Color.Unspecified) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.titleSmall.tabular(),
                color = if (trailingColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else trailingColor,
            )
        }
    }
}

/**
 * Every payment method with its balance at the end of the range and the money in/out during it.
 * Tapping one opens its transactions.
 */
@Composable
fun AccountSummaryCard(
    summaries: List<AccountSummary>,
    currency: Currency,
    onOpen: (AccountSummary) -> Unit,
    title: String = "Payment methods",
) {
    val money = LocalMoneyColors.current
    val total = summaries.sumOf { it.closing }
    SectionCard {
        CardHeader(title, Money.format(total, currency), if (total < 0) money.expense else Color.Unspecified)
        summaries.forEachIndexed { i, s ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(s) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBadge(AppIcons.account(s.account.icon), Color(s.account.color))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.account.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (s.inflow == 0L && s.outflow == 0L) {
                        Text("No activity", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Row {
                            if (s.inflow > 0) {
                                Text("+" + Money.format(s.inflow, currency), style = MaterialTheme.typography.bodySmall.tabular(), color = money.income)
                                Spacer(Modifier.width(8.dp))
                            }
                            if (s.outflow > 0) {
                                Text("-" + Money.format(s.outflow, currency), style = MaterialTheme.typography.bodySmall.tabular(), color = money.expense)
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    Money.format(s.closing, currency),
                    style = MaterialTheme.typography.bodyLarge.tabular(),
                    color = if (s.closing < 0) money.expense else MaterialTheme.colorScheme.onSurface,
                )
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp).size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * Category totals for one type. Categories with nothing recorded are tucked behind
 * "Show all" so the list stays short.
 */
@Composable
fun CategoryTotalsCard(
    title: String,
    rows: List<CategoryTotal>,
    total: Long,
    totalColor: Color,
    currency: Currency,
    onOpen: (CategoryTotal) -> Unit,
) {
    var showAll by rememberSaveable(title) { mutableStateOf(false) }
    val active = rows.filter { it.amount > 0 }
    val hiddenCount = rows.size - active.size
    val visible = if (showAll) rows else active
    SectionCard {
        CardHeader(title, Money.format(total, currency), totalColor)
        if (active.isEmpty() && !showAll) {
            Text(
                "Nothing recorded in this period.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            visible.forEach { row ->
                val color = row.category?.let { Color(it.color) } ?: LocalMoneyColors.current.transfer
                CategoryLine(
                    name = row.name,
                    icon = AppIcons.category(row.category?.icon),
                    color = color,
                    amount = Money.format(row.amount, currency),
                    fraction = if (total > 0) row.amount.toFloat() / total else 0f,
                    detail = if (row.count > 0) "${row.count} transaction${if (row.count == 1) "" else "s"}" else null,
                    onClick = { onOpen(row) },
                )
            }
        }
        if (hiddenCount > 0) {
            TextButton(
                onClick = { showAll = !showAll },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) { Text(if (showAll) "Hide empty categories" else "Show all categories ($hiddenCount empty)") }
        } else {
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Icon, name, share of total and amount, with a thin bar underneath. */
@Composable
fun CategoryLine(
    name: String,
    icon: ImageVector,
    color: Color,
    amount: String,
    fraction: Float,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, color, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (detail != null) {
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    "%.1f%%".format(fraction * 100),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Text(amount, style = MaterialTheme.typography.bodyMedium.tabular())
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            )
        }
    }
}
