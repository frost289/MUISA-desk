package mw.muisa.pcfix.data

enum class Role { ADMIN, DESK, TECHNICIAN }
enum class TicketStatus { REGISTERED, IN_REPAIR, DONE, COLLECTED }

data class AppUser(val uid: String = "", val name: String = "", val phone: String = "",
                   val role: String = "technician", val status: String = "pending")

data class Ticket(val number: String = "", val technicianId: String = "", val clientName: String = "",
                  val clientPhone: String = "", val device: String = "", val issue: String = "",
                  val status: String = TicketStatus.REGISTERED.name, val notified: Boolean = false)
