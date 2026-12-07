package dev.nabos.reshare

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var loggedIn by mutableStateOf(false)
    private var targets by mutableStateOf(emptyList<Target>())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Settings(this)
        setContent {
            MaterialTheme {
                SettingsScreen(
                    settings = settings,
                    loggedIn = loggedIn,
                    targets = targets,
                    onLogIn = { startActivity(Intent(this, LoginActivity::class.java)) },
                    onLogOut = { Instagram.logOut(); loggedIn = false },
                    onTry = { startReshare(this, it) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        loggedIn = Instagram.isLoggedIn()
        targets = Targets.list(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    settings: Settings,
    loggedIn: Boolean,
    targets: List<Target>,
    onLogIn: () -> Unit,
    onLogOut: () -> Unit,
    onTry: (String) -> Unit,
) {
    var target by remember { mutableStateOf(settings.target) }
    var extra by remember { mutableStateOf(settings.extra) }
    var number by remember { mutableStateOf(settings.whatsappNumber) }
    var link by remember { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text("Reshare") }) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "In Instagram, tap Share → Reshare on a post or reel. It's downloaded and opened " +
                    "in the messaging app below with the video attached; you just pick the chat and send.",
                style = MaterialTheme.typography.bodyMedium,
            )

            Section("Instagram account")
            Text(
                if (loggedIn) "Logged in: private accounts you follow work too."
                else "Not logged in: public posts only, and Instagram may refuse after a few.",
            )
            if (loggedIn) OutlinedButton(onClick = onLogOut) { Text("Log out") }
            else Button(onClick = onLogIn) { Text("Log in to Instagram") }

            Section("Send to")
            Choice("Ask every time (share sheet)", target == null) {
                target = null; settings.target = null
            }
            targets.forEach { t ->
                Choice(t.label, target == t.component) {
                    target = t.component; settings.target = t.component
                }
            }
            if (target != null && targets.none { it.component == target }) {
                Text("The chosen app isn't installed any more; the share sheet will be used.")
            }
            if (target?.packageName in Targets.WHATSAPP_PACKAGES) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it; settings.whatsappNumber = it },
                    label = { Text("Open this WhatsApp chat directly (optional)") },
                    placeholder = { Text("33612345678: country code, no + or 0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Section("Also add to the message")
            Extra.entries.forEach { e ->
                Choice(e.label, extra == e) { extra = e; settings.extra = e }
            }

            Section("Try a link")
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                placeholder = { Text("https://www.instagram.com/reel/…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { onTry(link) }, enabled = Links.shortcode(link) != null) { Text("Reshare") }
        }
    }
}

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(title, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Choice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 8.dp))
    }
}

