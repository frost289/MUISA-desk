package mw.muisa.pcfix

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import mw.muisa.pcfix.ui.theme.MuisaYellow

data class NavItem(val label: String, val icon: ImageVector)

val NavPad = 110.dp

@Composable
fun rememberOnline(): Boolean {
    val ctx = LocalContext.current
    val cm = remember { ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
    var online by remember { mutableStateOf(cm.activeNetwork != null) }
    DisposableEffect(Unit) {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = false }
        }
        cm.registerDefaultNetworkCallback(cb)
        onDispose { cm.unregisterNetworkCallback(cb) }
    }
    return online
}

// Fade + slide-up entrance, optionally staggered
@Composable
fun Appear(delayMs: Int = 0, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); shown = true }
    AnimatedVisibility(shown, enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 8 }) { content() }
}

@Composable
fun FloatingNav(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.padding(horizontal = 16.dp, vertical = 12.dp), shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp, shadowElevation = 10.dp) {
        Row(Modifier.padding(6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            items.forEachIndexed { i, item ->
                val sel = i == selected
                val bg by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, label = "navbg")
                val fg by animateColorAsState(if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, label = "navfg")
                Row(Modifier.clip(RoundedCornerShape(26.dp)).background(bg)
                        .selectable(sel, onClick = { onSelect(i) }, role = Role.Tab)
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(item.icon, if (sel) null else item.label, tint = fg)
                    AnimatedVisibility(sel, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                        Text(item.label, Modifier.padding(start = 8.dp), color = fg, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun Shell(items: List<NavItem>, tab: Int, onTab: (Int) -> Unit, content: @Composable (Int) -> Unit) {
    val online = rememberOnline()
    val pending by pendingWrites
    val msg by message
    val host = remember { SnackbarHostState() }
    LaunchedEffect(msg) { msg?.let { host.showSnackbar(it); message.value = null } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(!online || pending) {
                Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                    Row(Modifier.padding(10.dp), Arrangement.Center, Alignment.CenterVertically) {
                        Icon(if (!online) Icons.Rounded.WifiOff else Icons.Rounded.Sync, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (!online) "Offline — your changes are saved and will sync automatically" else "Syncing changes…",
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            AnimatedContent(tab, Modifier.weight(1f), transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                label = "tabs") { t -> content(t) }
        }
        FloatingNav(items, tab, onTab, Modifier.align(Alignment.BottomCenter))
        SnackbarHost(host, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) = Row(
    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(5.dp).height(if (subtitle == null) 36.dp else 56.dp).clip(RoundedCornerShape(3.dp)).background(MuisaYellow))
    Spacer(Modifier.width(12.dp))
    Column {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String) = Appear {
    Column(Modifier.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
            Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun TicketProgress(status: String) {
    val labels = listOf("Received", "In repair", "Ready", "Collected")
    val icons = listOf(Icons.Rounded.Inbox, Icons.Rounded.Build, Icons.Rounded.CheckCircle, Icons.Rounded.Verified)
    val idx = listOf("REGISTERED", "IN_REPAIR", "DONE", "COLLECTED").indexOf(status).coerceAtLeast(0)
    val p by animateFloatAsState((idx + 1) / 4f, tween(600), label = "progress")
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        LinearProgressIndicator({ p }, Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                val on = i <= idx
                val c by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    tween(500), label = "step")
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) c else Color.Transparent).border(2.dp, c, CircleShape),
                        Alignment.Center) {
                        Icon(icons[i], null, Modifier.size(18.dp), tint = if (on) MaterialTheme.colorScheme.onPrimary else c)
                    }
                    Text(l, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                        color = if (i == idx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
