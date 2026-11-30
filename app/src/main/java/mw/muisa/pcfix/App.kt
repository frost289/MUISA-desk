package mw.muisa.pcfix

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import mw.muisa.pcfix.data.AppUser
import mw.muisa.pcfix.data.Ticket
import mw.muisa.pcfix.ui.theme.MuisaDeepGreen
import mw.muisa.pcfix.ui.theme.MuisaGreen
import java.util.UUID

private val pill = RoundedCornerShape(50)
private val cardShape = RoundedCornerShape(28.dp)
private val listPad = PaddingValues(16.dp, 8.dp, 16.dp, NavPad)

// ---------- shared components ----------
@Composable
fun Field(v: String, on: (String) -> Unit, label: String, kb: KeyboardType = KeyboardType.Text, pw: Boolean = false) =
    OutlinedTextField(v, on, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        shape = RoundedCornerShape(20.dp), keyboardOptions = KeyboardOptions(keyboardType = kb),
        visualTransformation = if (pw) PasswordVisualTransformation() else VisualTransformation.None)

@Composable
fun PillButton(text: String, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().height(52.dp), enabled = enabled, shape = pill) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text)
    }

@Composable
fun OutlinedPill(text: String, icon: ImageVector? = null, onClick: () -> Unit) =
    OutlinedButton(onClick, Modifier.fillMaxWidth().height(52.dp), shape = pill) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text)
    }

@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth(), cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium); content()
        }
    }

@Composable
fun Message(text: String, loading: Boolean = false, signOut: Boolean = true) = Column(
    Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    if (loading) CircularProgressIndicator()
    Text(text, style = MaterialTheme.typography.titleMedium)
    if (signOut) TextButton({ FirebaseAuth.getInstance().signOut() }) { Text("Sign out") }
}

@Composable
fun TicketCard(t: Ticket, modifier: Modifier = Modifier, actions: @Composable ColumnScope.() -> Unit = {}) {
    Card(modifier.fillMaxWidth(), cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(t.number, style = MaterialTheme.typography.titleLarge)
                Text(statusLabel(t.status), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            Text("${t.device}${if (t.issue.isNotBlank()) " — " + t.issue else ""}", style = MaterialTheme.typography.titleMedium)
            Text("${t.clientName} · ${t.clientPhone}", style = MaterialTheme.typography.bodyMedium)
            Text("Technician: ${t.technicianName}", style = MaterialTheme.typography.bodySmall)
            TicketProgress(t.status)
            actions()
        }
    }
}

// ---------- entry & routing ----------
@Composable
fun App() {
    val ctx = LocalContext.current
    if (FirebaseApp.getApps(ctx).isEmpty()) Message("Firebase is not configured in this build.", signOut = false) else Root()
}

@Composable
fun Root() {
    val auth = remember { FirebaseAuth.getInstance() }
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val l = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(l)
        onDispose { auth.removeAuthStateListener(l) }
    }
    val id = uid
    if (id == null) LoggedOut() else Gate(id)
}

@Composable
fun Gate(uid: String) {
    var me by remember(uid) { mutableStateOf<AppUser?>(null) }
    DisposableEffect(uid) {
        val r = db.collection("users").document(uid).addSnapshotListener { s, _ ->
            if (s != null) me = if (s.exists()) parseUser(s) else null
        }
        onDispose { r.remove() }
    }
    val u = me
    when {
        u == null -> Message("Loading your profile… (the first login needs internet)", loading = true)
        u.status == "removed" -> Message("This account is no longer active. Please speak to a MUISA admin.")
        u.status == "pending" -> Message("Thanks ${u.name}! Your registration is waiting for admin approval.")
        u.role == "technician" -> TechHome(u)
        u.role == "admin" || u.role == "desk" -> StaffHome(u)
        else -> UserHome(u)
    }
}

// ---------- logged-out: welcome, login, register ----------
@Composable
fun LoggedOut() {
    var screen by remember { mutableStateOf("welcome") }
    BackHandler(screen != "welcome") { screen = "welcome" }
    AnimatedContent(screen, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "auth") { s ->
        if (s == "welcome") Welcome({ screen = "login" }, { screen = "register" })
        else AuthScreen(s == "register", { screen = if (s == "register") "login" else "register" }, { screen = "welcome" })
    }
}

