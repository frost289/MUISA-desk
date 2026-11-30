package mw.muisa.pcfix

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import mw.muisa.pcfix.data.AppUser
import mw.muisa.pcfix.data.Ticket
import java.util.UUID

private val pill = RoundedCornerShape(50)
private val cardShape = RoundedCornerShape(28.dp)

@Composable
fun Field(v: String, on: (String) -> Unit, label: String, kb: KeyboardType = KeyboardType.Text, pw: Boolean = false) =
    OutlinedTextField(v, on, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        shape = RoundedCornerShape(20.dp), keyboardOptions = KeyboardOptions(keyboardType = kb),
        visualTransformation = if (pw) PasswordVisualTransformation() else VisualTransformation.None)

@Composable
fun PillButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().height(52.dp), enabled = enabled, shape = pill) { Text(text) }

@Composable
fun Message(text: String, signOut: Boolean = true) = Column(
    Modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally) {
    Text(text, style = MaterialTheme.typography.titleMedium)
    if (signOut) TextButton({ FirebaseAuth.getInstance().signOut() }) { Text("Sign out") }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    if (FirebaseApp.getApps(ctx).isEmpty()) Message("Firebase is not configured in this build.", false) else Root()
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
    if (id == null) AuthScreen() else Gate(id)
}

@Composable
fun Gate(uid: String) {
    var me by remember(uid) { mutableStateOf<AppUser?>(null) }
    DisposableEffect(uid) {
        val r = db.collection("users").document(uid).addSnapshotListener { s, _ ->
            me = if (s != null && s.exists()) parseUser(s) else null
        }
        onDispose { r.remove() }
    }
    val u = me
    when {
        u == null -> Message("Loading your profile… (first login needs internet)")
        u.status == "pending" -> Message("Thanks ${u.name}! Your registration is waiting for admin approval.")
        u.status == "removed" -> Message("This account is no longer active. Speak to a MUISA admin.")
        u.role == "technician" -> TechHome(u)
        else -> StaffHome(u)
    }
}

@Composable
fun AuthScreen() {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val auth = FirebaseAuth.getInstance()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        Image(androidx.compose.ui.res.painterResource(R.drawable.muisa_logo), "MUISA", Modifier.size(110.dp).align(Alignment.CenterHorizontally))
        Text(if (register) "Technician registration" else "Welcome back", style = MaterialTheme.typography.headlineMedium)
        if (register) { Field(name, { name = it }, "Full name"); Field(phone, { phone = it }, "Phone number", KeyboardType.Phone) }
        Field(email, { email = it }, "Email", KeyboardType.Email)
        Field(pw, { pw = it }, "Password (6+ characters)", KeyboardType.Password, true)
        if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error)
        PillButton(if (register) "Register" else "Log in", enabled = !busy && email.isNotBlank() && pw.length >= 6 &&
            (!register || (name.isNotBlank() && phone.isNotBlank()))) {
            busy = true; err = ""
            if (register) {
                auth.createUserWithEmailAndPassword(email.trim(), pw).addOnSuccessListener { r ->
                    val id = r.user!!.uid
                    db.collection("users").document(id).set(AppUser(id, name.trim(), phone.trim(), "technician", "pending"))
                    busy = false
                }.addOnFailureListener { err = it.message ?: "Failed"; busy = false }
            } else {
                auth.signInWithEmailAndPassword(email.trim(), pw).addOnSuccessListener { busy = false }
                    .addOnFailureListener { err = it.message ?: "Failed"; busy = false }
            }
        }
        TextButton({ register = !register; err = "" }, Modifier.align(Alignment.CenterHorizontally)) {
            Text(if (register) "Already registered? Log in" else "New technician? Register")
        }
        Text("Registering and the first login need internet. After that the app works offline.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun TicketCard(t: Ticket, actions: @Composable ColumnScope.() -> Unit = {}) {
    Card(Modifier.fillMaxWidth(), cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(t.number, style = MaterialTheme.typography.titleMedium)
                Text(statusLabel(t.status), color = MaterialTheme.colorScheme.primary)
            }
            Text("${t.clientName} · ${t.clientPhone}")
            Text("${t.device}${if (t.issue.isNotBlank()) " — " + t.issue else ""}")
            Text("Technician: ${t.technicianName}", style = MaterialTheme.typography.bodySmall)
            actions()
        }
    }
}

