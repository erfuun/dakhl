package com.hesab.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hesab.app.ui.theme.AppleTheme

@Composable
fun AppleGroupedCard(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 14.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(cornerRadius),
    color = AppleTheme.colors.cardBackground,
    contentColor = AppleTheme.colors.label,
  ) {
    Column(modifier = Modifier.fillMaxWidth(), content = content)
  }
}

@Composable
fun AppleHairlineDivider(
  modifier: Modifier = Modifier,
  insetStart: Dp = 0.dp,
) {
  HorizontalDivider(
    modifier = modifier.padding(start = insetStart),
    thickness = 0.5.dp,
    color = AppleTheme.colors.separator,
  )
}

@Composable
fun AppleSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
) {
  Text(
    text = title,
    style = MaterialTheme.typography.labelMedium,
    color = AppleTheme.colors.secondaryLabel,
    modifier = modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
  )
}

@Composable
fun <T> AppleSegmentedControl(
  options: List<T>,
  selected: T,
  labelFor: (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = AppleTheme.colors
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .height(38.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(colors.fill)
        .padding(3.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    for (option in options) {
      val isSelected = option == selected
      val pillColor by
        animateColorAsState(
          targetValue = if (isSelected) colors.elevatedBackground else Color.Transparent,
          label = "segment_bg",
        )
      val textColor by
        animateColorAsState(
          targetValue = if (isSelected) colors.label else colors.secondaryLabel,
          label = "segment_fg",
        )
      Box(
        modifier =
          Modifier.weight(1f)
            .height(32.dp)
            .then(
              if (isSelected) {
                Modifier.shadow(elevation = 1.5.dp, shape = RoundedCornerShape(8.dp))
              } else {
                Modifier
              }
            )
            .clip(RoundedCornerShape(8.dp))
            .background(pillColor)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) {
              onSelect(option)
            },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = labelFor(option),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
          color = textColor,
        )
      }
    }
  }
}
