package com.nuri.tv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object NuriColors {
    val Background = Color(0xFF0A0A0A)
    val Surface = Color(0xFF161616)
    val SurfaceFocused = Color(0xFF242424)
    val Yellow = Color(0xFFFFD400)
    val YellowDim = Color(0xFFB89A00)
    val TextPrimary = Color(0xFFF5F5F5)
    val TextSecondary = Color(0xFFB8B8B8)
    val Error = Color(0xFFFF6B6B)
}

/** Focusable TV card with Beitar yellow focus ring. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) NuriColors.SurfaceFocused else NuriColors.Surface)
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) NuriColors.Yellow else Color(0xFF2A2A2A),
                shape = RoundedCornerShape(12.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp)
    ) {
        content()
    }
}

@Composable
fun TvButton(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    focused -> NuriColors.Yellow
                    selected -> Color(0xFF3A3200)
                    else -> NuriColors.Surface
                }
            )
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (selected || focused) NuriColors.Yellow else Color(0xFF2A2A2A),
                shape = RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            color = if (focused) Color.Black else NuriColors.TextPrimary,
            fontSize = 17.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Column(modifier = Modifier.padding(top = 20.dp, bottom = 10.dp)) {
        Text(text, color = NuriColors.Yellow, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}