@Composable
fun StepRow(icon: ImageVector, title: String, text: String, delay: Int) = Appear(delay) {
    Card(Modifier.fillMaxWidth(), cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            }
            Column { Text(title, style = MaterialTheme.typography.titleMedium); Text(text, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
fun Welcome(onLogin: () -> Unit, onRegister: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(14.dp)) {
        Appear {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
                .background(Brush.verticalGradient(listOf(MuisaGreen, MuisaDeepGreen))).padding(24.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(painterResource(R.drawable.muisa_logo), "MUISA logo", Modifier.size(84.dp).clip(CircleShape).background(Color.White))
                    Text("Got a faulty PC?", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    Text("MUISA's ICT students will fix it at the campus PC maintenance event. Track your PC from drop-off to pick-up.",
                        color = Color.White.copy(alpha = 0.92f))
                }
            }
        }
        Appear(120) { Text("How it works", style = MaterialTheme.typography.titleLarge) }
        StepRow(Icons.Rounded.PersonAdd, "Create an account", "Sign up with your name and WhatsApp number.", 200)
        StepRow(Icons.Rounded.QrCodeScanner, "Hand over your PC", "A registered technician is matched to your PC and you get a ticket number.", 300)
        StepRow(Icons.Rounded.Notifications, "Get notified", "We message you on WhatsApp when it's fixed. Collect it with your ticket.", 400)
        Appear(500) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Create account", icon = Icons.Rounded.PersonAdd, onClick = onRegister)
                OutlinedPill("I already have an account", Icons.Rounded.Login, onLogin)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun AuthScreen(register: Boolean, onSwitch: () -> Unit, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val auth = FirebaseAuth.getInstance()
    val valid = email.contains("@") && pw.length >= 6 && (!register || (name.isNotBlank() && phone.count { it.isDigit() } >= 9))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.spacedBy(12.dp)) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Appear {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (register) "Create your account" else "Welcome back", style = MaterialTheme.typography.headlineLarge)
                Text(if (register) "It takes under a minute." else "Log in to track your PC.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (register) {
            Field(name, { name = it }, "Full name")
            Field(phone, { phone = it }, "WhatsApp number (e.g. 0999 123 456)", KeyboardType.Phone)
        }
        Field(email, { email = it }, "Email", KeyboardType.Email)
        Field(pw, { pw = it }, "Password (at least 6 characters)", KeyboardType.Password, true)
        AnimatedVisibility(err.isNotEmpty()) { Text(err, color = MaterialTheme.colorScheme.error) }
        PillButton(if (busy) "Please wait…" else if (register) "Create account" else "Log in", enabled = valid && !busy) {
            busy = true; err = ""
            if (register) {
                auth.createUserWithEmailAndPassword(email.trim(), pw).addOnSuccessListener { r ->
                    val id = r.user!!.uid
                    db.collection("users").document(id).set(AppUser(id, name.trim(), phone.trim(), "user", "approved"))
                    busy = false
                }.addOnFailureListener { err = friendly(it); busy = false }
            } else {
                auth.signInWithEmailAndPassword(email.trim(), pw).addOnSuccessListener { busy = false }
                    .addOnFailureListener { err = friendly(it); busy = false }
            }
        }
        TextButton(onSwitch, Modifier.align(Alignment.CenterHorizontally)) {
            Text(if (register) "Already have an account? Log in" else "New here? Create an account")
        }
        Text("You need internet the first time. After that the app works offline.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- user (client) ----------
@Composable
fun UserHome(u: AppUser) {
    var tab by remember { mutableStateOf(0) }
    val q = remember(u.uid) { db.collection("tickets").whereEqualTo("clientId", u.uid) }
    val tickets = Live(q, true, ::parseTicket).sortedByDescending { it.createdAt }
    val ready = tickets.count { it.status == "DONE" }
    var prev by remember { mutableStateOf(-1) }
    LaunchedEffect(ready) {
        val recent = tickets.any { it.status == "DONE" && System.currentTimeMillis() - it.doneAt < 60_000 }
        if (prev in 0 until ready && recent) say("🎉 Your PC is ready for collection!")
        prev = ready
    }
    Shell(listOf(NavItem("Home", Icons.Rounded.Home), NavItem("My PCs", Icons.Rounded.Laptop), NavItem("Settings", Icons.Rounded.Settings)),
        tab, { tab = it }) { t ->
        when (t) { 0 -> UserDash(u, tickets); 1 -> MyPcs(tickets); else -> SettingsTab(u) }
    }
}

@Composable
fun UserDash(u: AppUser, tickets: List<Ticket>) {
    val active = tickets.firstOrNull { it.status != "COLLECTED" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NavPad)) {
        ScreenTitle("Hi, ${u.name.substringBefore(' ')}", "Track your PC here")
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp)) {
            if (active != null) {
                Text("Your PC right now", style = MaterialTheme.typography.titleMedium)
                TicketCard(active)
            } else {
                EmptyState(Icons.Rounded.Laptop, "No PC registered yet",
                    "At the event, give the desk your phone number. Your PC will appear here as soon as it's registered.")
            }
            Text("How it works", style = MaterialTheme.typography.titleLarge)
            StepRow(Icons.Rounded.QrCodeScanner, "1. Hand over your PC", "A registered technician is matched to it and you get a ticket number.", 0)
            StepRow(Icons.Rounded.Build, "2. We fix it", "Watch the progress live in this app.", 100)
            StepRow(Icons.Rounded.Notifications, "3. Get notified", "You'll get a WhatsApp message when it's ready.", 200)
        }
    }
}

@Composable
fun MyPcs(tickets: List<Ticket>) = Column(Modifier.fillMaxSize()) {
    ScreenTitle("My PCs", "${tickets.size} registered")
    if (tickets.isEmpty()) EmptyState(Icons.Rounded.Laptop, "Nothing here yet", "PCs you hand in at the event will show up here.")
    else LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(tickets, key = { it.number }) { TicketCard(it, Modifier.animateItem()) }
    }
}

// ---------- technician ----------
@Composable
fun TechHome(u: AppUser) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    val q = remember(u.uid) { db.collection("tickets").whereEqualTo("technicianId", u.uid) }
    val tickets = Live(q, true, ::parseTicket).sortedByDescending { it.createdAt }
    Shell(listOf(NavItem("Tickets", Icons.Rounded.ConfirmationNumber), NavItem("My QR", Icons.Rounded.QrCode2), NavItem("Settings", Icons.Rounded.Settings)),
        tab, { tab = it }) { t ->
        when (t) {
            0 -> Column(Modifier.fillMaxSize()) {
                ScreenTitle("My tickets", "${tickets.count { it.status != "COLLECTED" }} open")
                if (tickets.isEmpty()) EmptyState(Icons.Rounded.Build, "No PCs yet", "Show your QR (My QR tab) to the desk to get your first PC.")
                else LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(tickets, key = { it.number }) { tk ->
                        TicketCard(tk, Modifier.animateItem()) {
                            when (tk.status) {
                                "REGISTERED" -> PillButton("Start repair", icon = Icons.Rounded.Build) { setStatus(tk, "IN_REPAIR"); say("Repair started") }
                                "IN_REPAIR" -> PillButton("Done — tell the client on WhatsApp", icon = Icons.Rounded.CheckCircle) {
                                    setStatus(tk, "DONE", mapOf("doneAt" to System.currentTimeMillis())); notifyWhatsApp(ctx, tk)
                                }
                                "DONE" -> OutlinedPill(if (tk.notified) "Message sent — send again" else "Notify on WhatsApp", Icons.Rounded.Notifications) { notifyWhatsApp(ctx, tk) }
                            }
                        }
                    }
                }
            }
            1 -> QrView(u)
            else -> SettingsTab(u)
        }
    }
}

