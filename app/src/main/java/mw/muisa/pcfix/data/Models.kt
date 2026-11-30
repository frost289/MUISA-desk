package mw.muisa.pcfix.data

data class AppUser(val uid: String = "", val name: String = "", val phone: String = "",
                   val role: String = "technician", val status: String = "pending",
                   val manual: Boolean = false)

data class Ticket(val number: String = "", val technicianId: String = "", val technicianName: String = "",
                  val clientName: String = "", val clientPhone: String = "", val device: String = "",
                  val issue: String = "", val status: String = "REGISTERED", val notified: Boolean = false,
                  val createdAt: Long = 0L, val doneAt: Long = 0L)
