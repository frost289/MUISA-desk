package mw.muisa.pcfix

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.firestore.SetOptions
import java.util.UUID
import mw.muisa.pcfix.data.Tech
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.*
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import mw.muisa.pcfix.data.AppUser
import mw.muisa.pcfix.data.Ticket

val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

fun parseTicket(d: DocumentSnapshot) = d.toObject(Ticket::class.java)!!.copy(number = d.id)
fun parseTech(d: DocumentSnapshot) = d.toObject(Tech::class.java)!!.copy(uid = d.id)
fun parseUser(d: DocumentSnapshot) = d.toObject(AppUser::class.java)!!.copy(uid = d.id)

// Global UI state: snackbar message, theme choice, unsynced-writes flag
val message = mutableStateOf<String?>(null)
fun say(s: String) { message.value = s }
val themeMode = mutableStateOf("system")
val pendingWrites = mutableStateOf(false)

fun saveTheme(ctx: Context, mode: String) {
    ctx.getSharedPreferences("muisa", Context.MODE_PRIVATE).edit().putString("theme", mode).apply()
    themeMode.value = mode
}

@Composable
fun <T> Live(q: Query, trackSync: Boolean = false, parse: (DocumentSnapshot) -> T): List<T> {
    var items by remember { mutableStateOf(emptyList<T>()) }
    DisposableEffect(q) {
        val r = q.addSnapshotListener(MetadataChanges.INCLUDE) { s, _ ->
            if (s != null) {
                items = s.documents.map(parse)
                if (trackSync) pendingWrites.value = s.metadata.hasPendingWrites()
            }
        }
        onDispose { r.remove() }
    }
    return items
}

fun friendly(e: Exception): String = when (e) {
    is FirebaseNetworkException -> "No internet connection. Connect once to sign in or register."
    is FirebaseAuthUserCollisionException -> "That email is already registered. Try logging in instead."
    is FirebaseAuthWeakPasswordException -> "Choose a stronger password (at least 6 characters)."
    is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException -> "Email or password is incorrect. Please check and try again."
    else -> "Something went wrong. Please try again."
}

fun statusLabel(s: String) = when (s) {
    "REGISTERED" -> "Waiting"; "IN_REPAIR" -> "In repair"; "DONE" -> "Ready"; "COLLECTED" -> "Collected"; else -> s
}

fun setStatus(t: Ticket, status: String, extra: Map<String, Any> = emptyMap()) {
    db.collection("tickets").document(t.number).update(mapOf<String, Any>("status" to status) + extra)
}

// Offline-safe ticket numbers: random 2-letter prefix per install + local counter (no server needed)
fun nextTicketNumber(ctx: Context): String {
    val p = ctx.getSharedPreferences("muisa", Context.MODE_PRIVATE)
    val prefix = p.getString("prefix", null) ?: (1..2).map { ('A'..'Z').random() }.joinToString("")
    val n = p.getInt("n", 0) + 1
    p.edit().putString("prefix", prefix).putInt("n", n).apply()
    return "%s-%03d".format(prefix, n)
}

fun waNumber(phone: String): String {
    val d = phone.filter { it.isDigit() }
    return when { d.startsWith("265") -> d; d.startsWith("0") -> "265" + d.drop(1); else -> "265$d" }
}

fun readyMessage(t: Ticket) = "Hi ${t.clientName}, your ${t.device.ifBlank { "PC" }} (ticket ${t.number}) has been fixed by " +
    "${t.technicianName}. Please collect it and bring your ticket number."

fun notifyWhatsApp(ctx: Context, t: Ticket) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${waNumber(t.clientPhone)}?text=${Uri.encode(readyMessage(t))}")))
    } catch (_: Exception) {}
    db.collection("tickets").document(t.number).update("notified", true)
}

fun emailClient(ctx: Context, t: Ticket) {
    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${t.clientEmail}"))
        .putExtra(Intent.EXTRA_SUBJECT, "Your PC is ready (ticket ${t.number})").putExtra(Intent.EXTRA_TEXT, readyMessage(t))
    try { ctx.startActivity(i) } catch (_: Exception) {}
}

@SuppressLint("MissingPermission")
fun showReadyNotification(ctx: Context, text: String) {
    val nm = NotificationManagerCompat.from(ctx)
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("ready", "PC ready", NotificationManager.IMPORTANCE_HIGH))
    val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val n = NotificationCompat.Builder(ctx, "ready").setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("Your PC is ready").setContentText(text).setContentIntent(pi).setAutoCancel(true).build()
    try { nm.notify(System.currentTimeMillis().toInt(), n) } catch (_: SecurityException) {}
}

fun createTicket(ctx: Context, techId: String, techName: String, clientId: String, clientName: String,
                 phone: String, email: String, device: String, issue: String): Ticket {
    val n = nextTicketNumber(ctx)
    val t = Ticket(number = n, technicianId = techId, technicianName = techName, clientId = clientId, clientName = clientName,
        clientPhone = phone, clientEmail = email, device = device, issue = issue, createdAt = System.currentTimeMillis())
    db.collection("tickets").document(n).set(t)
    return t
}

// ---- team management (keeps the public `technicians` list in step with `users`)
fun setTech(uid: String, name: String, active: Boolean) {
    db.collection("technicians").document(uid).set(mapOf("name" to name, "active" to active), SetOptions.merge())
}
fun approveTech(u: AppUser) {
    val b = db.batch()
    b.update(db.collection("users").document(u.uid), mapOf("role" to "technician", "wantsTech" to false))
    b.set(db.collection("technicians").document(u.uid), mapOf("name" to u.name, "active" to true), SetOptions.merge())
    b.commit()
}
fun toggleRole(u: AppUser) {
    val toDesk = u.role == "technician"
    val b = db.batch()
    b.update(db.collection("users").document(u.uid), "role", if (toDesk) "desk" else "technician")
    b.set(db.collection("technicians").document(u.uid), mapOf("name" to u.name, "active" to !toDesk), SetOptions.merge())
    b.commit()
}
fun removeUser(u: AppUser) {
    val b = db.batch()
    b.update(db.collection("users").document(u.uid), "status", "removed")
    b.set(db.collection("technicians").document(u.uid), mapOf("name" to u.name, "active" to false), SetOptions.merge())
    b.commit()
}
fun addTechnician(name: String, phone: String, email: String) {
    val id = UUID.randomUUID().toString()
    val b = db.batch()
    b.set(db.collection("users").document(id), AppUser(id, name, phone, "technician", "approved", true, email = email))
    b.set(db.collection("technicians").document(id), mapOf("name" to name, "active" to true))
    b.commit()
}

fun qrBitmap(text: String): ImageBitmap {
    val size = 512
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) for (y in 0 until size)
        bmp.setPixel(x, y, if (m.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    return bmp.asImageBitmap()
}

fun scanQr(ctx: Context, onResult: (String) -> Unit) {
    val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    GmsBarcodeScanning.getClient(ctx, opts).startScan().addOnSuccessListener { onResult(it.rawValue ?: "") }
}