@Composable
fun QrView(u: AppUser) = Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Appear {
        Card(shape = cardShape, colors = CardDefaults.cardColors(Color.White)) {
            Image(remember(u.uid) { qrBitmap("muisa:${u.uid}") }, "Your technician QR code", Modifier.padding(20.dp).size(250.dp))
        }
    }
    Text(u.name, style = MaterialTheme.typography.headlineSmall)
    Text("Show this QR to the desk when you take a PC.", color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ---------- staff (desk / admin) ----------
@Composable
fun StaffHome(u: AppUser) {
    var tab by remember { mutableStateOf(0) }
    val admin = u.role == "admin"
    val users = Live(remember { db.collection("users") }, parse = ::parseUser)
    val tickets = Live(remember { db.collection("tickets") }, true, ::parseTicket).sortedByDescending { it.createdAt }
    val keys = if (admin) listOf("intake", "tickets", "admin", "settings") else listOf("intake", "tickets", "settings")
    val nav = keys.map {
        when (it) {
            "intake" -> NavItem("Intake", Icons.Rounded.QrCodeScanner)
            "tickets" -> NavItem("Tickets", Icons.Rounded.ConfirmationNumber)
            "admin" -> NavItem("Admin", Icons.Rounded.AdminPanelSettings)
            else -> NavItem("Settings", Icons.Rounded.Settings)
        }
    }
    Shell(nav, tab, { tab = it }) { t ->
        when (keys[t]) {
            "intake" -> IntakeTab(users)
            "tickets" -> TicketsTab(tickets)
            "admin" -> AdminTab(users, tickets, u)
            else -> SettingsTab(u)
        }
    }
}

@Composable
fun IntakeTab(users: List<AppUser>) {
    val ctx = LocalContext.current
    val usersNow by rememberUpdatedState(users)
    var tech by remember { mutableStateOf<AppUser?>(null) }
    var err by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var device by remember { mutableStateOf("") }
    var issue by remember { mutableStateOf("") }
    var last by remember { mutableStateOf<Ticket?>(null) }
    val linked = if (phone.count { it.isDigit() } >= 9)
        users.firstOrNull { it.status != "removed" && it.phone.isNotBlank() && waNumber(it.phone) == waNumber(phone) } else null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NavPad)) {
        ScreenTitle("New ticket", "Scan the technician's QR first")
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            PillButton(if (tech == null) "Scan technician QR" else "Scan a different technician", icon = Icons.Rounded.QrCodeScanner) {
                scanQr(ctx) { raw ->
                    val t = usersNow.firstOrNull { it.uid == raw.removePrefix("muisa:") && it.role == "technician" && it.status == "approved" }
                    tech = t
                    err = if (t == null) "That QR isn't a registered MUISA technician. Ask them to apply in the app, or ask an admin to add them." else ""
                }
            }
            AnimatedVisibility(err.isNotEmpty()) { Text(err, color = MaterialTheme.colorScheme.error) }
            val t0 = tech
            AnimatedVisibility(t0 != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = pill, color = MaterialTheme.colorScheme.primaryContainer) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Verified, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Registered technician: ${t0?.name ?: ""}", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Field(name, { name = it }, "Client name")
                    Field(phone, { phone = it }, "Client WhatsApp number", KeyboardType.Phone)
                    if (phone.count { it.isDigit() } >= 9) Text(
                        if (linked != null) "✔ Linked to app account: ${linked.name}" else "No app account with this number — they'll still get WhatsApp updates.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Field(device, { device = it }, "Device (e.g. HP laptop)")
                    Field(issue, { issue = it }, "Issue (optional)")
                    PillButton("Create ticket", enabled = t0 != null && name.isNotBlank() && phone.isNotBlank() && device.isNotBlank(),
                        icon = Icons.Rounded.ConfirmationNumber) {
                        if (t0 != null) {
                            val n = nextTicketNumber(ctx)
                            val t = Ticket(number = n, technicianId = t0.uid, technicianName = t0.name, clientId = linked?.uid ?: "",
                                clientName = name.trim(), clientPhone = phone.trim(), device = device.trim(), issue = issue.trim(),
                                createdAt = System.currentTimeMillis())
                            db.collection("tickets").document(n).set(t)
                            last = t; tech = null; name = ""; phone = ""; device = ""; issue = ""
                            say("Ticket $n created")
                        }
                    }
                }
            }
            val l = last
            AnimatedVisibility(l != null, enter = scaleIn(tween(350)) + fadeIn()) {
                Card(Modifier.fillMaxWidth(), cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(20.dp), Arrangement.spacedBy(6.dp)) {
                        Text("Ticket ${l?.number ?: ""}", style = MaterialTheme.typography.headlineMedium)
                        Text("${l?.clientName ?: ""} → ${l?.technicianName ?: ""}", style = MaterialTheme.typography.titleMedium)
                        Text("Give this number to the client. They need it to collect the PC.")
                    }
                }
            }
        }
    }
}

