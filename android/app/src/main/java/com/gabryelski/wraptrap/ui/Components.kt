package com.gabryelski.wraptrap.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The basic focusable button for a 10-foot UI. Focus is the *only* affordance a remote
 * gives the user, so the focused state is unmistakable: it grows, fills with the accent
 * colour and gets a white outline.
 */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = WrapColors.Green,
    autoFocus: Boolean = false,
) {
    val requester = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "scale")
    val fill by animateColorAsState(if (focused) accent else WrapColors.Surface, label = "fill")
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .heightIn(min = 60.dp)
            .scale(scale)
            .clip(shape)
            .background(fill)
            .border(
                BorderStroke(
                    if (focused) 3.dp else 1.dp,
                    if (focused) WrapColors.Focus else WrapColors.Outline,
                ),
                shape,
            )
            .focusRequester(requester)
            // onFocusChanged must sit *before* the focusable that clickable adds.
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            color = if (focused) Color.Black else WrapColors.OnSurface,
        )
    }
}
