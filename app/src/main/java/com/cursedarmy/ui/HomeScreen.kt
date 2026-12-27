package com.cursedarmy.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.work.WorkManager
import com.cursedarmy.CursedArmyApp
import com.cursedarmy.data.VmProfile
import com.cursedarmy.service.VncService
import com.cursedarmy.work.InstallWorker
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavController) {
    val context = LocalContext.current
    val db = (context.applicationContext as CursedArmyApp).database
    val profiles by db.vmDao().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = { TopAppBar(title = { Text("CURSEDARMY") }, actions = {
            IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Default.Settings, "Settings") }
        }) },
        floatingActionButton = { FloatingActionButton(onClick = { nav.navigate("wizard") }) { Icon(Icons.Default.Add, "Create VM") } }
    ) { padding ->
        if (profiles.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No virtual machines yet. Tap + to create one.")
            }
        } else LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(profiles, key = { it.id }) { vm ->
                var expanded by remember(vm.id) { mutableStateOf(false) }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable {
                                if (vm.status == "RUNNING") nav.navigate("vnc/${vm.id}")
                            }) {
                                Text(vm.name, style = MaterialTheme.typography.titleMedium)
                                Text("${vm.distroId} • ${vm.desktopId} • ${vm.ramMb} MB RAM", style = MaterialTheme.typography.bodySmall)
                            }
                            AssistChip(onClick = {}, label = { Text(vm.status.replace('_', ' ')) })
                            Box {
                                TextButton(onClick = { expanded = true }) { Text("⋮") }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    DropdownMenuItem(text = { Text("Start / Open") }, onClick = {
                                        expanded = false
                                        val intent = Intent(context, VncService::class.java)
                                            .setAction(VncService.ACTION_START)
                                            .putExtra(VncService.EXTRA_VM_ID, vm.id)
                                        ContextCompat.startForegroundService(context, intent)
                                        nav.navigate("vnc/${vm.id}")
                                    })
                                    DropdownMenuItem(text = { Text("Stop") }, onClick = {
                                        expanded = false
                                        context.startService(Intent(context, VncService::class.java).setAction(VncService.ACTION_STOP))
                                    })
                                    DropdownMenuItem(text = { Text("Reinstall") }, onClick = {
                                        expanded = false
                                        WorkManager.getInstance(context).cancelUniqueWork("install-${vm.id}")
                                        scope.launch {
                                            File(vm.rootfsPath).deleteRecursively()
                                            db.vmDao().update(vm.copy(status = "DOWNLOADING"))
                                            InstallWorker.enqueue(context, vm.id)
                                        }
                                    })
                                    DropdownMenuItem(text = { Text("Delete") }, onClick = {
                                        expanded = false
                                        context.startService(Intent(context, VncService::class.java).setAction(VncService.ACTION_STOP))
                                        scope.launch {
                                            WorkManager.getInstance(context).cancelUniqueWork("install-${vm.id}")
                                            File(vm.rootfsPath).deleteRecursively()
                                            db.vmDao().delete(vm)
                                        }
                                    })
                                }
                            }
                        }
                        if (vm.status == "READY" || vm.status == "RUNNING") {
                            Button(onClick = {
                                val intent = Intent(context, VncService::class.java)
                                    .setAction(VncService.ACTION_START)
                                    .putExtra(VncService.EXTRA_VM_ID, vm.id)
                                ContextCompat.startForegroundService(context, intent)
                                nav.navigate("vnc/${vm.id}")
                            }) { Text("Start desktop") }
                        } else if (vm.status == "NOT_INSTALLED" || vm.status == "ERROR") {
                            Button(onClick = { InstallWorker.enqueue(context, vm.id) }) { Text("Install") }
                        }
                    }
                }
            }
        }
    }
}
