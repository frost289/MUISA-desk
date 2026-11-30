package mw.muisa.pcfix

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import mw.muisa.pcfix.ui.theme.MuisaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MuisaTheme { Welcome() } }
    }
}

@Composable
fun Welcome() {
    val ctx = LocalContext.current
    val firebaseOk = runCatching { FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            Image(painterResource(R.drawable.muisa_logo), "MUISA logo", Modifier.size(140.dp))
            Text("MUISA PC Fix", style = MaterialTheme.typography.headlineLarge)
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Campus PC maintenance", style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(if (firebaseOk) "Firebase: connected" else "Firebase: not connected yet",
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Button(onClick = {}, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Get started")
            }
        }
    }
}
