package com.school30.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

val BASE_URL = "https://" + "myufbhpjexeowsfxyjce.supabase.co"
const val API_KEY = "sb_publishable_tf7HSXdAZ3IIJG9-ReWr6Q_ybpSXVGv"
const val ADMIN_CODE = "SCHOOLADMIN30LIPSI22819882605"

data class UserProfile(val id: String, val token: String, val name: String, val email: String, val role: String, val balance: Double)
data class ServiceItem(val id: String, val title: String, val description: String, val price: Double)
data class IdeaItem(val id: String, val title: String, val description: String, val suggestedPrice: Double, val authorName: String, val likes: List<String>)
data class ReceiptItem(val id: String, val serviceTitle: String, val price: Double)

object Api {
    private suspend fun req(method: String, path: String, token: String? = null, body: String? = null, prefer: String? = null): String = withContext(Dispatchers.IO) {
        val conn = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (method == "PATCH") "POST" else method
            if (method == "PATCH") setRequestProperty("X-HTTP-Method-Override", "PATCH")
            setRequestProperty("apikey", API_KEY)
            setRequestProperty("Authorization", "Bearer " + (token ?: API_KEY))
            setRequestProperty("Content-Type", "application/json")
            if (prefer != null) setRequestProperty("Prefer", prefer)
            connectTimeout = 15000
            readTimeout = 15000
            if (body != null) {
                doOutput = true
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) throw Exception("Ошибка $code: $text")
        text
    }

    suspend fun signUp(name: String, email: String, pass: String, isAdmin: Boolean): UserProfile {
        val res = JSONObject(req("POST", "/auth/v1/signup", body = JSONObject().put("email", email).put("password", pass).toString()))
        val uid = (res.optJSONObject("user") ?: res).optString("id")
        if (uid.isBlank()) throw Exception("Не удалось создать аккаунт")
        val token = res.optString("access_token").ifBlank { API_KEY }
        val role = if (isAdmin) "admin" else "user"
        val prof = JSONObject().put("id", uid).put("name", name).put("email", email).put("role", role).put("balance", 500.0).toString()
        req("POST", "/rest/v1/profiles", token = token, body = prof, prefer = "return=minimal")
        return UserProfile(uid, token, name, email, role, 500.0)
    }

    suspend fun signIn(email: String, pass: String): UserProfile {
        val res = JSONObject(req("POST", "/auth/v1/token?grant_type=password", body = JSONObject().put("email", email).put("password", pass).toString()))
        val token = res.optString("access_token")
        val uid = res.optJSONObject("user")?.optString("id") ?: ""
        if (uid.isBlank() || token.isBlank()) throw Exception("Неверный email или пароль")
        return getProfile(uid, token)
    }

    suspend fun getProfile(uid: String, token: String): UserProfile {
        val arr = JSONArray(req("GET", "/rest/v1/profiles?id=eq.$uid&select=*", token = token))
        val o = arr.getJSONObject(0)
        return UserProfile(uid, token, o.optString("name", "Ученик"), o.optString("email"), o.optString("role", "user"), o.optDouble("balance", 500.0))
    }

    suspend fun setBalance(uid: String, token: String, bal: Double) {
        req("PATCH", "/rest/v1/profiles?id=eq.$uid", token = token, body = JSONObject().put("balance", bal).toString())
    }

