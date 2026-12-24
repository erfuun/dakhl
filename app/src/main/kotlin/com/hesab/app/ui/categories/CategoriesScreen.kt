package com.hesab.app.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.model.TransactionType
import com.hesab.app.ui.components.AVAILABLE_CATEGORY_COLORS
import com.hesab.app.ui.components.AVAILABLE_CATEGORY_ICONS
import com.hesab.app.ui.components.AppleGroupedCard
import com.hesab.app.ui.components.AppleHairlineDivider
import com.hesab.app.ui.components.AppleSegmentedControl
import com.hesab.app.ui.components.categoryIconFor
import com.hesab.app.ui.theme.AppleTheme

@Composable
fun CategoriesScreen(
  categories: List<CategoryEntity>,
  snackbarMessage: String?,
  onBack: () -> Unit,
  onAddCategory: (String, TransactionType, String, Long) -> Boolean,
  onDeleteCategory: (CategoryEntity) -> Unit,
  onSnackbarShown: () -> Unit,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val colors = AppleTheme.colors
  var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
  var showAddDialog by remember { mutableStateOf(false) }

  LaunchedEffect(snackbarMessage) {
    if (snackbarMessage != null) {
      snackbarHostState.showSnackbar(snackbarMessage)
      onSnackbarShown()
    }
  }

  val filtered = remember(categories, selectedType) { categories.filter { it.type == selectedType } }

  Scaffold(
    containerColor = colors.groupedBackground,
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .statusBarsPadding()
          .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // iOS Navigation Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .clickable(onClick = onBack)
              .padding(horizontal = 4.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "بازگشت",
            tint = colors.systemBlue,
          )
          Text(
            text = "دخل",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.systemBlue,
          )
        }
        Text(
          text = "دسته‌بندی‌ها",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colors.label,
        )
        Surface(
          onClick = { showAddDialog = true },
          shape = CircleShape,
          color = colors.systemBlue.copy(alpha = 0.12f),
          contentColor = colors.systemBlue,
        ) {
          Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = "دسته جدید",
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      AppleSegmentedControl(
        options = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
        selected = selectedType,
        labelFor = { it.persianLabel },
        onSelect = { selectedType = it },
      )

      LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
          AppleGroupedCard {
            filtered.forEachIndexed { index, category ->
              val tint = Color(category.colorHex)
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier.size(36.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(tint.copy(alpha = 0.14f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = categoryIconFor(category.iconKey),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(19.dp),
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text = category.name,
                  style = MaterialTheme.typography.bodyLarge,
                  color = colors.label,
                  modifier = Modifier.weight(1f),
                )
                if (!category.isDefault) {
                  IconButton(onClick = { onDeleteCategory(category) }) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = "حذف دسته‌بندی",
                      tint = colors.systemRed,
                    )
                  }
                }
              }
              if (index < filtered.lastIndex) {
                AppleHairlineDivider(insetStart = 64.dp)
              }
            }
          }
        }
      }
    }
  }

  if (showAddDialog) {
    AddCategoryDialog(
      type = selectedType,
      onDismiss = { showAddDialog = false },
      onConfirm = { name, iconKey, colorHex ->
        if (onAddCategory(name, selectedType, iconKey, colorHex)) {
          showAddDialog = false
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCategoryDialog(
  type: TransactionType,
  onDismiss: () -> Unit,
  onConfirm: (String, String, Long) -> Unit,
) {
  val colors = AppleTheme.colors
  var name by remember { mutableStateOf("") }
  var selectedIcon by remember { mutableStateOf(AVAILABLE_CATEGORY_ICONS.first().key) }
  var selectedColor by remember { mutableLongStateOf(AVAILABLE_CATEGORY_COLORS.first()) }
  var showError by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.elevatedBackground,
    shape = RoundedCornerShape(18.dp),
    title = {
      Text(
        text = "دسته‌بندی جدید (${type.persianLabel})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = colors.label,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(colors.secondaryFill)
              .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
          BasicTextField(
            value = name,
            onValueChange = {
              name = it
              showError = false
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
            cursorBrush = SolidColor(colors.systemBlue),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
              if (name.isEmpty()) {
                Text(
                  text = "نام دسته‌بندی",
                  style = MaterialTheme.typography.bodyLarge,
                  color = colors.tertiaryLabel,
                )
              }
              inner()
            },
          )
        }
        if (showError) {
          Text(
            text = "لطفاً نام دسته‌بندی را وارد کنید",
            style = MaterialTheme.typography.bodySmall,
            color = colors.systemRed,
          )
        }

        Text("آیکون", style = MaterialTheme.typography.labelMedium, color = colors.secondaryLabel)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          for (option in AVAILABLE_CATEGORY_ICONS) {
            val selected = option.key == selectedIcon
            Box(
              modifier =
                Modifier.size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(
                    if (selected) Color(selectedColor).copy(alpha = 0.18f)
                    else colors.secondaryFill
                  )
                  .border(
                    width = if (selected) 1.5.dp else 0.dp,
                    color = if (selected) Color(selectedColor) else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                  )
                  .clickable { selectedIcon = option.key },
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = option.icon,
                contentDescription = null,
                tint = if (selected) Color(selectedColor) else colors.label,
                modifier = Modifier.size(19.dp),
              )
            }
          }
        }

        Text("رنگ", style = MaterialTheme.typography.labelMedium, color = colors.secondaryLabel)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          for (colorHex in AVAILABLE_CATEGORY_COLORS) {
            val selected = colorHex == selectedColor
            Box(
              modifier =
                Modifier.size(28.dp)
                  .clip(CircleShape)
                  .background(Color(colorHex))
                  .border(
                    width = if (selected) 2.5.dp else 0.dp,
                    color = if (selected) colors.label else Color.Transparent,
                    shape = CircleShape,
                  )
                  .clickable { selectedColor = colorHex }
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          if (name.isBlank()) {
            showError = true
          } else {
            onConfirm(name, selectedIcon, selectedColor)
          }
        }
      ) {
        Text("افزودن", color = colors.systemBlue, fontWeight = FontWeight.SemiBold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("انصراف", color = colors.secondaryLabel) }
    },
  )
}
