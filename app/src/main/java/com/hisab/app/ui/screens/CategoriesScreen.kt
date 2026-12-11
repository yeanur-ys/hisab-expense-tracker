package com.hisab.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.hisab.app.AppViewModel
import com.hisab.app.data.db.Category
import com.hisab.app.data.db.EntryType
import com.hisab.app.data.db.label
import com.hisab.app.ui.components.*
import com.hisab.app.ui.theme.SwatchColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(vm: AppViewModel, nav: NavController) {
    val all by vm.categories.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    var typeName by rememberSaveable { mutableStateOf(EntryType.EXPENSE.name) }
    val type = EntryType.valueOf(typeName)
    val categories = all.filter { it.type == type }

    var editing by remember { mutableStateOf<Category?>(null) }
    var adding by remember { mutableStateOf(false) }

    AppScaffold(
        title = "Categories",
        onBack = { nav.popBackStack() },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Add category") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(EntryType.EXPENSE, EntryType.INCOME).forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = type == t,
                            onClick = { typeName = t.name },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            icon = {},
                        ) { Text(t.label) }
                    }
                }
            }
            if (categories.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Category,
                        title = "No ${type.label.lowercase()} categories",
                        message = "Add one to start sorting your transactions.",
                    )
                }
            } else {
                item {
                    SectionCard {
                        categories.forEachIndexed { i, c ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                Modifier.fillMaxWidth().clickable { editing = c }.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconBadge(AppIcons.category(c.icon), Color(c.color))
                                Spacer(Modifier.width(12.dp))
                                Text(c.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                val count = entries.count { it.categoryId == c.id }
                                if (count > 0) {
                                    Text(
                                        "$count",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (adding || editing != null) {
        val target = editing
        CategoryDialog(
            initial = target,
            type = type,
            usage = target?.let { c -> entries.count { it.categoryId == c.id } } ?: 0,
            onSave = { c ->
                val order = target?.sortOrder ?: ((all.filter { it.type == c.type }.maxOfOrNull { it.sortOrder } ?: 0) + 1)
                vm.saveCategory(c.copy(sortOrder = order))
            },
            onDelete = { target?.let { vm.deleteCategory(it.id) } },
            onDismiss = {
                adding = false
                editing = null
            },
        )
    }
}

@Composable
private fun CategoryDialog(
    initial: Category?,
    type: EntryType,
    usage: Int,
    onSave: (Category) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var icon by remember { mutableStateOf(initial?.icon ?: "other") }
    var color by remember { mutableStateOf(initial?.color ?: SwatchColors[4]) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New ${type.label.lowercase()} category" else "Edit category") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(AppIcons.category(icon), Color(color), 48.dp)
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                IconPicker(selected = icon, onSelect = { icon = it }, icons = AppIcons.categories, tint = Color(color))
                Text("Color", style = MaterialTheme.typography.labelLarge)
                ColorPicker(selected = color, onSelect = { color = it }, colors = SwatchColors)
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        Category(
                            id = initial?.id ?: 0,
                            name = name.trim(),
                            type = initial?.type ?: type,
                            icon = icon,
                            color = color,
                            sortOrder = initial?.sortOrder ?: 0,
                        ),
                    )
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete ${initial?.name ?: "category"}?",
            message = if (usage > 0) {
                "$usage transaction${if (usage == 1) "" else "s"} will be kept and marked Uncategorized."
            } else {
                "This can't be undone."
            },
            confirmLabel = "Delete",
            onConfirm = {
                onDelete()
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
