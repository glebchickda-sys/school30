package com.school30.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.jan.tennert.supabase.createSupabaseClient
import io.github.jan.tennert.supabase.gotrue.Auth
import io.github.jan.tennert.supabase.gotrue.MemoryCodeVerifierCache
import io.github.jan.tennert.supabase.gotrue.MemorySessionManager
import io.github.jan.tennert.supabase.gotrue.auth
import io.github.jan.tennert.supabase.gotrue.providers.builtin.Email
import io.github.jan.tennert.supabase.postgrest.Postgrest
import io.github.jan.tennert.supabase.postgrest.from
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val SUPABASE_URL = "https://supabase.co"
const val SUPABASE_ANON_KEY = "sb_publishable_tf7HSXdAZ3IIJG9-ReWr6Q_ybpSXVGv"
const val ADMIN_SECRET_CODE = "SCHOOLADMIN30LIPSI22819882605"

val supabase by lazy {
    createSupabaseClient(
        supabaseUrl = SUPABASE_URL,
        supabaseKey = SUPABASE_ANON_KEY
    ) {
        install(Auth) {
            sessionManager = MemorySessionManager()
            codeVerifierCache = MemoryCodeVerifierCache()
        }
        install(Postgrest)
    }
}

@Serializable
data class UserProfile(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "user",
    val balance: Double = 500.0
)

@Serializable
data class ServiceItem(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val price: Double = 0.0
)

@Serializable
data class ServiceInsert(
    val title: String,
    val description: String,
    val price: Double
)

@Serializable
data class IdeaItem(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    @SerialName("suggested_price") val suggestedPrice: Double = 0.0,
    @SerialName("author_name") val authorName: String = "",
    val likes: List<String> = emptyList()
)

@Serializable
data class IdeaInsert(
    val title: String,
    val description: String,
    @SerialName("suggested_price") val suggestedPrice: Double,
    @SerialName("author_name") val authorName: String,
    val likes: List<String>
)

@Serializable
data class ReceiptItem(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("service_title") val serviceTitle: String = "",
    val price: Double = 0.0,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class ReceiptInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("service_title") val serviceTitle: String,
    val price: Double
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                School30App()
            }
        }
    }
}

