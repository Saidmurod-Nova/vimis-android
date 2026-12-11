package uz.vimis.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private enum class AppRole(
    val title: String,
    val tabs: List<String>,
    val sections: List<String>,
) {
    Buyer("Xaridor", listOf("Bozor", "Buyurtmalar", "Profil"), listOf("Do‘konlarni kashf eting", "Buyurtmalarim", "Manzillar va hisob")),
    Seller("Sotuvchi", listOf("Bosh sahifa", "Buyurtmalar", "Mahsulotlar"), listOf("Bugungi savdo va ko‘rsatkichlar", "Yangi buyurtmalar", "Mahsulot va zaxiralar")),
    Courier("Kuryer", listOf("Yetkazmalar", "Faol buyurtma", "Profil"), listOf("Taklif qilingan yetkazmalar", "Faol yetkazma va yo‘nalish", "Ish jadvali va hisob")),
    Admin("Admin", listOf("Umumiy", "Bizneslar", "Boshqaruv"), listOf("Platforma holati", "Biznes va filiallar", "Foydalanuvchilar va katalog")),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VimiSApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VimiSApp() {
    var role by remember { mutableStateOf(AppRole.Buyer) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var roleMenuExpanded by remember { mutableStateOf(false) }

    MaterialTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(role.tabs[selectedTab]) },
                    actions = {
                        TextButton(onClick = { roleMenuExpanded = true }) { Text(role.title) }
                        DropdownMenu(
                            expanded = roleMenuExpanded,
                            onDismissRequest = { roleMenuExpanded = false },
                        ) {
                            AppRole.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.title) },
                                    onClick = {
                                        role = option
                                        selectedTab = 0
                                        roleMenuExpanded = false
                                    },
                                )
                            }
                        }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("VimiS · ${role.title}", style = MaterialTheme.typography.titleLarge)
                Card {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(role.sections[selectedTab], style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Bu bo‘lim VimiS mobil ilovasining boshlang‘ich maketidir. Ma’lumotlar Supabase bilan hali ulanmagan.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}
