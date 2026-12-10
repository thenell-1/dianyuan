package com.fengkao.timetable.ui.onboarding

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.fengkao.timetable.ui.theme.BrandGreen
import com.fengkao.timetable.ui.theme.InkDark
import com.fengkao.timetable.ui.theme.InkMid
import com.fengkao.timetable.ui.theme.SheetColor

internal data class GuideMessage(
    val title: String,
    val detail: String,
    val actionLabel: String,
    val onDismiss: () -> Unit,
)

@Composable
internal fun GuideAnchor(
    message: GuideMessage?,
    modifier: Modifier = Modifier,
    preferAbove: Boolean = false,
    content: @Composable (Modifier) -> Unit,
) {
    if (message == null) {
        content(modifier)
        return
    }
    val margin = with(LocalDensity.current) { 12.dp.roundToPx() }
    val placement = remember(margin, preferAbove) { GuidePopupPosition(margin, preferAbove) }
    Box(modifier, propagateMinConstraints = true) {
        content(Modifier.border(2.dp, BrandGreen, RoundedCornerShape(17.dp)))
        Popup(
            popupPositionProvider = placement,
            properties = PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false),
        ) {
            GuideCard(message, Modifier.widthIn(max = 300.dp))
        }
    }
}

internal class GuidePopupPosition(
    private val spacing: Int,
    private val preferAbove: Boolean,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val availableX = (windowSize.width - popupContentSize.width - spacing).coerceAtLeast(spacing)
        val availableY = (windowSize.height - popupContentSize.height - spacing).coerceAtLeast(spacing)
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(spacing, availableX)
        val above = anchorBounds.top - popupContentSize.height - spacing
        val below = anchorBounds.bottom + spacing
        val y = when {
            preferAbove && above >= spacing -> above
            below <= availableY -> below
            else -> above.coerceIn(spacing, availableY)
        }
        return IntOffset(x, y)
    }
}

@Composable
internal fun GuideCard(message: GuideMessage, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(19.dp)
    Surface(
        modifier = modifier.border(1.dp, BrandGreen.copy(alpha = 0.5f), shape),
        color = SheetColor.copy(alpha = 1f),
        shape = shape,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(message.title, color = InkDark, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(message.detail, color = InkMid, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
            TextButton(onClick = message.onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(message.actionLabel)
            }
        }
    }
}
