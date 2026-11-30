package com.company.attendants.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.company.attendants.domain.model.AppLanguage

object BrandColors {
    val EmeraldPrimary = Color(0xFF0E6B64)
    val EmeraldDark = Color(0xFF094742)
    val EmeraldContainer = Color(0xFFD6F3EE)
    val GoldAccent = Color(0xFFC5962E)
    val GoldContainer = Color(0xFFFFF2D6)
    val SuccessGreen = Color(0xFF15803D)
    val WarningAmber = Color(0xFFD97706)
    val DangerRed = Color(0xFFDC2626)
    val InfoBlue = Color(0xFF1D4ED8)
    val SurfaceLight = Color(0xFFF4F7F7)
    val SurfaceDark = Color(0xFF0E1517)
    val CardDark = Color(0xFF172225)
}

private val LightColors = lightColorScheme(
    primary = BrandColors.EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = BrandColors.EmeraldContainer,
    onPrimaryContainer = BrandColors.EmeraldDark,
    secondary = BrandColors.GoldAccent,
    onSecondary = Color.White,
    secondaryContainer = BrandColors.GoldContainer,
    onSecondaryContainer = Color(0xFF423000),
    background = BrandColors.SurfaceLight,
    onBackground = Color(0xFF102022),
    surface = Color.White,
    onSurface = Color(0xFF102022),
    surfaceVariant = Color(0xFFE7EFEF),
    onSurfaceVariant = Color(0xFF465B5E),
    error = BrandColors.DangerRed
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4FD1C5),
    onPrimary = Color(0xFF003733),
    primaryContainer = Color(0xFF0D4F49),
    onPrimaryContainer = Color(0xFFBFF5EC),
    secondary = Color(0xFFE9BF5A),
    onSecondary = Color(0xFF3E2D00),
    secondaryContainer = Color(0xFF564007),
    onSecondaryContainer = Color(0xFFFFE7AE),
    background = BrandColors.SurfaceDark,
    onBackground = Color(0xFFEAF2F2),
    surface = BrandColors.CardDark,
    onSurface = Color(0xFFEAF2F2),
    surfaceVariant = Color(0xFF223135),
    onSurfaceVariant = Color(0xFFA9BEBF),
    error = Color(0xFFF87171)
)

@Composable
fun AttendantsTheme(
    darkTheme: Boolean,
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val direction = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
    }
}

@Composable
fun KpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 28.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}
