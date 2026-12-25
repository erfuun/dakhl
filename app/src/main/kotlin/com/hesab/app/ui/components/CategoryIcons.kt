package com.hesab.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

data class CategoryIconOption(val key: String, val icon: ImageVector)

val AVAILABLE_CATEGORY_ICONS: List<CategoryIconOption> =
  listOf(
    CategoryIconOption("restaurant", Icons.Rounded.Restaurant),
    CategoryIconOption("directions_car", Icons.Rounded.DirectionsCar),
    CategoryIconOption("shopping_bag", Icons.Rounded.ShoppingBag),
    CategoryIconOption("home", Icons.Rounded.Home),
    CategoryIconOption("wifi", Icons.Rounded.Wifi),
    CategoryIconOption("auto_awesome", Icons.Rounded.AutoAwesome),
    CategoryIconOption("subscriptions", Icons.Rounded.Subscriptions),
    CategoryIconOption("cloud", Icons.Rounded.Cloud),
    CategoryIconOption("devices", Icons.Rounded.Devices),
    CategoryIconOption("local_hospital", Icons.Rounded.LocalHospital),
    CategoryIconOption("movie", Icons.Rounded.Movie),
    CategoryIconOption("coffee", Icons.Rounded.Coffee),
    CategoryIconOption("school", Icons.Rounded.School),
    CategoryIconOption("fitness_center", Icons.Rounded.FitnessCenter),
    CategoryIconOption("flight", Icons.Rounded.Flight),
    CategoryIconOption("pets", Icons.Rounded.Pets),
    CategoryIconOption("work", Icons.Rounded.Work),
    CategoryIconOption("laptop", Icons.Rounded.Laptop),
    CategoryIconOption("savings", Icons.Rounded.Savings),
    CategoryIconOption("swap_horiz", Icons.Rounded.SwapHoriz),
    CategoryIconOption("card_giftcard", Icons.Rounded.CardGiftcard),
    CategoryIconOption("more_horiz", Icons.Rounded.MoreHoriz),
  )

val AVAILABLE_CATEGORY_COLORS: List<Long> =
  listOf(
    0xFFFF9500L, // iOS Orange
    0xFF007AFFL, // iOS Blue
    0xFFFF2D55L, // iOS Pink
    0xFF30B0C7L, // iOS Teal
    0xFF32ADE6L, // iOS Cyan
    0xFFFF3B30L, // iOS Red
    0xFFAF52DEL, // iOS Purple
    0xFF34C759L, // iOS Green
    0xFF5856D6L, // iOS Indigo
    0xFFFFCC00L, // iOS Yellow
    0xFF8E8E93L, // iOS Gray
  )

fun categoryIconFor(key: String): ImageVector =
  AVAILABLE_CATEGORY_ICONS.firstOrNull { it.key == key }?.icon ?: Icons.Rounded.Category
