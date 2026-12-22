package com.ausha.receiver

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val Ink = Color(0xFF08080B)
private val Surface = Color(0xFF121116)
private val SurfaceRaised = Color(0xFF191820)
private val Line = Color(0xFF272530)
private val LineSoft = Color(0xFF1D1C24)
private val Paper = Color(0xFFFFF5F5)
private val PaperMuted = Color(0xFFCFC4C6)
private val Good = Color(0xFF86C39B)

val AushaDarkColors = darkColorScheme(
    primary = Paper,
    onPrimary = Ink,
    primaryContainer = SurfaceRaised,
    onPrimaryContainer = Paper,
    secondary = PaperMuted,
    onSecondary = Ink,
    secondaryContainer = SurfaceRaised,
    onSecondaryContainer = Paper,
    tertiary = Good,
    onTertiary = Ink,
    background = Ink,
    onBackground = Paper,
    surface = Surface,
    onSurface = Paper,
    surfaceVariant = SurfaceRaised,
    onSurfaceVariant = PaperMuted,
    surfaceTint = Paper,
    inverseSurface = Paper,
    inverseOnSurface = Ink,
    outline = Line,
    outlineVariant = LineSoft,
    scrim = Color(0xFF000000),
    surfaceBright = SurfaceRaised,
    surfaceDim = Ink,
    surfaceContainerLowest = Ink,
    surfaceContainerLow = Surface,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceRaised,
    surfaceContainerHighest = SurfaceRaised,
)

@Composable
fun AushaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AushaDarkColors, content = content)
}

@Composable
fun AushaFilledButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val background = if (enabled) Color.White else Color(0xFF3A3A3A)
    val labelColor = if (enabled) Color.Black else Color(0xFFB0B0B0)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = labelColor,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun AushaRoundAction(
    @DrawableRes icon: Int,
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    engaged: Boolean = false,
) {
    val background = if (engaged) Color.White.copy(alpha = 0.18f) else Color.White
    val iconTint = if (engaged) Color.White else Color.Black
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(background)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