@Composable
fun Header(u: AppUser) = Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
    Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text("Hi, ${u.name} (${u.role})", style = MaterialTheme.typography.titleMedium)
    TextButton({ FirebaseAuth.getInstance().signOut() }) { Text("Sign out") }
}

@Composable
fun Tabs(labels: List<String>, tab: Int, onTab: (Int) -> Unit, body: @Composable () -> Unit) = Scaffold(
    contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
    containerColor = MaterialTheme.colorScheme.background,
    bottomBar = {
        NavigationBar(windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)) {
            labels.forEachIndexed { i, l -> NavigationBarItem(tab == i, { onTab(i) }, {}, label = { Text(l) }) }
        }
    }) { pad -> Box(Modifier.padding(pad).fillMaxSize()) { body() } }

@Composable
fun TechHome(u: AppUser) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    val q = remember(u.uid) { db.collection("tickets").whereEqualTo("technicianId", u.uid) }
    val tickets = Live(q, ::parseTicket).sortedByDescending { it.createdAt }
    Tabs(listOf("My tickets", "My QR"), tab, { tab = it }) {
        Column(Modifier.fillMaxSize()) {
            Header(u)
            if (tab == 0) {
                if (tickets.isEmpty()) Message("No tickets yet. Show your QR to the desk to get clients.", false)
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(tickets, key = { it.number }) { t ->
                        TicketCard(t) {
                            when (t.status) {
                                "REGISTERED" -> PillButton("Start repair") { setStatus(t, "IN_REPAIR") }
                                "IN_REPAIR" -> PillButton("Done — notify on WhatsApp") {
                                    setStatus(t, "DONE", mapOf("doneAt" to System.currentTimeMillis())); notifyWhatsApp(ctx, t)
                                }
                                "DONE" -> PillButton(if (t.notified) "Notify again on WhatsApp" else "Notify on WhatsApp") { notifyWhatsApp(ctx, t) }
                            }
                        }
                    }
                }
            } else QrView(u)
        }
    }
}

@Composable
fun QrView(u: AppUser) = Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally) {
    Image(remember(u.uid) { qrBitmap("muisa:${u.uid}") }, "QR code", Modifier.size(260.dp))
    Text(u.name, style = MaterialTheme.typography.headlineSmall)
    Text("Show this QR to the desk when you take a PC.")
}

@Composable
fun StaffHome(u: AppUser) {
    var tab by remember { mutableStateOf(0) }
    val admin = u.role == "admin"
    val users = Live(remember { db.collection("users") }, ::parseUser)
    val tickets = Live(remember { db.collection("tickets") }, ::parseTicket).sortedByDescending { it.createdAt }
    Tabs(if (admin) listOf("Intake", "Tickets", "Admin") else listOf("Intake", "Tickets"), tab, { tab = it }) {
        Column(Modifier.fillMaxSize()) {
            Header(u)
            when (tab) { 0 -> IntakeTab(users); 1 -> TicketsTab(tickets); else -> AdminTab(users, tickets, u) }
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Text("New ticket", style = MaterialTheme.typography.headlineSmall)
        PillButton(if (tech == null) "Scan technician QR" else "Scan a different technician") {
            scanQr(ctx) { raw ->
                val t = usersNow.firstOrNull { it.uid == raw.removePrefix("muisa:") && it.role == "technician" && it.status == "approved" }
                tech = t; err = if (t == null) "Not a registered technician" else ""
            }
        }
        if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error)
        val t0 = tech
        if (t0 != null) {
            Text("✔ Registered technician: ${t0.name}", color = MaterialTheme.colorScheme.primary)
            Field(name, { name = it }, "Client name")
            Field(phone, { phone = it }, "Client WhatsApp number", KeyboardType.Phone)
            Field(device, { device = it }, "Device (e.g. HP laptop)")
            Field(issue, { issue = it }, "Issue")
            PillButton("Create ticket", enabled = name.isNotBlank() && phone.isNotBlank() && device.isNotBlank()) {
                val n = nextTicketNumber(ctx)
                val t = Ticket(number = n, technicianId = t0.uid, technicianName = t0.name, clientName = name.trim(),
                    clientPhone = phone.trim(), device = device.trim(), issue = issue.trim(), createdAt = System.currentTimeMillis())
                db.collection("tickets").document(n).set(t)
                last = t; tech = null; name = ""; phone = ""; device = ""; issue = ""
            }
        }
        val l = last
        if (l != null) Card(Modifier.fillMaxWidth(), cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(6.dp)) {
                Text("Ticket ${l.number}", style = MaterialTheme.typography.headlineMedium)
                Text("${l.clientName} → ${l.technicianName}")
                Text("Give this number to the client. They need it to collect the PC.")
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
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            filters.forEach { (l, s) -> FilterChip(f == s, { f = s }, { Text(l) }) }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(tickets.filter { f.isEmpty() || it.status == f }, key = { it.number }) { t ->
                TicketCard(t) {
                    if (t.status == "REGISTERED" || t.status == "IN_REPAIR") PillButton("Mark done & notify") {
                        setStatus(t, "DONE", mapOf("doneAt" to System.currentTimeMillis())); notifyWhatsApp(ctx, t)
                    }
                    if (t.status == "DONE") {
                        OutlinedButton({ notifyWhatsApp(ctx, t) }, Modifier.fillMaxWidth(), shape = pill) { Text("Notify on WhatsApp") }
                        PillButton("Hand over (collected)") { confirm = t }
                    }
                }
            }
        }
    }
    val c = confirm
    if (c != null) AlertDialog(onDismissRequest = { confirm = null },
        title = { Text("Verify owner") },
        text = { Text("Is the person in front of you ${c.clientName}, showing ticket ${c.number}?") },
        confirmButton = { TextButton({ setStatus(c, "COLLECTED"); confirm = null }) { Text("Yes, hand over") } },
        dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } })
}

