package uz.vimis.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class UserProfile(
    val id: String,
    val email: String,
    val fullName: String,
    val phone: String,
    val role: String,
)

internal data class StoreSummary(
    val id: String,
    val name: String,
    val description: String,
    val categoryName: String,
    val storeId: String,
)

internal data class ProductSummary(
    val id: String,
    val name: String,
    val description: String,
    val imageUrl: String,
    val price: Long,
    val businessId: String,
)

internal data class OrderSummary(
    val id: String,
    val number: String,
    val status: String,
    val total: Long,
    val createdAt: String,
    val businessName: String,
)

private data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val userId: String,
)

private class SessionStore(context: Context) {
    private val preferences = context.getSharedPreferences("vimis_secure_session", Context.MODE_PRIVATE)
    private val alias = "vimis.session.aes"

    fun read(): AuthSession? {
        val encoded = preferences.getString("session", null) ?: return null
        return try {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = packed.copyOfRange(0, 12)
            val ciphertext = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            parseSession(cipher.doFinal(ciphertext).decodeToString())
        } catch (_: Exception) {
            clear()
            throw IllegalStateException("Saqlangan seansni ochib bo‘lmadi. Qayta kiring.")
        }
    }

    fun write(session: AuthSession) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ciphertext = cipher.doFinal(session.toJson().encodeToByteArray())
        val packed = cipher.iv + ciphertext
        check(preferences.edit().putString("session", Base64.encodeToString(packed, Base64.NO_WRAP)).commit()) {
            "Seans xavfsiz saqlanmadi."
        }
    }

    fun clear() {
        check(preferences.edit().remove("session").commit()) { "Seansni o‘chirib bo‘lmadi." }
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}

private fun AuthSession.toJson(): String = JSONObject()
    .put("access_token", accessToken)
    .put("refresh_token", refreshToken)
    .put("expires_at", expiresAt)
    .put("user_id", userId)
    .toString()

private fun parseSession(json: String): AuthSession {
    val value = JSONObject(json)
    return AuthSession(
        accessToken = value.getString("access_token"),
        refreshToken = value.getString("refresh_token"),
        expiresAt = value.getLong("expires_at"),
        userId = value.getString("user_id"),
    )
}

internal class SupabaseApi(context: Context) {
    private val store = SessionStore(context.applicationContext)
    private val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY

    fun hasConfiguration(): Boolean = baseUrl.startsWith("https://") && publishableKey.isNotBlank()

    fun hasSession(): Boolean = store.read() != null

    suspend fun signIn(email: String, password: String): UserProfile {
        requireConfiguration()
        val response = request(
            path = "/auth/v1/token?grant_type=password",
            method = "POST",
            body = JSONObject().put("email", email.trim()).put("password", password),
            authenticated = false,
        )
        saveSession(response)
        return profile()
    }

    suspend fun signUp(email: String, password: String, fullName: String, phone: String): Boolean {
        requireConfiguration()
        val response = request(
            path = "/auth/v1/signup",
            method = "POST",
            body = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .put("data", JSONObject().put("full_name", fullName.trim()).put("phone", phone.trim())),
            authenticated = false,
        )
        if (!response.has("access_token") || response.optString("access_token").isBlank()) return false
        saveSession(response)
        return true
    }

    suspend fun profile(): UserProfile {
        val session = validSession()
        val authUser = request("/auth/v1/user", authenticated = true) as JSONObject
        val rows = request(
            path = "/rest/v1/profiles?id=eq.${session.userId}&select=id,full_name,phone,role",
            authenticated = true,
        ) as JSONArray
        val row = rows.optJSONObject(0) ?: throw IllegalStateException("Foydalanuvchi profili topilmadi.")
        return UserProfile(
            id = session.userId,
            email = authUser.optString("email"),
            fullName = row.optString("full_name"),
            phone = row.optString("phone"),
            role = row.optString("role", "user"),
        )
    }

    suspend fun myBusinesses(): List<StoreSummary> {
        val session = validSession()
        val rows = request(
            path = "/rest/v1/businesses?created_by_id=eq.${session.userId}&select=id,name,description,category_name,store_id&order=created_at.desc",
            authenticated = true,
        ) as JSONArray
        return rows.toObjects().map {
            StoreSummary(
                id = it.getString("id"),
                name = it.optString("name"),
                description = it.optString("description"),
                categoryName = it.optString("category_name"),
                storeId = it.optString("store_id"),
            )
        }
    }

    suspend fun businesses(search: String = ""): List<StoreSummary> {
        val term = search.trim()
        val filter = if (term.isEmpty()) "" else "&or=(name.ilike.*${encodeFilter(term)}*,store_id.ilike.*${encodeFilter(term)}*)"
        val rows = request(
            path = "/rest/v1/businesses?is_active=eq.true&select=id,name,description,category_name,store_id&order=created_at.desc&limit=50$filter",
            authenticated = false,
        ) as JSONArray
        return rows.toObjects().map {
            StoreSummary(
                id = it.getString("id"),
                name = it.optString("name"),
                description = it.optString("description"),
                categoryName = it.optString("category_name"),
                storeId = it.optString("store_id"),
            )
        }
    }

