package com.hisab.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Icons are stored in the database by key. To offer a new icon, add a line here
 * (any name from Material Icons works: https://fonts.google.com/icons).
 * Never rename an existing key, or saved categories lose their icon.
 */
object AppIcons {

    val categories: Map<String, ImageVector> = linkedMapOf(
        "food" to Icons.Rounded.Restaurant,
        "grocery" to Icons.Rounded.LocalGroceryStore,
        "coffee" to Icons.Rounded.LocalCafe,
        "transport" to Icons.Rounded.DirectionsBus,
        "car" to Icons.Rounded.DirectionsCar,
        "fuel" to Icons.Rounded.LocalGasStation,
        "rent" to Icons.Rounded.Apartment,
        "home" to Icons.Rounded.Home,
        "bolt" to Icons.Rounded.Bolt,
        "water" to Icons.Rounded.WaterDrop,
        "wifi" to Icons.Rounded.Wifi,
        "phone" to Icons.Rounded.PhoneAndroid,
        "shopping" to Icons.Rounded.ShoppingBag,
        "clothes" to Icons.Rounded.Checkroom,
        "health" to Icons.Rounded.LocalHospital,
        "insurance" to Icons.Rounded.HealthAndSafety,
        "education" to Icons.Rounded.School,
        "movie" to Icons.Rounded.Movie,
        "subscription" to Icons.Rounded.Subscriptions,
        "sports" to Icons.Rounded.SportsSoccer,
        "fitness" to Icons.Rounded.FitnessCenter,
        "family" to Icons.Rounded.FamilyRestroom,
        "child" to Icons.Rounded.ChildCare,
        "pets" to Icons.Rounded.Pets,
        "gift" to Icons.Rounded.CardGiftcard,
        "donation" to Icons.Rounded.VolunteerActivism,
        "celebration" to Icons.Rounded.Celebration,
        "spa" to Icons.Rounded.Spa,
        "flight" to Icons.Rounded.Flight,
        "repair" to Icons.Rounded.Build,
        "tax" to Icons.Rounded.Gavel,
        "receipt" to Icons.Rounded.Receipt,
        "work" to Icons.Rounded.Work,
        "business" to Icons.Rounded.Store,
        "laptop" to Icons.Rounded.Laptop,
        "savings" to Icons.Rounded.Savings,
        "investment" to Icons.Rounded.Insights,
        "paid" to Icons.Rounded.Paid,
        "other" to Icons.Rounded.Category,
    )

    val accounts: Map<String, ImageVector> = linkedMapOf(
        "cash" to Icons.Rounded.Payments,
        "wallet" to Icons.Rounded.AccountBalanceWallet,
        "bank" to Icons.Rounded.AccountBalance,
        "card" to Icons.Rounded.CreditCard,
        "phone" to Icons.Rounded.PhoneAndroid,
        "savings" to Icons.Rounded.Savings,
        "business" to Icons.Rounded.Store,
        "home" to Icons.Rounded.Home,
    )

    val transfer: ImageVector = Icons.Rounded.SwapHoriz

    fun category(key: String?): ImageVector = categories[key] ?: accounts[key] ?: Icons.Rounded.Category

    fun account(key: String?): ImageVector = accounts[key] ?: categories[key] ?: Icons.Rounded.AccountBalanceWallet
}
