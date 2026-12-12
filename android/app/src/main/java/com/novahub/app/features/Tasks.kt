package com.novahub.app.features

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.ui.*

@Composable
fun TasksScreen(nav: NavController) {
    var text by remember { mutableStateOf("") }
    val tasks = G.prefs.tasks
    val pending = tasks.count { !it.second }
    fun add() { if (text.isNotBlank()) { G.prefs.saveTasks(listOf(text.trim() to false) + tasks); text = "" } }
    ScreenScaffold("Tareas", { nav.popBackStack() }, actions = {
        if (tasks.any { it.second }) TextButton(onClick = { G.prefs.saveTasks(tasks.filter { !it.second }) }) { Text("Limpiar hechas") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it }, Modifier.weight(1f), singleLine = true, label = { Text("Nueva tarea") })
                Button(onClick = { add() }) { Text("➕") }
            }
            Text(if (tasks.isEmpty()) "Sin tareas. ¡Agrega la primera!" else "Pendientes: $pending de ${tasks.size}", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(tasks) { i, t ->
                    NeonCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(t.second, { c -> G.prefs.saveTasks(tasks.mapIndexed { j, x -> if (j == i) x.first to c else x }) })
                            Text(t.first, Modifier.weight(1f), textDecoration = if (t.second) TextDecoration.LineThrough else null)
                            TextButton(onClick = { G.prefs.saveTasks(tasks.filterIndexed { j, _ -> j != i }) }) { Text("🗑️") }
                        }
                    }
                }
            }
        }
    }
}
