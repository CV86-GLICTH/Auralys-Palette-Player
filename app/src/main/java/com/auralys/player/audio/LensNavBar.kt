package com.auralys.player.ui.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralys.player.ui.theme.*
import kotlin.math.roundToInt

data class NavTabItem(val label: String, val icon: ImageVector)

@Composable
fun LensNavBar(
    selectedIndex: Int,
    isLiquidGlass: Boolean,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf(
        NavTabItem("Beranda", Icons.Rounded.Home),
        NavTabItem("Cari", Icons.Rounded.Search),
        NavTabItem("Pustaka", Icons.Rounded.LibraryMusic)
    )

    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }

    LaunchedEffect(selectedIndex) {
        if (!isHolding) dragFraction = selectedIndex.toFloat()
    }

    val animatedFraction by animateFloatAsState(
        targetValue = dragFraction,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
        label = "lensPosition"
    )
    val lensScale by animateFloatAsState(
        targetValue = if (isHolding) 1.18f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "lensScale"
    )

    val containerBrush = if (isLiquidGlass) {
        Brush.verticalGradient(listOf(Color(0x662E0705), Color(0x99210100)))
    } else {
        Brush.verticalGradient(listOf(BistreSurface, BistreSurface))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(CircleShape)
            .background(containerBrush)
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(listOf(GlassHighlight, IndianRedMuted, GlassHighlight)),
                shape = CircleShape
            )
            .onSizeChanged { barWidthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isHolding = true },
                    onDragEnd = {
                        isHolding = false
                        val snapped = dragFraction.roundToInt().coerceIn(0, tabs.lastIndex)
                        dragFraction = snapped.toFloat()
                        onSelectTab(snapped)
                    },
                    onDragCancel = { isHolding = false },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (barWidthPx > 0f) {
                            val tabWidth = barWidthPx / tabs.size
                            dragFraction = (dragFraction + dragAmount.x / tabWidth)
                                .coerceIn(0f, tabs.lastIndex.toFloat())
                        }
                    }
                )
            }
    ) {
        val tabWidthPx = if (barWidthPx > 0f) barWidthPx / tabs.size else 0f

        // Kapsul Lensa Melayang
        if (tabWidthPx > 0f) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((animatedFraction * tabWidthPx).roundToInt(), 0) }
                    .width(with(androidx.compose.ui.platform.LocalDensity.current) { tabWidthPx.toDp() })
                    .fillMaxHeight()
                    .padding(6.dp)
                    .scale(lensScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ButterText.copy(alpha = if (isHolding) 0.35f else 0.22f),
                                IndianRedMuted.copy(alpha = 0.30f),
                                GarnetDeep.copy(alpha = 0.18f)
                            )
                        )
                    )
                    .border(1.2.dp, ButterText.copy(alpha = 0.7f), CircleShape)
            )
        }

        // Item Navigasi
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, item ->
                val isSelected = animatedFraction.roundToInt() == index
                val contentColor = if (isSelected) ButterText else ButterText.copy(alpha = 0.55f)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(index) {
                            detectTapGestures(
                                onPress = {
                                    isHolding = true
                                    dragFraction = index.toFloat()
                                    tryAwaitRelease()
                                    isHolding = false
                                    onSelectTab(index)
                                }
                            )
                        }
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = contentColor,
                        modifier = Modifier.size(if (isSelected && isHolding) 26.dp else 22.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        color = contentColor,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
