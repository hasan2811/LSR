package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrandEmeraldBorder
import com.example.ui.theme.MyApplicationTheme

/**
 * HSSE Tech Brand Logo Component (e.Obs & LSR)
 *
 * Dual-tone design from HSSE Tech / e.Obs:
 * - Top: Construction Safety Helmet (Hard Hat) in Emerald (#059669)
 * - Bottom: Industrial Cogwheel / Half-Gear in Charcoal (#262626)
 * - Wrapped on crisp white badge surface when displayed via HseBrandBadge
 */
@Composable
fun HseBrandLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    tint: Color = Color.Unspecified,
    contentDescription: String? = "HSSE Tech Logo"
) {
    Icon(
        painter = painterResource(id = R.drawable.ic_hse_logo),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size)
    )
}

/**
 * Elevated Brand Badge with clean HSSE Tech surface & subtle emerald frame.
 */
@Composable
fun HseBrandBadge(
    modifier: Modifier = Modifier,
    logoSize: Dp = 30.dp,
    containerSize: Dp = 48.dp,
    badgeShape: RoundedCornerShape = RoundedCornerShape(14.dp),
    backgroundColor: Color = Color.White,
    borderColor: Color = BrandEmeraldBorder,
    logoTint: Color = Color.Unspecified
) {
    Surface(
        modifier = modifier.size(containerSize),
        shape = badgeShape,
        color = backgroundColor,
        border = BorderStroke(1.5.dp, borderColor),
        shadowElevation = 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            HseBrandLogo(
                size = logoSize,
                tint = logoTint,
                contentDescription = null
            )
        }
    }
}

/**
 * Full Brand Header Row with Logo Badge + HSSE Tech Title Typography
 */
@Composable
fun HseBrandHeader(
    modifier: Modifier = Modifier,
    title: String = "HSSE TECH",
    subtitle: String = "e.Obs & LSR Smart Assurance",
    onPrimaryContainer: Boolean = false
) {
    val titleColor = if (onPrimaryContainer) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val subtitleColor = if (onPrimaryContainer) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
    val badgeBg = if (onPrimaryContainer) Color.White else Color.White
    val badgeBorder = if (onPrimaryContainer) Color.White.copy(alpha = 0.4f) else BrandEmeraldBorder

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        HseBrandBadge(
            containerSize = 48.dp,
            logoSize = 32.dp,
            backgroundColor = badgeBg,
            borderColor = badgeBorder
        )

        Spacer(modifier = Modifier.width(12.dp))

        androidx.compose.foundation.layout.Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp
                ),
                color = titleColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
fun HseBrandLogoPreview() {
    MyApplicationTheme {
        Surface(modifier = Modifier.padding(16.dp)) {
            androidx.compose.foundation.layout.Column(
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
            ) {
                HseBrandHeader()
                HseBrandLogo(size = 64.dp)
            }
        }
    }
}