    suspend fun getServices(token: String): List<ServiceItem> {
        val arr = JSONArray(req("GET", "/rest/v1/services?select=*", token = token))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ServiceItem(o.getString("id"), o.optString("title"), o.optString("description"), o.optDouble("price", 0.0))
        }
    }

    suspend fun addService(token: String, t: String, d: String, p: Double) {
        req("POST", "/rest/v1/services", token = token, body = JSONObject().put("title", t).put("description", d).put("price", p).toString())
    }

    suspend fun updService(token: String, id: String, t: String, d: String, p: Double) {
        req("PATCH", "/rest/v1/services?id=eq.$id", token = token, body = JSONObject().put("title", t).put("description", d).put("price", p).toString())
    }

    suspend fun delService(token: String, id: String) {
        req("DELETE", "/rest/v1/services?id=eq.$id", token = token)
    }

    suspend fun getIdeas(token: String): List<IdeaItem> {
        val arr = JSONArray(req("GET", "/rest/v1/ideas?select=*", token = token))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val la = o.optJSONArray("likes") ?: JSONArray()
            IdeaItem(o.getString("id"), o.optString("title"), o.optString("description"), o.optDouble("suggested_price", 0.0), o.optString("author_name", "Ученик"), (0 until la.length()).map { la.getString(it) })
        }.sortedByDescending { it.likes.size }
    }

    suspend fun addIdea(token: String, t: String, d: String, p: Double, author: String, uid: String) {
        req("POST", "/rest/v1/ideas", token = token, body = JSONObject().put("title", t).put("description", d).put("suggested_price", p).put("author_name", author).put("likes", JSONArray().put(uid)).toString())
    }

    suspend fun setLikes(token: String, id: String, likes: List<String>) {
        val ja = JSONArray().apply { likes.forEach { put(it) } }
        req("PATCH", "/rest/v1/ideas?id=eq.$id", token = token, body = JSONObject().put("likes", ja).toString())
    }

    suspend fun delIdea(token: String, id: String) {
        req("DELETE", "/rest/v1/ideas?id=eq.$id", token = token)
    }

    suspend fun addReceipt(token: String, uid: String, t: String, p: Double) {
        req("POST", "/rest/v1/receipts", token = token, body = JSONObject().put("user_id", uid).put("service_title", t).put("price", p).toString())
    }

    suspend fun getReceipts(token: String, uid: String): List<ReceiptItem> {
        val arr = JSONArray(req("GET", "/rest/v1/receipts?user_id=eq.$uid&select=*", token = token))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ReceiptItem(o.getString("id"), o.optString("service_title"), o.optDouble("price", 0.0))
        }.reversed()
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var crash by mutableStateOf<String?>(null)
        Thread.setDefaultUncaughtExceptionHandler { _, t -> crash = t.stackTraceToString() }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                val err = crash
                if (err != null) {
                    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
                        Text("Ошибка:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        Text(err)
                    }
                } else AppRoot()
            }
        }
    }
}

@Composable
fun AppRoot() {
    var profile by remember { mutableStateOf<UserProfile?>(null) }
    val sc = rememberCoroutineScope()
    if (profile == null) AuthScreen { profile = it }
    else MainScreen(profile!!, { sc.launch { try { profile = Api.getProfile(profile!!.id, profile!!.token) } catch (_: Exception) {} } }) { profile = null }
}

@Composable
fun AuthScreen(onOk: (UserProfile) -> Unit) {
    val ctx = LocalContext.current; val sc = rememberCoroutineScope()
    var reg by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }; var email by remember { mutableStateOf("") }; var pass by remember { mutableStateOf("") }; var code by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("ШКОЛА №30", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        if (reg) { OutlinedTextField(name, { name = it }, label = { Text("Имя и класс") }, modifier = Modifier.fillMaxWidth(), singleLine = true); Spacer(Modifier.height(8.dp)) }
        OutlinedTextField(email, { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button({ sc.launch { try { Api.setBalance(p.id, p.token, p.balance + 500.0); onUpd(); Toast.makeText(ctx, "+500 ₽", Toast.LENGTH_SHORT).show() } catch (: Exception) {} } }) { Text("+500 ₽") }; OutlinedButton(onOut) { Text("Выйти") } }
Spacer(Modifier.height(12.dp)); Text("Чеки:", fontWeight = FontWeight.Bold)
LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) { items(list, key = { it.id }) { r -> Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(r.serviceTitle); Text("-${r.price.toInt()} ₽") } } } }
}
}
// END