@Composable
fun StatCard(label: String, value: Int, modifier: Modifier) = Card(modifier, cardShape,
    CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
    Column(Modifier.padding(14.dp)) { Text("$value", style = MaterialTheme.typography.headlineMedium); Text(label, style = MaterialTheme.typography.bodySmall) }
}

@Composable
fun AdminTab(users: List<AppUser>, tickets: List<Ticket>, me: AppUser) {
    var adding by remember { mutableStateOf(false) }
    var qrFor by remember { mutableStateOf<AppUser?>(null) }
    var removing by remember { mutableStateOf<AppUser?>(null) }
    val active = users.filter { it.status != "removed" }
    val techs = active.filter { it.role == "technician" && it.status == "approved" }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                StatCard("Technicians", techs.size, Modifier.weight(1f))
                StatCard("Pending", active.count { it.status == "pending" }, Modifier.weight(1f))
                StatCard("Ready", tickets.count { it.status == "DONE" }, Modifier.weight(1f))
                StatCard("Total", tickets.size, Modifier.weight(1f))
            }
        }
        item { PillButton("Add technician manually") { adding = true } }
        items(active.sortedBy { it.name }, key = { it.uid }) { u ->
            val open = tickets.count { it.technicianId == u.uid && it.status != "COLLECTED" }
            Card(Modifier.fillMaxWidth(), cardShape, CardDefaults.cardColors(MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
                    Text(u.name, style = MaterialTheme.typography.titleMedium)
                    Text("${u.phone} · ${u.role} · ${u.status} · $open open tickets", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        if (u.status == "pending") Button({ db.collection("users").document(u.uid).update("status", "approved") }) { Text("Approve") }
                        if (u.status == "approved" && u.role != "admin") OutlinedButton({
                            db.collection("users").document(u.uid).update("role", if (u.role == "desk") "technician" else "desk")
                        }) { Text(if (u.role == "desk") "Make technician" else "Make desk") }
                        if (u.role == "technician") OutlinedButton({ qrFor = u }) { Text("QR") }
                        if (u.uid != me.uid) OutlinedButton({ removing = u }) { Text("Remove") }
                    }
                }
            }
        }
    }
    if (adding) AddDialog { adding = false }
    val q = qrFor
    if (q != null) AlertDialog(onDismissRequest = { qrFor = null }, title = { Text(q.name) },
        text = { Image(remember(q.uid) { qrBitmap("muisa:${q.uid}") }, "QR", Modifier.size(240.dp)) },
        confirmButton = { TextButton({ qrFor = null }) { Text("Close") } })
    val r = removing
    if (r != null) AlertDialog(onDismissRequest = { removing = null }, title = { Text("Remove ${r.name}?") },
        text = { Text("They will no longer count as registered. Their tickets are kept. Open tickets: " +
            "${tickets.count { it.technicianId == r.uid && it.status != "COLLECTED" }}.") },
        confirmButton = { TextButton({ db.collection("users").document(r.uid).update("status", "removed"); removing = null }) { Text("Remove") } },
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
            onClose()
        }, enabled = name.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } })
}
