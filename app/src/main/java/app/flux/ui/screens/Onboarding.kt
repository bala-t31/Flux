package app.flux.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.flux.AppContainer
import app.flux.R
import app.flux.ui.components.IconBadge
import app.flux.ui.components.PrimaryButton
import app.flux.ui.components.SecondaryButton
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import kotlinx.coroutines.launch

/**
 * First launch: what Flux does, then the one permission it can't work without (Usage access).
 * Also offers restoring a backup for people coming from another phone.
 */
@Composable
fun Onboarding(container: AppContainer, hasAccess: Boolean, onDone: () -> Unit) {
    val c = Flux.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val r = container.backup.restore(uri)
            if (r.isSuccess) container.backup.restart() else error = "Couldn't restore: ${r.exceptionOrNull()?.message}"
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF0B0B0F)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_flux), null, tint = c.accent, modifier = Modifier.size(52.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text("Welcome to Flux", style = FluxType.largeTitle, color = c.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Every megabyte, every app, kept for years — beautifully.",
            style = FluxType.body, color = c.textSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(30.dp))
        Column(verticalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxWidth()) {
            Feature(R.drawable.ic_history, "A history that never fades", "Flux saves usage every hour, so nothing is lost when Android forgets.")
            Feature(R.drawable.ic_apps, "Every app, in detail", "Foreground vs background, mobile vs Wi-Fi, hour by hour.")
            Feature(R.drawable.ic_plan, "Your plan, under control", "Daily quota ring, a forecast, and alerts before you run out.")
            Feature(R.drawable.ic_speed, "Live speed & speed test", "Speed in your status bar and a test whenever you want.")
        }
        Spacer(Modifier.height(30.dp))
        Text(
            if (hasAccess) "Usage access is on. You're all set."
            else "Flux needs Usage access to read data usage. Find Flux in the list and switch it on. Nothing leaves your phone.",
            style = FluxType.caption, color = if (hasAccess) c.accent else c.textSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        if (hasAccess) {
            PrimaryButton("Get started", onClick = onDone)
        } else {
            PrimaryButton("Allow usage access") {
                runCatching { context.startActivity(container.stats.usageAccessIntent()) }
            }
        }
        Spacer(Modifier.height(10.dp))
        SecondaryButton("Restore from a backup") { restore.launch(arrayOf("*/*")) }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = FluxType.caption, color = c.danger, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Feature(icon: Int, title: String, text: String) {
    val c = Flux.colors
    Row(verticalAlignment = Alignment.Top) {
        IconBadge(icon, c.accent)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = FluxType.bodyStrong, color = c.textPrimary)
            Text(text, style = FluxType.caption, color = c.textSecondary)
        }
    }
}