    suspend fun products(businessId: String): List<ProductSummary> {
        val rows = request(
            path = "/rest/v1/products?business_id=eq.${encodeFilter(businessId)}&is_active=eq.true&select=id,name,description,image_url,price,business_id&order=created_at.desc&limit=100",
            authenticated = false,
        ) as JSONArray
        return rows.toObjects().map {
            ProductSummary(
                id = it.getString("id"),
                name = it.optString("name"),
                description = it.optString("description"),
                imageUrl = it.optString("image_url"),
                price = it.optLong("price"),
                businessId = it.getString("business_id"),
            )
        }
    }

    suspend fun buyerOrders(): List<OrderSummary> {
        val session = validSession()
        return orders("/rest/v1/orders?user_id=eq.${session.userId}&select=id,order_number,status,total,created_at,business_name&order=created_at.desc")
    }

    suspend fun sellerOrders(businessId: String): List<OrderSummary> =
        orders("/rest/v1/orders?business_id=eq.${encodeFilter(businessId)}&select=id,order_number,status,total,created_at,business_name&order=created_at.desc")

    suspend fun setOrderStatus(orderId: String, status: String, cancellationReason: String = ""): JSONObject {
        val result = request(
            path = "/rest/v1/rpc/vimi_update_order_status",
            method = "POST",
            body = JSONObject()
                .put("p_order_id", orderId)
                .put("p_new_status", status)
                .put("p_cancellation_reason", cancellationReason),
            authenticated = true,
        )
        return result as? JSONObject ?: throw IllegalStateException("Buyurtma holati yangilanmadi.")
    }

    suspend fun courierState(): JSONObject {
        val result = request(
            path = "/rest/v1/rpc/vimi_courier_get_state",
            method = "POST",
            body = JSONObject(),
            authenticated = true,
        )
        return result as? JSONObject ?: throw IllegalStateException("Kuryer holati yuklanmadi.")
    }

    suspend fun adminOverview(): Map<String, Long> {
        val businesses = count("/rest/v1/businesses?is_active=eq.true&select=id")
        val products = count("/rest/v1/products?is_active=eq.true&select=id")
        val categories = count("/rest/v1/categories?select=id")
        return mapOf("businesses" to businesses, "products" to products, "categories" to categories)
    }

    suspend fun signOut() {
        val session = store.read()
        if (session != null) {
            request(
                path = "/auth/v1/logout",
                method = "POST",
                body = JSONObject(),
                session = session,
                authenticated = true,
            )
        }
        store.clear()
    }

    private suspend fun orders(path: String): List<OrderSummary> {
        val rows = request(path, authenticated = true) as JSONArray
        return rows.toObjects().map {
            OrderSummary(
                id = it.getString("id"),
                number = it.optString("order_number"),
                status = it.optString("status"),
                total = it.optLong("total"),
                createdAt = it.optString("created_at"),
                businessName = it.optString("business_name"),
            )
        }
    }

    private suspend fun count(path: String): Long {
        val rows = request(path, authenticated = true) as JSONArray
        return rows.length().toLong()
    }

    private suspend fun validSession(): AuthSession {
        val session = store.read() ?: throw IllegalStateException("Davom etish uchun hisobga kiring.")
        if (session.expiresAt > System.currentTimeMillis() + 60_000) return session
        val refreshed = request(
            path = "/auth/v1/token?grant_type=refresh_token",
            method = "POST",
            body = JSONObject().put("refresh_token", session.refreshToken),
            authenticated = false,
        )
        return saveSession(refreshed)
    }

    private fun saveSession(response: JSONObject): AuthSession {
        val user = response.optJSONObject("user") ?: throw IllegalStateException("Supabase foydalanuvchi ma’lumotini qaytarmadi.")
        val session = AuthSession(
            accessToken = response.optString("access_token"),
            refreshToken = response.optString("refresh_token"),
            expiresAt = System.currentTimeMillis() + response.optLong("expires_in", 3600) * 1000,
            userId = user.optString("id"),
        )
        if (session.accessToken.isBlank() || session.refreshToken.isBlank() || session.userId.isBlank()) {
            throw IllegalStateException("Supabase seans ma’lumoti to‘liq emas.")
        }
        store.write(session)
        return session
    }

    private suspend fun request(
        path: String,
        method: String = "GET",
        body: JSONObject? = null,
        authenticated: Boolean,
        session: AuthSession? = null,
    ): Any = withContext(Dispatchers.IO) {
        requireConfiguration()
        val current = if (authenticated) session ?: validSession() else null
        val connection = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("apikey", publishableKey)
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            setRequestProperty("Authorization", "Bearer ${current?.accessToken ?: publishableKey}")
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().encodeToByteArray()) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(text).optString("message") }.getOrNull()
                throw IllegalStateException(message?.takeIf(String::isNotBlank) ?: "Supabase so‘rovi bajarilmadi ($status).")
            }
            when {
                text.isBlank() -> JSONObject()
                text.trimStart().startsWith("[") -> JSONArray(text)
                else -> JSONObject(text)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun requireConfiguration() {
        check(hasConfiguration()) {
            "Supabase sozlanmagan. local.properties ichida supabase.url va supabase.publishableKey qiymatlarini kiriting."
        }
    }

    private fun encodeFilter(value: String): String =
        java.net.URLEncoder.encode(value.replace(',', ' ').replace('%', ' '), Charsets.UTF_8.name())
}

private fun JSONArray.toObjects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }
