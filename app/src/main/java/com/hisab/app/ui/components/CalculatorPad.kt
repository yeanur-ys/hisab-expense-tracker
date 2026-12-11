package com.hisab.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hisab.app.domain.Calculator
import com.hisab.app.ui.theme.tabular
import java.math.BigDecimal

/** A button under the keypad that copies the result into a field ("Use as quantity"). */
data class CalculatorTarget(val label: String, val onApply: (BigDecimal) -> Unit)

/**
 * Arithmetic keypad: + − × ÷ % = C ⌫.
 * The expression is owned by the caller so it survives rotation; the result is shown live.
 */
@Composable
fun CalculatorPad(
    expression: String,
    onExpressionChange: (String) -> Unit,
    targets: List<CalculatorTarget>,
    modifier: Modifier = Modifier,
) {
    val result = Calculator.evaluate(expression)
    val resultText = result?.let { Calculator.display(it) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(12.dp)) {
            // Display
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    expression.ifEmpty { "0" },
                    style = MaterialTheme.typography.headlineSmall.tabular(),
                    maxLines = 2,
                    textAlign = TextAlign.End,
                )
                Text(
                    if (resultText != null && resultText != expression) "= $resultText" else " ",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(8.dp))

            val rows = listOf(
                listOf("C", "⌫", "%", "÷"),
                listOf("7", "8", "9", "×"),
                listOf("4", "5", "6", "−"),
                listOf("1", "2", "3", "+"),
                listOf("00", "0", ".", "="),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { key ->
                            CalcKey(
                                key = key,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onExpressionChange(
                                        when (key) {
                                            "C" -> ""
                                            "⌫" -> Calculator.backspace(expression)
                                            "=" -> resultText ?: expression
                                            "00" -> Calculator.press(Calculator.press(expression, '0'), '0')
                                            else -> Calculator.press(expression, key[0])
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (targets.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    targets.forEach { target ->
                        FilledTonalButton(
                            onClick = { result?.let(target.onApply) },
                            enabled = result != null,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f),
                        ) { Text(target.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalcKey(key: String, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val isOperator = key in setOf("÷", "×", "−", "+", "%")
    val (container, content) = when {
        key == "=" -> scheme.primary to scheme.onPrimary
        key == "C" -> scheme.errorContainer to scheme.onErrorContainer
        isOperator || key == "⌫" -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.surfaceContainerLowest to scheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = container,
        contentColor = content,
        modifier = modifier.height(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (key == "⌫") {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Delete", modifier = Modifier.size(20.dp))
            } else {
                Text(
                    key,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (content == Color.Unspecified) scheme.onSurface else content,
                )
            }
        }
    }
}