@Composable
fun TicketsTab(tickets: List<Ticket>) {
    val ctx = LocalContext.current
    var f by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Ticket?>(null) }
    val filters = listOf("All" to "", "Waiting" to "REGISTERED", "In repair" to "IN_REPAIR", "Ready" to "DONE", "Collected" to "COLLECTED")
    val shown = tickets.filter { f.isEmpty() || it.status == f }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Tickets", "${tickets.size} in total")
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            filters.forEach { (l, s) ->
                val n = if (s.isEmpty()) tickets.size else tickets.count { it.status == s }
                FilterChip(f == s, { f = s }, { Text("$l ($n)") })
            }
        }
        if (shown.isEmpty()) EmptyState(Icons.Rounded.ConfirmationNumber, "No tickets here", "Tickets will appear as soon as they are created at Intake.")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(shown, key = { it.number }) { t ->
                TicketCard(t, Modifier.animateItem()) {
                    if (t.status == "REGISTERED" || t.status == "IN_REPAIR") PillButton("Mark done & notify", icon = Icons.Rounded.CheckCircle) {
                        setStatus(t, "DONE", mapOf("doneAt" to System.currentTimeMillis())); notifyWhatsApp(ctx, t)
                    }
                    if (t.status == "DONE") {
                        OutlinedPill("Notify on WhatsApp", Icons.Rounded.Notifications) { notifyWhatsApp(ctx, t) }
                        PillButton("Hand over to client", icon = Icons.Rounded.Verified) { confirm = t }
                    }
                }
            }
        }
    }
    val c = confirm
    if (c != null) AlertDialog(onDismissRequest = { confirm = null },
        title = { Text("Check the owner") },
        text = { Text("Is the person in front of you ${c.clientName}, and can they tell you ticket ${c.number}? This can't be undone.") },
        confirmButton = { TextButton({ setStatus(c, "COLLECTED"); confirm = null; say("${c.number} handed over") }) { Text("Yes, hand over") } },
        dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } })
}

