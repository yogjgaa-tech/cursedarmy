package com.cursedarmy.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: NavController) {
    var distro by remember { mutableStateOf("Ubuntu") }
    var desktop by remember { mutableStateOf("XFCE") }
    var portStart by remember { mutableStateOf("5901") }
    var portEnd by remember { mutableStateOf("5910") }
    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }) }) { pad ->
        Column(Modifier.padding(pad).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Default distribution: $distro")
            Text("Default desktop: $desktop")
            OutlinedTextField(portStart, { portStart = it.filter(Char::isDigit) }, label = { Text("VNC first port") })
            OutlinedTextField(portEnd, { portEnd = it.filter(Char::isDigit) }, label = { Text("VNC last port") })
            Text("Storage: app-private files directory")
            Text("Settings are local to this app installation.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = { nav.popBackStack() }) { Text("Done") }
        }
    }
}
