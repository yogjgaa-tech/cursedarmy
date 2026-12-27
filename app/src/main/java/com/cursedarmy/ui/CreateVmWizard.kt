package com.cursedarmy.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.cursedarmy.CursedArmyApp
import com.cursedarmy.data.DistroCatalog
import com.cursedarmy.data.DesktopCatalog
import com.cursedarmy.data.VmProfile
import com.cursedarmy.work.InstallWorker
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateVmWizard(nav: NavController) {
    val context = LocalContext.current
    val db = (context.applicationContext as CursedArmyApp).database
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var distro by remember { mutableStateOf("ubuntu") }
    var desktop by remember { mutableStateOf("xfce") }
    var ram by remember { mutableIntStateOf(2048) }
    var cores by remember { mutableIntStateOf(2) }
    var name by remember { mutableStateOf("My Linux") }
    Scaffold(topBar = { TopAppBar(title = { Text("Create virtual machine") }) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Step ${step + 1} of 3", style = MaterialTheme.typography.titleMedium)
            when (step) {
                0 -> {
                    Text("Choose ARM64 distribution")
                    DistroCatalog.all.forEach { item ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(selected = distro == item.id, onClick = { distro = item.id })
                            Column {
                                Text(item.displayName)
                                Text(item.id, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                1 -> {
                    Text("Choose desktop environment")
                    DesktopCatalog.all.forEach { item ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(selected = desktop == item.id, onClick = { desktop = item.id })
                            Text(item.displayName)
                        }
                    }
                }
                else -> {
                    OutlinedTextField(name, { name = it }, label = { Text("Profile name") }, modifier = Modifier.fillMaxWidth())
                    Text("Memory: $ram MB")
                    Slider(value = ram.toFloat(), onValueChange = { ram = it.toInt() }, valueRange = 1024f..6144f, steps = 4)
                    Text("CPU preference: $cores cores")
                    Slider(value = cores.toFloat(), onValueChange = { cores = it.toInt() }, valueRange = 1f..8f, steps = 6)
                    Text("VM data is stored in app-private storage.")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step > 0) OutlinedButton(onClick = { step-- }) { Text("Back") }
                Button(onClick = {
                    if (step < 2) step++ else scope.launch {
                        val id = UUID.randomUUID().toString()
                        val root = File(context.filesDir, "vms/$id").apply { mkdirs() }
                        val profile = VmProfile(
                            id = id, name = name.ifBlank { "Linux VM" }, distroId = distro,
                            desktopId = desktop, ramMb = ram, cpuCores = cores,
                            rootfsPath = root.absolutePath, status = "DOWNLOADING"
                        )
                        db.vmDao().upsert(profile)
                        InstallWorker.enqueue(context, id)
                        nav.popBackStack()
                    }
                }) { Text(if (step == 2) "Create and install" else "Next") }
            }
        }
    }
}
