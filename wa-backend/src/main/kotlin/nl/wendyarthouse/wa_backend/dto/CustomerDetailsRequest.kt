package nl.wendyarthouse.wa_backend.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class CustomerDetailsRequest(
    @field:NotBlank(message = "Naam is verplicht")
    @field:Size(max = 100, message = "Naam is te lang")
    val customerName: String,

    @field:NotBlank(message = "E-mail is verplicht")
    @field:Email(message = "Ongeldig e-mailadres")
    @field:Size(max = 254, message = "E-mailadres is te lang")
    val customerEmail: String,

    @field:NotBlank(message = "Adres is verplicht")
    @field:Size(max = 500, message = "Adres is te lang")
    val shippingAddress: String,
)
