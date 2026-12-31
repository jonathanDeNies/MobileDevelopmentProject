package com.example.restredder.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.restredder.MainActivity
import com.example.restredder.data.model.PlaceResult
import com.example.restredder.ui.auth.ForgotPasswordScreen
import com.example.restredder.ui.auth.LoginScreen
import com.example.restredder.ui.auth.RegisterScreen
import com.example.restredder.ui.favorites.FavoritesScreen
import com.example.restredder.ui.home.HomeScreen
import com.example.restredder.ui.home.StartScreen
import com.example.restredder.ui.location.LocationPickerScreen
import com.example.restredder.ui.orders.MyOrdersScreen
import com.example.restredder.ui.orders.PickupScreen
import com.example.restredder.ui.map.CustomerMapScreen
import com.example.restredder.ui.map.CustomerMapViewModel
import com.example.restredder.ui.location.LocationPickerViewModel.Companion.ARG_ADDRESS
import com.example.restredder.ui.location.LocationPickerViewModel.Companion.ARG_CITY
import com.example.restredder.ui.location.LocationPickerViewModel.Companion.ARG_LATITUDE
import com.example.restredder.ui.location.LocationPickerViewModel.Companion.ARG_LONGITUDE
import com.example.restredder.ui.packages.AvailablePackagesScreen
import com.example.restredder.ui.packages.AvailableBagsViewModel
import com.example.restredder.ui.packages.BagDetailScreen
import com.example.restredder.ui.packages.BagDetailViewModel.Companion.ARG_BAG_ID
import com.example.restredder.ui.packages.BagDetailViewModel.Companion.ARG_ORIGIN_LAT
import com.example.restredder.ui.packages.BagDetailViewModel.Companion.ARG_ORIGIN_LON
import com.example.restredder.ui.packages.CreateBagScreen
import com.example.restredder.ui.packages.CreateBagViewModel.Companion.BAG_ID
import com.example.restredder.ui.packages.CreateBagViewModel.Companion.STORE_ID
import com.example.restredder.ui.packages.StoreBagsScreen
import com.example.restredder.ui.store.CreateStoreScreen
import com.example.restredder.ui.store.CreateStoreViewModel
import com.example.restredder.ui.store.MyStoresScreen
import com.example.restredder.ui.store.MyStoresViewModel
import com.example.restredder.ui.store.StoreDetailScreen
import com.example.restredder.ui.store.StoreDetailViewModel.Companion.ARG_STORE_ID

object Routes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"
    const val START = "start"
    const val HOME = "home"
    const val AVAILABLE_PACKAGES = "available_packages"
    const val CUSTOMER_MAP = "customer_map"
    const val MY_ORDERS = "my_orders"
    const val FAVORITES = "favorites"
    const val MY_STORES = "my_stores"
    const val PICKUP = "pickup"
    const val CREATE_STORE = "create_store"
    const val CREATE_BAG = "create_bag/{$STORE_ID}"
    const val STORE_BAGS = "store_bags/{$STORE_ID}"
    const val EDIT_BAG = "edit_bag/{$STORE_ID}/{$BAG_ID}"
    const val LOCATION_PICKER =
        "location_picker?$ARG_LATITUDE={$ARG_LATITUDE}&$ARG_LONGITUDE={$ARG_LONGITUDE}" +
            "&$ARG_ADDRESS={$ARG_ADDRESS}&$ARG_CITY={$ARG_CITY}"
    const val BAG_DETAIL =
        "bag_detail/{$ARG_BAG_ID}?$ARG_ORIGIN_LAT={$ARG_ORIGIN_LAT}&$ARG_ORIGIN_LON={$ARG_ORIGIN_LON}"
    const val STORE_DETAIL =
        "store_detail/{$ARG_STORE_ID}?$ARG_ORIGIN_LAT={$ARG_ORIGIN_LAT}&$ARG_ORIGIN_LON={$ARG_ORIGIN_LON}"

    fun createBag(storeId: String) = "create_bag/${Uri.encode(storeId)}"
    fun storeBags(storeId: String) = "store_bags/${Uri.encode(storeId)}"
    fun editBag(storeId: String, bagId: String) =
        "edit_bag/${Uri.encode(storeId)}/${Uri.encode(bagId)}"

    // origin = the customer's location, used to show how far away the store is.
    fun bagDetail(bagId: String, origin: PlaceResult?): String {
        val route = "bag_detail/${Uri.encode(bagId)}"
        return if (origin == null) route
        else "$route?$ARG_ORIGIN_LAT=${origin.latitude}&$ARG_ORIGIN_LON=${origin.longitude}"
    }

    // origin = the customer's location, used to show how far away the store is.
    fun storeDetail(storeId: String, origin: PlaceResult?): String {
        val route = "store_detail/${Uri.encode(storeId)}"
        return if (origin == null) route
        else "$route?$ARG_ORIGIN_LAT=${origin.latitude}&$ARG_ORIGIN_LON=${origin.longitude}"
    }

    fun locationPicker(current: PlaceResult?): String =
        if (current == null) {
            "location_picker"
        } else {
            "location_picker?$ARG_LATITUDE=${current.latitude}" +
                    "&$ARG_LONGITUDE=${current.longitude}" +
                    "&$ARG_ADDRESS=${Uri.encode(current.address)}" +
                    "&$ARG_CITY=${Uri.encode(current.city)}"
        }
}

