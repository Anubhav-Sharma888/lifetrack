package com.lifetrack.app.ui

import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Panic Decoy / Privacy Mask toggle: complements [AppLockGate] so users can showcase streaks,
 * rings, and OLED Liquid Glass UI to friends without exposing private mood reflections or notes.
 */
val LocalPrivacyMaskEnabled = compositionLocalOf { false }

fun maskPrivateText(
    text: String,
    masked: Boolean,
    placeholder: String = "Private note hidden"
): String = if (masked) placeholder else text

fun Modifier.privacyMaskBlur(masked: Boolean): Modifier =
    if (masked && Build.VERSION.SDK_INT >= 31) this.blur(8.dp) else this

@Composable
fun PrivacyMaskToggleButton(
    masked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val almanac = almanacColors()
    IconButton(
        onClick = onToggle,
        modifier = modifier.semantics {
            contentDescription = if (masked) "Show private notes" else "Blur private notes"
        }
    ) {
        Icon(
            imageVector = if (masked) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = null,
            tint = if (masked) almanac.gold else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
