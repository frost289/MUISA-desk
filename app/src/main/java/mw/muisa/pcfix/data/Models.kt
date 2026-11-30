package mw.muisa.pcfix.data

// role: user | technician | desk | admin   status: approved | removed (| pending, legacy)
data class AppUser(val uid: String = "", val name: String = "", val phone: String = "",
                   val role: String = "user", val status: String = "approved",
                   val manual: Boolean = false, val wantsTech: Boolean = false, val email: String = "")

// Public technician list (name only) that every signed-in user can read, so users can scan QR codes even offline
data class Tech(val uid: String = "", val name: String = "", val active: Boolean = true)

data class Ticket(val number: String = "", val technicianId: String = "", val technicianName: String = "",
                  val clientId: String = "", val clientName: String = "", val clientPhone: String = "",
                  val clientEmail: String = "", val device: String = "", val issue: String = "",
                  val status: String = "REGISTERED", val notified: Boolean = false,
                  val createdAt: Long = 0L, val doneAt: Long = 0L)
