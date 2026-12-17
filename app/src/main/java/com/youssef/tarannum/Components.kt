package com.youssef.tarannum

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** A card: 22 dp, the surface colour, 18 dp inside. */
@Composable
fun TarannumCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 6.dp)
    ) {
        content()
    }
}

/** The small grey label above a card. */
@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 18.dp, bottom = 8.dp),
        textAlign = TextAlign.Start
    )
}

/** The filled field: no border, 14 dp radius, the fill colour from the sheet. */
@Composable
fun TarannumField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(Tokens.Red),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                inner()
            }
        }
    )
}

/** A pill button: filled red, or the card colour. */
@Composable
fun Pill(
    text: String,
    filled: Boolean = true,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (filled) Tokens.Red else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (filled) Color.White else MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp
        )
    }
}

/** A hairline between the rows of a grouped list. */
@Composable
fun RowDivider(start: Dp = 68.dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = start)
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}

@Composable
fun CircleControlButton(
    size: Dp,
    backgroundAlpha: Float = 0.42f,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = backgroundAlpha))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun PlayIcon(iconSize: Dp = 28.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val width = size.width
        val height = size.height
        val path = Path().apply {
            moveTo(width * 0.25f, height * 0.15f)
            lineTo(width * 0.85f, height * 0.50f)
            lineTo(width * 0.25f, height * 0.85f)
            close()
        }
        drawPath(path, color = Color.White)
    }
}

@Composable
fun PauseIcon(iconSize: Dp = 28.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val width = size.width
        val height = size.height
        val barWidth = width * 0.22f
        val barHeight = height * 0.68f
        val top = (height - barHeight) / 2f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(width * 0.22f, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(width * 0.56f, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }
}

@Composable
fun NextIcon(iconSize: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val width = size.width
        val height = size.height
        val path = Path().apply {
            moveTo(width * 0.15f, height * 0.2f)
            lineTo(width * 0.55f, height * 0.5f)
            lineTo(width * 0.15f, height * 0.8f)
            close()
        }
        drawPath(path, color = Color.White)
        drawRect(
            color = Color.White,
            topLeft = Offset(width * 0.6f, height * 0.2f),
            size = Size(width * 0.1f, height * 0.6f)
        )
    }
}

@Composable
fun PrevIcon(iconSize: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val width = size.width
        val height = size.height
        val path = Path().apply {
            moveTo(width * 0.85f, height * 0.2f)
            lineTo(width * 0.45f, height * 0.5f)
            lineTo(width * 0.85f, height * 0.8f)
            close()
        }
        drawPath(path, color = Color.White)
        drawRect(
            color = Color.White,
            topLeft = Offset(width * 0.3f, height * 0.2f),
            size = Size(width * 0.1f, height * 0.6f)
        )
    }
}

/** Artwork fetched once and kept, so a list does not fetch the same cover again. */
@Composable
fun Artwork(url: String?, size: Dp, corner: Dp = 10.dp) {
    var image by remember(url) { mutableStateOf(url?.let { Art.cached(it) }) }
    LaunchedEffect(url) {
        if (url != null && image == null) {
            image = withContext(Dispatchers.IO) { runCatching { Art.load(url) }.getOrNull() }
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val shown = image
        if (shown != null) {
            Image(
                bitmap = shown,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

fun formatTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