// Keys used to send the picked location back to the previous screen.
private const val RESULT_LATITUDE = "picked_latitude"
private const val RESULT_LONGITUDE = "picked_longitude"
private const val RESULT_ADDRESS = "picked_address"
private const val RESULT_CITY = "picked_city"

/** Reads and removes the location sent back by the location picker, if there is one. */
private fun SavedStateHandle.takePickedLocation(): PlaceResult? {
    val latitude = remove<Double>(RESULT_LATITUDE)
    val longitude = remove<Double>(RESULT_LONGITUDE)
    val address = remove<String>(RESULT_ADDRESS).orEmpty()
    val city = remove<String>(RESULT_CITY).orEmpty()
    return if (latitude != null && longitude != null) {
        PlaceResult(latitude, longitude, address, city)
    } else {
        null
    }
}

@Composable
fun AppNavHost(
    startDestination: String,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()

    // Called after sign-out. A fresh activity leaves no navigation state or ViewModel of the old user.
    val context = LocalContext.current
    val restartApp: () -> Unit = {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
    }

    val navigateToStart: () -> Unit = {
        navController.navigate(Routes.START) {
            popUpTo(Routes.LOGIN) { inclusive = true }
        }
    }

    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route

    Column(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.weight(1f)
        ) {
            composable(Routes.LOGIN) {
                LoginScreen(
                    onLoggedIn = navigateToStart,
                    onRegisterClick = { navController.navigate(Routes.REGISTER) },
                    onForgotPasswordClick = { navController.navigate(Routes.FORGOT_PASSWORD) }
                )
            }

            composable(Routes.FORGOT_PASSWORD) {
                ForgotPasswordScreen(onBackToLogin = { navController.popBackStack() })
            }

            composable(Routes.REGISTER) {
                RegisterScreen(
                    onRegistered = navigateToStart,
                    // Back to the login screen below; a double tap can't go back too far.
                    onLoginClick = { navController.popBackStack(Routes.LOGIN, inclusive = false) }
                )
            }

            composable(Routes.START) {
                StartScreen(
                    onResolved = { isMerchant ->
                        navController.navigate(if (isMerchant) Routes.HOME else Routes.AVAILABLE_PACKAGES) {
                            popUpTo(Routes.START) { inclusive = true }
                        }
                    },
                    onLogOut = restartApp
                )
            }

            composable(Routes.HOME) {
                HomeScreen(
                    onMyStoresClick = {
                        navController.navigate(Routes.MY_STORES)
                    },
                    onPickupClick = {
                        navController.navigate(Routes.PICKUP)
                    },
                    onAddStoreClick = {
                        navController.navigate(Routes.CREATE_STORE)
                    },
                    onLoggedOut = restartApp
                )
            }

            composable(Routes.PICKUP) {
                PickupScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.AVAILABLE_PACKAGES) { entry ->
                val availableBagsViewModel: AvailableBagsViewModel = viewModel()
                LaunchedEffect(entry) {
                    entry.savedStateHandle.takePickedLocation()?.let { place ->
                        availableBagsViewModel.useSelectedLocation(place.latitude, place.longitude)
                    }
                }
                AvailablePackagesScreen(
                    onChooseLocation = { navController.navigate(Routes.locationPicker(null)) },
                    onBagClick = { bagId ->
                        navController.navigate(Routes.bagDetail(bagId, availableBagsViewModel.currentOrigin))
                    },
                    onLogOut = restartApp,
                    viewModel = availableBagsViewModel
                )
            }

            composable(
                route = Routes.BAG_DETAIL,
                arguments = listOf(
                    navArgument(ARG_BAG_ID) { type = NavType.StringType },
                    navArgument(ARG_ORIGIN_LAT) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(ARG_ORIGIN_LON) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) {
                BagDetailScreen(
                    onBack = { navController.popBackStack() },
                    // The screen below is the list or a store page; both update live.
                    onSoldOut = { navController.popBackStack() },
                    onOpenOrders = {
                        // Drop this bag and any saved Orders state, so the new order shows on top.
                        navController.popBackStack(Routes.BAG_DETAIL, inclusive = true)
                        navController.clearBackStack(Routes.MY_ORDERS)
                        navigateToTab(navController, Routes.MY_ORDERS)
                    }
                )
            }

            composable(Routes.CUSTOMER_MAP) { entry ->
                val mapViewModel: CustomerMapViewModel = viewModel()
                LaunchedEffect(entry) {
                    entry.savedStateHandle.takePickedLocation()?.let { place ->
                        mapViewModel.useSelectedLocation(place.latitude, place.longitude)
                    }
                }
                CustomerMapScreen(
                    onChooseLocation = { navController.navigate(Routes.locationPicker(null)) },
                    viewModel = mapViewModel,
                    onViewStore = { storeId, origin ->
                        navController.navigate(Routes.storeDetail(storeId, origin))
                    },
                    onLogOut = restartApp
                )
            }

            composable(
                route = Routes.STORE_DETAIL,
                arguments = listOf(
                    navArgument(ARG_STORE_ID) { type = NavType.StringType },
                    navArgument(ARG_ORIGIN_LAT) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(ARG_ORIGIN_LON) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) {
                StoreDetailScreen(
                    onBack = { navController.popBackStack() },
                    onBagClick = { bagId, origin ->
                        navController.navigate(Routes.bagDetail(bagId, origin))
                    }
                )
            }

            composable(Routes.MY_ORDERS) {
                MyOrdersScreen(onLogOut = restartApp)
            }

            composable(Routes.FAVORITES) {
                FavoritesScreen(
                    onStoreClick = { storeId -> navController.navigate(Routes.storeDetail(storeId, null)) },
                    onLogOut = restartApp
                )
            }

            composable(Routes.MY_STORES) { entry ->
                val myStoresViewModel: MyStoresViewModel = viewModel()

                // Runs again when coming back from the location picker.
                LaunchedEffect(entry) {
                    entry.savedStateHandle.takePickedLocation()?.let { place ->
                        myStoresViewModel.onLocationPicked(place)
                    }
                }

                MyStoresScreen(
                    onBack = { navController.popBackStack() },
                    onAddStore = { navController.navigate(Routes.CREATE_STORE) },
                    onStoreClick = { storeId ->
                        navController.navigate(Routes.storeBags(storeId))
                    },
                    onChangeLocation = { store ->
                        navController.navigate(
                            Routes.locationPicker(
                                PlaceResult(store.latitude, store.longitude, store.address, store.city)
                            )
                        )
                    },
                    viewModel = myStoresViewModel
                )
            }

            composable(
                route = Routes.STORE_BAGS,
                arguments = listOf(navArgument(STORE_ID) { type = NavType.StringType })
            ) { entry ->
                val storeId = checkNotNull(entry.arguments?.getString(STORE_ID))
                StoreBagsScreen(
                    onBack = { navController.popBackStack() },
                    onAdd = { navController.navigate(Routes.createBag(storeId)) },
                    onEdit = { bagId -> navController.navigate(Routes.editBag(storeId, bagId)) }
                )
            }

            composable(
                route = Routes.EDIT_BAG,
                arguments = listOf(
                    navArgument(STORE_ID) { type = NavType.StringType },
                    navArgument(BAG_ID) { type = NavType.StringType }
                )
            ) {
                CreateBagScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = Routes.CREATE_BAG,
                arguments = listOf(navArgument(STORE_ID) { type = NavType.StringType })
            ) {
                CreateBagScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.CREATE_STORE) { entry ->
                val createStoreViewModel: CreateStoreViewModel = viewModel()

                LaunchedEffect(entry) {
                    entry.savedStateHandle.takePickedLocation()?.let { place ->
                        createStoreViewModel.onLocationPicked(place)
                    }
                }

                CreateStoreScreen(
                    onBack = { navController.popBackStack() },
                    onChooseLocation = { current ->
                        navController.navigate(Routes.locationPicker(current))
                    },
                    onStoreCreated = { navController.popBackStack() },
                    viewModel = createStoreViewModel
                )
            }

            composable(
                route = Routes.LOCATION_PICKER,
                arguments = listOf(ARG_LATITUDE, ARG_LONGITUDE, ARG_ADDRESS, ARG_CITY).map { name ->
                    navArgument(name) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                }
            ) {
                LocationPickerScreen(
                    onBack = { navController.popBackStack() },
                    onLocationConfirmed = { place ->
                        navController.previousBackStackEntry?.savedStateHandle?.apply {
                            set(RESULT_LATITUDE, place.latitude)
                            set(RESULT_LONGITUDE, place.longitude)
                            set(RESULT_ADDRESS, place.address)
                            set(RESULT_CITY, place.city)
                        }
                        navController.popBackStack()
                    }
                )
            }
        }
        // Short windows (split screen): hide the bar on detail screens so the content keeps room.
        val isCompactHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
        val isDetail = currentRoute == Routes.STORE_DETAIL || currentRoute == Routes.BAG_DETAIL
        if (showsCustomerBar(currentRoute) && !(isCompactHeight && isDetail)) {
            CustomerBottomBar(navController)
        }
    }
}