@Composable
fun School30App() {
    var initError by remember { mutableStateOf<String?>(null) }
    var userId by remember { mutableStateOf<String?>(null) }
    var userProfile by remember { mutableStateOf<UserProfile?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            userId = supabase.auth.currentUserOrNull()?.id
        } catch (e: Exception) {
            initError = e.stackTraceToString()
        }
    }

    fun refreshProfile(uid: String) {
        scope.launch {
            try {
                val res = supabase.from("profiles").select {
                    filter { eq("id", uid) }
                }.decodeSingleOrNull<UserProfile>()
                userProfile = res
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(userId) {
        val uid = userId
        if (uid != null) {
            refreshProfile(uid)
        } else {
            userProfile = null
        }
    }

    if (initError != null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Ошибка запуска:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
            Text(initError ?: "", style = MaterialTheme.typography.bodySmall)
        }
    } else if (userId == null) {
        AuthScreen(onAuthSuccess = { uid -> userId = uid })
    } else if (userProfile == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else {
        MainScaffold(
            profile = userProfile!!,
            onProfileUpdated = { refreshProfile(userProfile!!.id) },
            onLogout = {
                scope.launch {
                    try { supabase.auth.signOut() } catch (_: Exception) {}
                    userId = null
                    userProfile = null
                }
            }
        )
    }
}

@Composable
fun AuthScreen(onAuthSuccess: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isRegister by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var adminCode by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("ШКОЛА №30", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(
            if (isRegister) "Регистрация аккаунта" else "Вход в систему",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.height(24.dp))

        if (isRegister) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Имя и класс (напр. Иван 9А)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Пароль (мин. 6 символов)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation()
        )

        if (isRegister) {
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = adminCode,
                onValueChange = { adminCode = it },
                label = { Text("Код администратора (необязательно)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = {
                if (email.isBlank() || password.length < 6) {
                    Toast.makeText(context, "Введите Email и пароль от 6 символов", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                loading = true
                scope.launch {
                    try {
                        if (isRegister) {
                            val isAdmin = adminCode.trim() == ADMIN_SECRET_CODE
                            supabase.auth.signUpWith(Email) {
                                this.email = email.trim()
                                this.password = password
                            }
                            val uid = supabase.auth.currentUserOrNull()?.id
                                ?: throw Exception("Не удалось получить ID пользователя")

                            val profile = UserProfile(
                                id = uid,
                                name = name.ifBlank { "Пользователь" },
                                email = email.trim(),
                                role = if (isAdmin) "admin" else "user",
                                balance = 500.0
                            )
                            supabase.from("profiles").insert(profile)
                            if (isAdmin) {
                                Toast.makeText(context, "Вы зарегистрированы как АДМИН!", Toast.LENGTH_LONG).show()
                            }
                            onAuthSuccess(uid)
                        } else {
                            supabase.auth.signInWith(Email) {
                                this.email = email.trim()
                                this.password = password
                            }
                            val uid = supabase.auth.currentUserOrNull()?.id
                                                          ?: throw Exception("Ошибка входа")
                            onAuthSuccess(uid)
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Ошибка: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                    } finally {
                        loading = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            enabled = !loading
        ) {
            Text(if (loading) "Загрузка..." else if (isRegister) "Создать аккаунт" else "Войти")
        }

        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { isRegister = !isRegister }) {
            Text(if (isRegister) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(profile: UserProfile, onProfileUpdated: () -> Unit, onLogout: () -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val isAdmin = profile.role == "admin"

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Школа 30", fontWeight = FontWeight.Bold)
                        Text(
                            if (isAdmin) "Режим АДМИНИСТРАТОРА" else "Баланс: ${profile.balance.toInt()} ₽",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isAdmin) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.ShoppingCart, contentDescription = null) },
                    label = { Text("Услуги") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Lightbulb, contentDescription = null) },
                    label = { Text("Предложка") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Person, contentDescription = null) },
                    label = { Text("Профиль") }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (selectedTab) {
                0 -> ServicesScreen(profile, isAdmin, onProfileUpdated)
                1 -> IdeasScreen(profile, isAdmin)
                2 -> ProfileScreen(profile, onProfileUpdated, onLogout)
            }
        }
    }
}

@Composable
fun ServicesScreen(profile: UserProfile, isAdmin: Boolean, onProfileUpdated: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var services by remember { mutableStateOf(emptyList<ServiceItem>()) }
    var editingService by remember { mutableStateOf<ServiceItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    suspend fun loadServices() {
        try {
            services = supabase.from("services").select().decodeList<ServiceItem>()
        } catch (_: Exception) {}
    }

    LaunchedEffect(Unit) {
        while (true) {
            loadServices()
            delay(3000)
        }
    }

    Scaffold(
        floatingActionButton = {
            if (isAdmin) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить услугу")
                }
            }
        }
    ) { pad ->
        if (services.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                Text("Пока нет доступных услуг")
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(services, key = { it.id }) { service ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(service.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${service.price.toInt()} ₽",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (service.description.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(service.description, style = MaterialTheme.typography.bodyMedium)
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (profile.balance >= service.price) {
                                            scope.launch {
                                                val newBalance = profile.balance - service.price
                                                supabase.from("profiles").update({
                                                    set("balance", newBalance)
                                                }) { filter { eq("id", profile.id) } }

                                                supabase.from("receipts").insert(
                                                    ReceiptInsert(profile.id, service.title, service.price)
                                                )
                                                onProfileUpdated()
                                                Toast.makeText(context, "Оплачено: ${service.title}!", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            Toast.makeText(context, "Недостаточно средств на балансе", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Оплатить")
                                }

                                if (isAdmin) {
                                    OutlinedButton(onClick = { editingService = service }) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                supabase.from("services").delete { filter { eq("id", service.id) } }
                                                loadServices()
                                                Toast.makeText(context, "Удалено", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ServiceEditDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { title, desc, price ->
                scope.launch {
                    supabase.from("services").insert(ServiceInsert(title, desc, price))
                    loadServices()
                    showAddDialog = false
                }
            }
        )
    }

    editingService?.let { item ->
        ServiceEditDialog(
            initial = item,
            onDismiss = { editingService = null },
            onSave = { title, desc, price ->
                scope.launch {
                    supabase.from("services").update({
                        set("title", title)
                        set("description", desc)
                        set("price", price)
                    }) { filter { eq("id", item.id) } }
                    loadServices()
                    editingService = null
                }
            }
        )
    }
}

@Composable
fun ServiceEditDialog(
    initial: ServiceItem?,
    onDismiss: () -> Unit,
    onSave: (String, String, Double) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var desc by remember { mutableStateOf(initial?.description ?: "") }
