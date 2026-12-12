package app.flux.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.flux.R
import app.flux.service.Notifications
import app.flux.ui.components.glassSurface
import app.flux.ui.components.pressable
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.update.AppUpdate
import app.flux.util.rememberHaptics

/** Glass pop-up shown when the app opens and a new version is available. */
@Composable
fun UpdateDialog(update: AppUpdate, onUpdate: () -> Unit, onLater: () -> Unit) {
    val c = Flux.colors
    val haptics = rememberHaptics()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onLater),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(28.dp)
                .fillMaxWidth()
                .glassSurface(RoundedCornerShape(32.dp))
                .background(c.card.copy(alpha = 0.6f))
                .clickable(remember { MutableInteractionSource() }, indication = null) { }
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF0B0B0F)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_flux), null, tint = c.accent, modifier = Modifier.size(38.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text("Flux ${update.version} is here", style = FluxType.title, color = c.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                Notifications.releaseSummary(update),
                style = FluxType.caption, color = c.textSecondary, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .pressable(onPress = { haptics.confirm() }, onClick = onUpdate)
                    .clip(CircleShape)
                    .background(c.accent)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Update now", style = FluxType.bodyStrong, color = c.onAccent)
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .pressable(onPress = { haptics.tick() }, onClick = onLater)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Later", style = FluxType.bodyStrong, color = c.textSecondary)
            }
        }
    }
}
