package com.toytao.dice.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.toytao.dice.AppViewModel
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.data.AnimationSpeed
import com.toytao.dice.data.AppSettings
import com.toytao.dice.data.DiceColor
import com.toytao.dice.data.ThemeMode
import com.toytao.dice.ui.components.DieView
import com.toytao.dice.ui.components.ScreenTitle
import com.toytao.dice.ui.components.SectionHeader
import com.toytao.dice.ui.components.toPalette
import com.toytao.dice.ui.theme.supportsDynamicColor

/** Appearance, feedback and behaviour preferences, plus the about section. */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    viewModel: AppViewModel,
    contentPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ScreenTitle(stringResource(R.string.settings_title))

        SectionHeader(stringResource(R.string.settings_appearance_header))
        ChoiceRow(
            title = stringResource(R.string.settings_theme),
            options = ThemeMode.entries,
            selected = settings.themeMode,
            label = ::themeModeLabel,
            onSelect = viewModel::setThemeMode,
        )
        if (supportsDynamicColor) {
            SwitchRow(
                title = stringResource(R.string.settings_dynamic_color),
                summary = stringResource(R.string.settings_dynamic_color_summary),
                checked = settings.dynamicColor,
                onCheckedChange = viewModel::setDynamicColor,
            )
        }
        DiceColorRow(selected = settings.diceColor, onSelect = viewModel::setDiceColor)
        ChoiceRow(
            title = stringResource(R.string.settings_animation_speed),
            options = AnimationSpeed.entries,
            selected = settings.animationSpeed,
            label = ::animationSpeedLabel,
            onSelect = viewModel::setAnimationSpeed,
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        SectionHeader(stringResource(R.string.settings_feedback_header))
        SwitchRow(
            title = stringResource(R.string.settings_sound),
            summary = stringResource(R.string.settings_sound_summary),
            checked = settings.soundEnabled,
            onCheckedChange = viewModel::setSoundEnabled,
        )
        SwitchRow(
            title = stringResource(R.string.settings_haptics),
            summary = stringResource(R.string.settings_haptics_summary),
            checked = settings.hapticsEnabled,
            onCheckedChange = viewModel::setHapticsEnabled,
        )
        SwitchRow(
            title = stringResource(R.string.settings_shake),
            summary = stringResource(R.string.settings_shake_summary),
            checked = settings.shakeToRoll,
            onCheckedChange = viewModel::setShakeToRoll,
        )
        SwitchRow(
            title = stringResource(R.string.settings_keep_screen_on),
            summary = stringResource(R.string.settings_keep_screen_on_summary),
            checked = settings.keepScreenOn,
            onCheckedChange = viewModel::setKeepScreenOn,
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        SectionHeader(stringResource(R.string.settings_about_header))
        AboutBlock()
    }
}

@StringRes
private fun themeModeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
}

@StringRes
private fun animationSpeedLabel(speed: AnimationSpeed): Int = when (speed) {
    AnimationSpeed.FAST -> R.string.settings_animation_fast
    AnimationSpeed.NORMAL -> R.string.settings_animation_normal
    AnimationSpeed.OFF -> R.string.settings_animation_off
}

@StringRes
private fun diceColorLabel(color: DiceColor): Int = when (color) {
    DiceColor.IVORY -> R.string.dice_color_ivory
    DiceColor.RED -> R.string.dice_color_red
    DiceColor.BLUE -> R.string.dice_color_blue
    DiceColor.GREEN -> R.string.dice_color_green
    DiceColor.PURPLE -> R.string.dice_color_purple
    DiceColor.BLACK -> R.string.dice_color_black
}

/** A titled group of single-choice chips. */
@Composable
private fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> Int,
    onSelect: (T) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (option in options) {
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(stringResource(label(option))) },
                )
            }
        }
    }
}

/** A full-width row that toggles as a whole, so the touch target is the entire row. */
@Composable
private fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun DiceColorRow(selected: DiceColor, onSelect: (DiceColor) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.settings_dice_color), style = MaterialTheme.typography.titleMedium)
        FlowRow(
            modifier = Modifier
                .selectableGroup()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (color in DiceColor.entries) {
                val name = stringResource(diceColorLabel(color))
                val isSelected = color == selected
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .border(
                            width = 3.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(color) })
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    DieView(
                        type = DieType.D6,
                        value = 5,
                        palette = color.toPalette(),
                        size = 44.dp,
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutBlock() {
    val context = LocalContext.current
    val version = remember(context) { installedVersionName(context) }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.settings_version, version),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.settings_about_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The versionName of the installed app, or an empty string if it cannot be read. */
private fun installedVersionName(context: Context): String =
    try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (e: PackageManager.NameNotFoundException) {
        ""
    }
