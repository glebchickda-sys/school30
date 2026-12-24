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
import io.github.jan.tennert.supabase.gotrue.*
import io.github.jan.tennert.supabase.gotrue.providers.builtin.Email
import io.github.jan.tennert.supabase.postgrest.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

val supabase by lazy {
    createSupabaseClient("https://" + "myufbhpjexeowsfxyjce.supabase.co", "sb_publishable_tf7HSXdAZ3IIJG9-ReWr6Q_ybpSXVGv") {
        install(Auth) { sessionManager = MemorySessionManager(); codeVerifierCache = MemoryCodeVerifierCache() }
        install(Postgrest)
    }
}

@Serializable data class UserProfile(val id: String = "", val name: String = "", val email: String = "", val role: String = "user", val balance: Double = 500.0)
@Serializable data class ServiceItem(val id: String = "", val title: String = "", val description: String = "", val price: Double = 0.0)
@Serializable data class ServiceInsert(val title: String, val description: String, val price: Double)
@Serializable data class IdeaItem(val id: String = "", val title: String = "", val description: String = "", @SerialName("suggested_price") val suggestedPrice: Double = 0.0, @SerialName("author_name") val authorName: String = "", val likes: List<String> = emptyList())
@Serializable data class IdeaInsert(val title: String, val description: String, @SerialName("suggested_price") val suggestedPrice: Double, @SerialName("author_name") val authorName: String, val likes: List<String>)
@Serializable data class ReceiptItem(val id: String = "", @SerialName("user_id") val userId: String = "", @SerialName("service_title") val serviceTitle: String = "", val price: Double = 0.0)
@Serializable data class ReceiptInsert(@SerialName("user_id") val userId: String, @SerialName("service_title") val serviceTitle: String, val price: Double)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = lightColorScheme()) { App() } }
    }
}

@Composable
fun App() {
    var err by remember { mutableStateOf<String?>(null) }; var uid by remember { mutableStateOf<String?>(null) }; var p by remember { mutableStateOf<UserProfile?>(null) }
    val sc = rememberCoroutineScope()
    LaunchedEffect(Unit) { try { uid = supabase.auth.currentUserOrNull()?.id } catch (e: Exception) { err = e.stackTraceToString() } }
    fun reload(id: String) { sc.launch { try { p = supabase.from("profiles").select { filter { eq("id", id) } }.decodeSingleOrNull() } catch (_: Exception) {} } }
    LaunchedEffect(uid) { if (uid != null) reload(uid!!) else p = null }
    if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
    else if (uid == null) AuthUI { uid = it }
    else if (p == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    else MainUI(p!!, { reload(p!!.id) }) { sc.launch { try { supabase.auth.signOut() } catch (_: Exception) {}; uid = null; p = null } }
}

@Composable
fun AuthUI(onOk: (String) -> Unit) {
    val ctx = LocalContext.current; val sc = rememberCoroutineScope()
    var reg by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }; var email by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }; var code by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("ШКОЛА №30", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        if (reg) { OutlinedTextField(name, { name = it }, label = { Text("Имя и класс") }, modifier = Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)) }
        OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp))
        OutlinedTextField(pass, { pass = it }, label = { Text("Пароль (мин 6)") }, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation())
        if (reg) { Spacer(Modifier.height(8.dp)); OutlinedTextField(code, { code = it }, label = { Text("Код админа") }, modifier = Modifier.fillMaxWidth()) }
        Spacer(Modifier.height(16.dp))
        Button(onClick = {
            if (email.isBlank() || pass.length < 6) { Toast.makeText(ctx, "Заполните поля", Toast.LENGTH_SHORT).show(); return@Button }
            busy = true; sc.launch {
                try {
                    if (reg) {
                        val adm = code.trim() == "SCHOOLADMIN30LIPSI22819882605"
                        supabase.auth.signUpWith(Email) { this.email = email.trim(); this.password = pass }
                        val id = supabase.auth.currentUserOrNull()?.id ?: throw Exception("Нет ID")
                        supabase.from("profiles").insert(UserProfile(id, name.ifBlank { "Ученик" }, email.trim(), if (adm) "admin" else "user", 500.0))
                        onOk(id)
                    } else {
                        supabase.auth.signInWith(Email) { this.email = email.trim(); this.password = pass }
                        onOk(supabase.auth.currentUserOrNull()?.id ?: throw Exception("Ошибка входа"))
                    }
                } catch (e: Exception) { Toast.makeText(ctx, e.localizedMessage, Toast.LENGTH_LONG).show() } finally { busy = false }
            }
        }, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text(if (reg) "Создать аккаунт" else "Войти") }
        TextButton({ reg = !reg }) { Text(if (reg) "Войти" else "Регистрация") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainUI(p: UserProfile, onUpd: () -> Unit, onOut: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }; val adm = p.role == "admin"
    Scaffold(
        topBar = { TopAppBar(title = { Column { Text("Школа 30", fontWeight = FontWeight.Bold); Text(if (adm) "АДМИНИСТРАТОР" else "Баланс: ${p.balance.toInt()} ₽", color = if (adm) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) } }) },
        bottomBar = { NavigationBar {
            NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Default.ShoppingCart, null) }, label = { Text("Услуги") })
            NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Default.Lightbulb, null) }, label = { Text("Идеи") })
            NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Default.Person, null) }, label = { Text("Профиль") })
        } }
    ) { pad -> Box(Modifier.padding(pad)) { when (tab) { 0 -> SrvTab(p, adm, onUpd); 1 -> IdeaTab(p, adm); 2 -> ProfTab(p, onUpd, onOut) } } }
}

@Composable
fun SrvTab(p: UserProfile, adm: Boolean, onUpd: () -> Unit) {
    val ctx = LocalContext.current; val sc = rememberCoroutineScope()
    var list by remember { mutableStateOf(emptyList<ServiceItem>()) }; var edit by remember { mutableStateOf<ServiceItem?>(null) }; var add by remember { mutableStateOf(false) }
    suspend fun load() { try { list = supabase.from("services").select().decodeList() } catch (_: Exception) {} }
    LaunchedEffect(Unit) { while (true) { load(); delay(3000) } }
    Scaffold(floatingActionButton = { if (adm) FloatingActionButton({ add = true }) { Icon(Icons.Default.Add, null) } }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { s -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(s.title, fontWeight = FontWeight.Bold); Text("${s.price.toInt()} ₽", fontWeight = FontWeight.Bold) }
                if (s.description.isNotBlank()) Text(s.description)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ if (p.balance >= s.price) sc.launch { supabase.from("profiles").update({ set("balance", p.balance - s.price) }) { filter { eq("id", p.id) } }; supabase.from("receipts").insert(ReceiptInsert(p.id, s.title, s.price)); onUpd(); Toast.makeText(ctx, "Оплачено", Toast.LENGTH_SHORT).show() } else Toast.makeText(ctx, "Мало средств", Toast.LENGTH_SHORT).show() }) { Text("Оплатить") }
                    if (adm) { OutlinedButton({ edit = s }) { Text("Изм.") }; OutlinedButton({ sc.launch { supabase.from("services").delete { filter { eq("id", s.id) } }; load() } }) { Text("Уд.") } }
                }
            } } }
        }
    }
    if (add) Dlg(null, { add = false }) { t, d, pr -> sc.launch { supabase.from("services").insert(ServiceInsert(t, d, pr)); load(); add = false } }
