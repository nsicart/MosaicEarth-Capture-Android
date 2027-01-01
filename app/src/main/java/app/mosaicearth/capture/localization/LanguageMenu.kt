package app.mosaicearth.capture.localization

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.mosaicearth.capture.R
import app.mosaicearth.capture.ui.MosaicColors

@Composable
fun LanguageMenu(modifier: Modifier = Modifier) {
    val activity = LocalActivity.current ?: return
    val selected = AppLanguage.current(activity)
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { expanded = true }) {
            Icon(
                Icons.Default.Language,
                contentDescription = stringResource(R.string.language_choose),
                tint = MosaicColors.Lime,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(selected.displayName ?: stringResource(R.string.language_system), color = MosaicColors.TextPrimary)
            Icon(Icons.Default.ExpandMore, contentDescription = null, tint = MosaicColors.Lime)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for (language in AppLanguage.entries) {
                DropdownMenuItem(
                    text = { Text(language.displayName ?: stringResource(R.string.language_system)) },
                    trailingIcon = if (language == selected) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = MosaicColors.Lime) }
                    } else null,
                    onClick = {
                        expanded = false
                        AppLanguage.select(activity, language)
                    },
                )
            }
        }
    }
}
