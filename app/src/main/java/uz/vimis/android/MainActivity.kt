package uz.vimis.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private enum class AppRole(val title: String, val tabs: List<String>) {
    Buyer("Xaridor", listOf("Bozor", "Buyurtmalar", "Profil")),
    Seller("Sotuvchi", listOf("Bosh sahifa", "Buyurtmalar", "Mahsulotlar")),
    Courier("Kuryer", listOf("Yetkazmalar", "Faol buyurtma", "Profil")),
    Admin("Admin", listOf("Umumiy", "Bizneslar", "Boshqaruv")),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VimiSApp(SupabaseApi(applicationContext)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VimiSApp(api: SupabaseApi) {
    var profile by remember { mutableStateOf<UserProfile?>(null) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(AppRole.Buyer) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var stores by remember { mutableStateOf<List<StoreSummary>>(emptyList()) }
    var products by remember { mutableStateOf<List<ProductSummary>>(emptyList()) }
    var orders by remember { mutableStateOf<List<OrderSummary>>(emptyList()) }
    var courierState by remember { mutableStateOf<JSONObjectState?>(null) }
    var adminOverview by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (!api.hasConfiguration()) {
            error = "Supabase sozlanmagan. local.properties fayliga supabase.url va supabase.publishableKey kiriting."
        }
        if (api.hasSession()) {
            loading = true
            try {
                profile = api.profile()
                val loadedRole = profile?.role
                role = when (loadedRole) {
                    "admin" -> AppRole.Admin
                    "courier" -> AppRole.Courier
                    "seller" -> AppRole.Seller
                    else -> AppRole.Buyer
                }
            } catch (e: Exception) {
                error = e.message
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(profile, role, selectedTab) {
        if (profile == null) return@LaunchedEffect
        try {
            when (role) {
                AppRole.Buyer -> if (selectedTab == 0) stores = api.businesses()
                    else if (selectedTab == 1) orders = api.buyerOrders()
                AppRole.Seller -> if (selectedTab == 0) stores = api.myBusinesses()
                    else if (selectedTab == 1) {
                        val businessId = stores.firstOrNull()?.id
                        if (businessId != null) orders = api.sellerOrders(businessId)
                    }
                AppRole.Courier -> if (selectedTab == 0) courierState = JSONObjectState(api.courierState())
                AppRole.Admin -> if (selectedTab == 0) adminOverview = api.adminOverview()
            }
        } catch (e: Exception) {
            error = e.message
        }
    }

    MaterialTheme {
        if (profile == null) {
            Scaffold(
                topBar = { TopAppBar(title = { Text("VimiS") }) },
            ) { innerPadding ->
                Column(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Hisobingizga kiring", style = MaterialTheme.typography.headlineSmall)
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Parol") },
                        modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(
                        onClick = {
                            loading = true
                            error = null
                            scope.launch {
                                try {
                                    profile = api.signIn(email, password)
                                } catch (e: Exception) {
                                    error = e.message
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !loading,
                    ) {
                        if (loading) CircularProgressIndicator()
                        else Text("Kirish")
                    }
                }
            }
        } else {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text(role.tabs[selectedTab]) },
                        actions = {
                            TextButton(onClick = {
                                scope.launch {
                                    api.signOut()
                                    profile = null
                                }
                            }) { Text("Chiqish") }
                        },
                    )
                },
                bottomBar = {
                    NavigationBar {
                        role.tabs.forEachIndexed { index, label ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = { Text("${index + 1}") },
                                label = { Text(label) },
                            )
                        }
                    }
                },
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    error?.let {
                        item { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                    when (role) {
                        AppRole.Buyer -> when (selectedTab) {
                            0 -> items(stores, key = { it.id }) { store ->
                                Card(onClick = {
                                    scope.launch {
                                        try {
                                            products = api.products(store.id)
                                            selectedTab = 2
                                        } catch (e: Exception) {
                                            error = e.message
                                        }
                                    }
                                }) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(store.name, style = MaterialTheme.typography.titleMedium)
                                        Text(store.categoryName.ifBlank { store.storeId })
                                    }
                                }
                            }
                            1 -> items(orders, key = { it.id }) { order -> OrderCard(order) }
                            2 -> items(products, key = { it.id }) { product ->
                                Card {
                                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(product.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${product.price} so‘m")
                                    }
                                }
                            }
                        }
                        AppRole.Seller -> when (selectedTab) {
                            0 -> items(stores, key = { it.id }) { store ->
                                Card {
                                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                        Text(store.name, style = MaterialTheme.typography.titleMedium)
                                        Text(store.storeId)
                                    }
                                }
                            }
                            1 -> items(orders, key = { it.id }) { order -> OrderCard(order) }
                            2 -> item { Text("Mahsulot va zaxira boshqaruvi Supabase’dan keyingi bosqichda ulanadi.") }
                        }
                        AppRole.Courier -> item {
                            val state = courierState
                            Card {
                                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                    Text("Kuryer holati", style = MaterialTheme.typography.titleMedium)
                                    Text(state?.value?.optString("status", "not_requested") ?: "Yuklanmoqda...")
                                }
                            }
                        }
                        AppRole.Admin -> item {
                            Card {
                                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Platforma umumiy ko‘rinishi", style = MaterialTheme.typography.titleMedium)
                                    Text("Faol bizneslar: ${adminOverview["businesses"] ?: 0}")
                                    Text("Faol mahsulotlar: ${adminOverview["products"] ?: 0}")
                                    Text("Kategoriyalar: ${adminOverview["categories"] ?: 0}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class JSONObjectState(val value: org.json.JSONObject)

@Composable
private fun OrderCard(order: OrderSummary) {
    Card {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(order.number.ifBlank { order.id }, style = MaterialTheme.typography.titleMedium)
            Text("${order.businessName} · ${order.status}")
            Text("${order.total} so‘m")
        }
    }
}
