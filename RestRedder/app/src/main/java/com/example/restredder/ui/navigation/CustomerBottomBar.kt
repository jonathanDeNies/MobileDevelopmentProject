package com.example.restredder.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.example.restredder.R

private class CustomerTab(val route: String, val icon: ImageVector, @StringRes val label: Int)

// Adding a tab is one line here.
private val customerTabs = listOf(
    CustomerTab(Routes.AVAILABLE_PACKAGES, Icons.Filled.Search, R.string.nav_discover),
    CustomerTab(Routes.CUSTOMER_MAP, Icons.Filled.Map, R.string.nav_map),
    CustomerTab(Routes.MY_ORDERS, Icons.Filled.Receipt, R.string.nav_orders),
    CustomerTab(Routes.FAVORITES, Icons.Filled.Favorite, R.string.nav_favorites)
)

// The bar also stays visible on the detail screens opened from a tab.
private val customerBarRoutes =
    customerTabs.map { it.route } + Routes.STORE_DETAIL + Routes.BAG_DETAIL

fun showsCustomerBar(route: String?) = route in customerBarRoutes

// Every tab switch pops up to Discover, so the stack holds Discover plus at most one other tab root.
private fun NavController.selectedTab(): String? =
    customerTabs.map { it.route }.filter { it != Routes.AVAILABLE_PACKAGES }
        .firstOrNull { route -> runCatching { getBackStackEntry(route) }.isSuccess }
        ?: Routes.AVAILABLE_PACKAGES.takeIf { runCatching { getBackStackEntry(it) }.isSuccess }

fun navigateToTab(navController: NavController, route: String) {
    val currentTab = navController.selectedTab()
    if (route == currentTab) {
        navController.popBackStack(route, inclusive = false)
        return
    }
    navController.navigate(route) {
        // Discover is the stack root and is never popped, so its list and scroll position survive.
        // Its detail screens are not saved, or an old bag would reappear later.
        popUpTo(Routes.AVAILABLE_PACKAGES) { saveState = currentTab != Routes.AVAILABLE_PACKAGES }
        launchSingleTop = true
        restoreState = route != Routes.AVAILABLE_PACKAGES
    }
}

@Composable
fun CustomerBottomBar(navController: NavController) {
    // Reading the entry makes the bar recompose on every navigation.
    val currentEntry by navController.currentBackStackEntryAsState()
    val selected = currentEntry?.let { navController.selectedTab() }

    Column {
        HorizontalDivider()
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.background,
            // The activity already applies the system bar padding.
            windowInsets = WindowInsets(0)
        ) {
            customerTabs.forEach { tab ->
                NavigationBarItem(
                    selected = tab.route == selected,
                    onClick = { navigateToTab(navController, tab.route) },
                    icon = { Icon(tab.icon, contentDescription = null) },
                    label = { Text(stringResource(tab.label)) }
                )
            }
        }
    }
}
