package com.example.mysecurespace

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.security.MessageDigest

class MainActivity : ComponentActivity() {
    private var unlocked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Screenshot and recent-apps preview are blocked
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val colors = darkColorScheme(
            primary = Color(0xFF7FD1C1),
            background = Color(0xFF10232B),
            surface = Color(0xFF17323C)
        )
        setContent {
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) {
                    if (unlocked) HomeScreen() else LockScreen { unlocked = true }
                }
            }
        }
    }

    // Lock again when the user leaves the app
    override fun onStop() {
        super.onStop()
        unlocked = false
    }
}

private fun hash(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("space", Context.MODE_PRIVATE) }
    val saved = prefs.getString("pin", null)
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            if (saved == null) "নতুন PIN দিন" else "PIN দিন",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { new ->
                if (new.length <= 6 && new.all { it.isDigit() }) pin = new
            },
            label = { Text("৪ থেকে ৬ সংখ্যা") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(error, color = MaterialTheme.colorScheme.error)
        Button(
            onClick = {
                when {
                    pin.length < 4 -> error = "কমপক্ষে ৪ সংখ্যা দিন"
                    saved == null -> {
                        prefs.edit().putString("pin", hash(pin)).apply()
                        onUnlock()
                    }
                    saved == hash(pin) -> onUnlock()
                    else -> error = "ভুল PIN, আবার চেষ্টা করুন"
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("খুলুন") }
    }
}

// One entry = "packageName|number"
data class Slot(val pkg: String, val number: Int)

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val pm = context.packageManager
    val prefs = remember { context.getSharedPreferences("space", Context.MODE_PRIVATE) }

    val installed = remember {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(query, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != context.packageName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }
    val names = remember { installed.toMap() }

    var slots by remember {
        val stored = prefs.getStringSet("slots", null)
        val start = stored?.map {
            val (p, n) = it.split("|")
            Slot(p, n.toInt())
        } ?: listOf(Slot("com.android.vending", 1), Slot("com.android.chrome", 1))
        mutableStateOf(start)
    }
    var picking by remember { mutableStateOf(false) }

    fun save(list: List<Slot>) {
        slots = list
        prefs.edit().putStringSet("slots", list.map { "${it.pkg}|${it.number}" }.toSet()).apply()
    }

    BackHandler(enabled = picking) { picking = false }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Text(
            if (picking) "অ্যাপ বেছে নিন" else "আমার স্পেস",
            style = MaterialTheme.typography.headlineMedium
        )
        if (!picking) {
            Text("পরীক্ষামূলক: কপিগুলো এখনো আলাদা অ্যাকাউন্ট নয়")
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(Modifier.weight(1f)) {
            if (picking) {
                items(installed) { (pkg, label) ->
                    Text(
                        label,
                        Modifier.fillMaxWidth().clickable {
                            val next = (slots.filter { it.pkg == pkg }
                                .maxOfOrNull { it.number } ?: 0) + 1
                            save(slots + Slot(pkg, next))
                            picking = false
                        }.padding(vertical = 16.dp)
                    )
                }
            } else {
                items(slots.sortedWith(compareBy({ it.pkg }, { it.number }))) { slot ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            "${names[slot.pkg] ?: slot.pkg} ${slot.number}",
                            Modifier.weight(1f).clickable {
                                val launch = pm.getLaunchIntentForPackage(slot.pkg)
                                if (launch != null) context.startActivity(launch)
                                else Toast.makeText(
                                    context, "ফোনে অ্যাপটি পাওয়া যায়নি", Toast.LENGTH_SHORT
                                ).show()
                            }.padding(vertical = 16.dp)
                        )
                        TextButton(onClick = { save(slots - slot) }) { Text("সরান") }
                    }
                }
            }
        }

        Button(onClick = { picking = !picking }, modifier = Modifier.fillMaxWidth()) {
            Text(if (picking) "ফিরে যান" else "অ্যাপ যোগ করুন")
        }
    }
}
