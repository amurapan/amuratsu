package org.skepsun.kototoro.core.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun DiscoveryArtCard(
    title: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    artwork: @Composable BoxScope.() -> Unit,
) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(20.dp)) {
        Box(contentAlignment = Alignment.BottomStart) {
            artwork()
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color.Transparent, .45f to Color.Black.copy(alpha = .12f), 1f to Color(0xF0161721),
            )))
            Text(title, Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
fun DiscoveryHeading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
