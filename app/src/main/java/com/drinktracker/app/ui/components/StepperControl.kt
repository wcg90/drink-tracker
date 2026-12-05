package com.drinktracker.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LargeDrinkStepper(
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDecrement()
            },
            enabled = decrementEnabled,
            modifier = Modifier
                .size(64.dp)
                .semantics { contentDescription = "Decrease drink count" },
        ) {
            Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
        }

        AnimatedContent(
            targetState = valueText,
            transitionSpec = {
                (fadeIn(motion.fastEffectsSpec()) +
                    scaleIn(initialScale = 0.85f, animationSpec = motion.fastSpatialSpec()))
                    .togetherWith(fadeOut(motion.fastEffectsSpec()))
            },
            label = "LargeDrinkCount",
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.defaultMinSize(minWidth = 64.dp),
            )
        }

        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onIncrement()
            },
            modifier = Modifier
                .size(64.dp)
                .semantics { contentDescription = "Increase drink count" },
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CompactDrinkStepper(
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementEnabled: Boolean,
    decrementLabel: String,
    incrementLabel: String,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 40.dp,
) {
    val haptics = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onDecrement()
            },
            enabled = decrementEnabled,
            modifier = Modifier
                .size(buttonSize)
                .semantics { contentDescription = decrementLabel },
        ) {
            Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }

        AnimatedContent(
            targetState = valueText,
            transitionSpec = {
                fadeIn(motion.fastEffectsSpec()).togetherWith(fadeOut(motion.fastEffectsSpec()))
            },
            label = "CompactDrinkCount",
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.defaultMinSize(minWidth = 36.dp),
            )
        }

        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onIncrement()
            },
            modifier = Modifier
                .size(buttonSize)
                .semantics { contentDescription = incrementLabel },
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
