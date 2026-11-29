package com.yigitozgumus.transmission.shop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yigitozgumus.transmission.shop.cart.CartScreen
import com.yigitozgumus.transmission.shop.cart.CartViewModel
import com.yigitozgumus.transmission.shop.catalog.CatalogScreen
import com.yigitozgumus.transmission.shop.catalog.CatalogViewModel
import com.yigitozgumus.transmission.shop.checkout.CheckoutScreen
import com.yigitozgumus.transmission.shop.checkout.CheckoutViewModel
import com.yigitozgumus.transmission.shop.inspector.InspectorPanel
import com.yigitozgumus.transmission.shop.lab.LabScreen
import com.yigitozgumus.transmission.shop.lab.LabViewModel
import com.yigitozgumus.transmission.shop.ui.ShopTheme
import org.koin.compose.viewmodel.koinViewModel

private enum class Tab(val label: String, val icon: ImageVector) {
    Catalog("Catalog", Icons.Outlined.Storefront),
    Cart("Cart", Icons.Outlined.ShoppingCart),
    Checkout("Checkout", Icons.Outlined.Payments),
    Lab("Lab", Icons.Outlined.Science),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    ShopTheme {
        // Each screen owns a router through its ViewModel; all live as long as the app.
        val catalog: CatalogViewModel = koinViewModel()
        val cart: CartViewModel = koinViewModel()
        val checkout: CheckoutViewModel = koinViewModel()
        val lab: LabViewModel = koinViewModel()

        val cartState by cart.state.collectAsState()
        var tab by remember { mutableStateOf(Tab.Catalog) }
        var showInspector by remember { mutableStateOf(false) }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Transmission Shop") },
                    actions = {
                        IconToggleButton(checked = showInspector, onCheckedChange = { showInspector = it }) {
                            Icon(Icons.Outlined.Terminal, contentDescription = "Toggle inspector")
                        }
                    },
                )
            },
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item,
                            onClick = { tab = item },
                            label = { Text(item.label) },
                            icon = {
                                if (item == Tab.Cart && cartState.itemCount > 0) {
                                    BadgedBox(badge = { Badge { Text("${cartState.itemCount}") } }) {
                                        Icon(item.icon, contentDescription = null)
                                    }
                                } else {
                                    Icon(item.icon, contentDescription = null)
                                }
                            },
                        )
                    }
                }
            },
        ) { padding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val wide = maxWidth >= 840.dp
                val stackedPanelHeight = maxHeight * 0.4f
                val content: @Composable (Modifier) -> Unit = { modifier ->
                    Box(modifier) {
                        when (tab) {
                            Tab.Catalog -> CatalogScreen(catalog)
                            Tab.Cart -> CartScreen(cart, onCheckout = { tab = Tab.Checkout })
                            Tab.Checkout -> CheckoutScreen(checkout)
                            Tab.Lab -> LabScreen(lab, cartItemCount = cartState.itemCount)
                        }
                    }
                }
                when {
                    !showInspector -> content(Modifier.fillMaxSize())
                    wide -> Row(Modifier.fillMaxSize()) {
                        content(Modifier.weight(1f).fillMaxHeight())
                        VerticalDivider()
                        InspectorPanel(Modifier.width(340.dp).fillMaxHeight())
                    }
                    else -> Column(Modifier.fillMaxSize()) {
                        content(Modifier.weight(1f).fillMaxWidth())
                        InspectorPanel(Modifier.fillMaxWidth().height(stackedPanelHeight))
                    }
                }
            }
        }
    }
}
