package `fun`.piepmats.trinkapp

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

interface ApiService {
    @POST("/api/register")
    suspend fun register(@Body body: Map<String, String>): Map<String, Any>

    @POST("/api/remind")
    suspend fun remind(@Body body: Map<String, String>): Map<String, Any>

    @POST("/api/confirm")
    suspend fun confirm(@Body body: Map<String, String>): Map<String, Any>

    companion object {
        val instance: ApiService by lazy {
            Retrofit.Builder()
                .baseUrl("http://217.154.113.37:8000")
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(ApiService::class.java)
        }
    }
}

class MainActivity : AppCompatActivity() {

    private val PREFS_NAME = "TrinkAppPrefs"
    private val KEY_ROLE = "user_role"

    private fun getRole(context: Context): String? {
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ROLE, null)
    }

    private fun setRole(context: Context, role: String) {
        val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ROLE, role).apply()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val savedRole = getRole(this)
        when (savedRole) {
            "sender" -> showSender()
            "receiver" -> showReceiver()
            else -> showRoleSelection()
        }
    }
    // 🔔 Firebase-Service für Push-Benachrichtigungen (innerhalb derselben Datei!)
    class MyFirebaseMessagingService : FirebaseMessagingService() {
        override fun onMessageReceived(message: RemoteMessage) {
            val title = message.notification?.title ?: "💧 Erinnerung"
            val body = message.notification?.body ?: "Hast du schon getrunken?"
            showNotification(applicationContext, title, body)
        }

        private fun showNotification(context: Context, title: String, body: String) {
            val channelId = "trink_channel"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = android.app.NotificationChannel(
                    channelId, "Trink-Erinnerungen", android.app.NotificationManager.IMPORTANCE_HIGH
                )
                context.getSystemService(android.app.NotificationManager::class.java)
                    .createNotificationChannel(channel)
            }

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            NotificationManagerCompat.from(context).notify(1, notification)
        }
    }

    private fun showRoleSelection() {
        // Verstecke die ActionBar/Toolbar, damit kein Titel stört
        supportActionBar?.hide()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Mehr vertikalen Platz oben, damit nichts abgeschnitten wird
            setPadding(40, 180, 40, 40)
        }

        layout.addView(Button(this).apply {
            text = "😽 Ich bin Tinker-Stinker"
            textSize = 18f
            setOnClickListener {
                setRole(this@MainActivity, "sender")
                showSender()
            }
        })

        layout.addView(Button(this).apply {
            text = "👶 Ich bin Stinki"
            textSize = 18f
            setOnClickListener {
                setRole(this@MainActivity, "receiver")
                showReceiver()
            }
        })

        setContentView(layout)
    }

    private fun showSender() {
        setContentView(Button(this).apply {
            text = "💧 Erinnerung an Stinki senden"
            textSize = 20f
            setOnClickListener {
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        ApiService.instance.remind(mapOf("from" to "sender", "to" to "receiver"))
                        runOnUiThread { Toast.makeText(this@MainActivity, "✅ Erinnerung gesendet!", Toast.LENGTH_SHORT).show() }
                    } catch (e: Exception) {
                        runOnUiThread { Toast.makeText(this@MainActivity, "❌ Fehler: ${e.message}", Toast.LENGTH_LONG).show() }
                    }
                }
            }
        })
    }

    private fun showReceiver() {

        // 🔔 1. Berechtigung anfordern (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

// 🔔 2. FCM-Token registrieren
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        ApiService.instance.register(mapOf("user_id" to "receiver", "token" to token))
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }
        // Simuliere FCM-Token-Registrierung
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ApiService.instance.register(mapOf("user_id" to "receiver", "token" to "stinki_token_${System.currentTimeMillis()}"))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        setContentView(Button(this).apply {
            text = "✅ Ja, Stinki hat getrunken!"
            textSize = 20f
            setOnClickListener {
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        ApiService.instance.confirm(mapOf("user_id" to "receiver"))
                        runOnUiThread { Toast.makeText(this@MainActivity, "Danke, Stinki! 🌟", Toast.LENGTH_SHORT).show() }
                    } catch (e: Exception) {
                        runOnUiThread { Toast.makeText(this@MainActivity, "Fehler: ${e.message}", Toast.LENGTH_LONG).show() }
                    }
                }
            }
        })
    }
}