@Composable
fun StatCard(label: String, value: Int, modifier: Modifier) = Card(modifier, cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
    Column(Modifier.padding(14.dp)) { Text("$value", style = MaterialTheme.typography.headlineMedium); Text(label, style = MaterialTheme.typography.labelSmall) }
}

@Composable
fun AdminTab(users: List<AppUser>, tickets: List<Ticket>, me: AppUser) {
    var adding by remember { mutableStateOf(false) }
    var qrFor by remember { mutableStateOf<AppUser?>(null) }
    var removing by remember { mutableStateOf<AppUser?>(null) }
    val active = users.filter { it.status != "removed" }
    val applicants = active.filter { it.role == "user" && it.wantsTech }
    val team = active.filter { it.role != "user" }.sortedBy { it.name }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle("Admin", "Manage your team") }
        item {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                StatCard("Technicians", active.count { it.role == "technician" }, Modifier.weight(1f))
                StatCard("Applications", applicants.size, Modifier.weight(1f))
                StatCard("Users", active.count { it.role == "user" }, Modifier.weight(1f))
                StatCard("Ready", tickets.count { it.status == "DONE" }, Modifier.weight(1f))
            }
        }
        item { PillButton("Add technician manually", icon = Icons.Rounded.PersonAdd) { adding = true } }
        if (applicants.isNotEmpty()) item { Text("Technician applications", style = MaterialTheme.typography.titleLarge) }
        items(applicants, key = { "a" + it.uid }) { u ->
            SectionCard(u.name, ) {
                Text(u.phone, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ db.collection("users").document(u.uid).update(mapOf("role" to "technician", "wantsTech" to false)); say("${u.name} is now a technician") }) { Text("Approve") }
                    OutlinedButton({ db.collection("users").document(u.uid).update("wantsTech", false); say("Application declined") }) { Text("Decline") }
                }
            }
        }
        item { Text("Team", style = MaterialTheme.typography.titleLarge) }
        items(team, key = { it.uid }) { u ->
            val open = tickets.count { it.technicianId == u.uid && it.status != "COLLECTED" }
            Card(Modifier.fillMaxWidth().animateItem(), cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
                    Text(u.name, style = MaterialTheme.typography.titleMedium)
                    Text("${u.phone} · ${u.role} · $open open tickets", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        if (u.role != "admin") OutlinedButton({
                            db.collection("users").document(u.uid).update("role", if (u.role == "desk") "technician" else "desk")
                        }) { Text(if (u.role == "desk") "Make technician" else "Make desk") }
                        if (u.role == "technician") OutlinedButton({ qrFor = u }) { Text("Show QR") }
                        if (u.uid != me.uid) OutlinedButton({ removing = u }) { Text("Remove") }
                    }
                }
            }
        }
    }
    if (adding) AddDialog { adding = false }
    val q = qrFor
    if (q != null) AlertDialog(onDismissRequest = { qrFor = null }, title = { Text(q.name) },
        text = { Image(remember(q.uid) { qrBitmap("muisa:${q.uid}") }, "QR code for ${q.name}", Modifier.size(240.dp)) },
        confirmButton = { TextButton({ qrFor = null }) { Text("Close") } })
    val r = removing
    if (r != null) AlertDialog(onDismissRequest = { removing = null }, title = { Text("Remove ${r.name}?") },
        text = { Text("They will stop counting as registered. Their tickets are kept. Open tickets: ${tickets.count { it.technicianId == r.uid && it.status != "COLLECTED" }}.") },
        confirmButton = { TextButton({ db.collection("users").document(r.uid).update("status", "removed"); removing = null; say("${r.name} removed") }) { Text("Remove") } },
        dismissButton = { TextButton({ removing = null }) { Text("Cancel") } })
}

