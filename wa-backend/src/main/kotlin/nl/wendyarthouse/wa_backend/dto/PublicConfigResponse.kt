package nl.wendyarthouse.wa_backend.dto

/** Instellingen die de frontend mag weten. Nooit geheimen of andere configuratie toevoegen. */
data class PublicConfigResponse(val demoMode: Boolean)