@Composable
fun AddDialog(onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onClose, title = { Text("Add technician") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(name, { name = it }, "Full name"); Field(phone, { phone = it }, "Phone", KeyboardType.Phone) } },
        confirmButton = { TextButton({
            val id = UUID.randomUUID().toString()
            db.collection("users").document(id).set(AppUser(id, name.trim(), phone.trim(), "technician", "approved", true))
            say("${name.trim()} added"); onClose()
        }, enabled = name.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } })
}

// ---------- settings (all roles) ----------
@Composable
fun SettingsTab(u: AppUser) {
    val ctx = LocalContext.current
    var name by remember(u.uid) { mutableStateOf(u.name) }
    var phone by remember(u.uid) { mutableStateOf(u.phone) }
    var confirmOut by remember { mutableStateOf(false) }
    val changed = name.trim() != u.name || phone.trim() != u.phone
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = NavPad)) {
        ScreenTitle("Settings", "${u.role.replaceFirstChar { it.uppercase() }} account")
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp)) {
            SectionCard("Profile") {
                Field(name, { name = it }, "Full name")
                Field(phone, { phone = it }, "Phone / WhatsApp", KeyboardType.Phone)
                PillButton("Save changes", enabled = changed && name.isNotBlank(), icon = Icons.Rounded.Save) {
                    db.collection("users").document(u.uid).update(mapOf("name" to name.trim(), "phone" to phone.trim())); say("Profile saved")
                }
            }
            SectionCard("Appearance") {
                Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("system", "System", Icons.Rounded.SettingsBrightness), Triple("light", "Light", Icons.Rounded.LightMode),
                        Triple("dark", "Dark", Icons.Rounded.DarkMode)).forEach { (k, l, ic) ->
                        FilterChip(themeMode.value == k, { saveTheme(ctx, k) }, { Text(l) }, leadingIcon = { Icon(ic, null, Modifier.size(18.dp)) })
                    }
                }
            }
            if (u.role == "user") SectionCard("Become a technician") {
                if (u.wantsTech) Text("Application sent ✔ An admin will review it soon.")
                else {
                    Text("Can you fix PCs? Apply and an admin will review your request.")
                    PillButton("Apply to be a technician", icon = Icons.Rounded.Build) {
                        db.collection("users").document(u.uid).update("wantsTech", true); say("Application sent")
                    }
                }
            }
            SectionCard("About") { Text("MUISA PC Fix · version 0.2\nMzuzu University ICT Student Association", style = MaterialTheme.typography.bodyMedium) }
            OutlinedPill("Sign out", Icons.AutoMirrored.Rounded.Logout) { confirmOut = true }
        }
    }
    if (confirmOut) AlertDialog(onDismissRequest = { confirmOut = false }, title = { Text("Sign out?") },
        text = { Text("You'll need internet to log back in.") },
        confirmButton = { TextButton({ confirmOut = false; FirebaseAuth.getInstance().signOut() }) { Text("Sign out") } },
        dismissButton = { TextButton({ confirmOut = false }) { Text("Stay signed in") } })
}
