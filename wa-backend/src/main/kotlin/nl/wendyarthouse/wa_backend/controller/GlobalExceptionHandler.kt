package nl.wendyarthouse.wa_backend.controller

import com.stripe.exception.StripeException
import nl.wendyarthouse.wa_backend.service.InsufficientStockException
import nl.wendyarthouse.wa_backend.service.InvalidOrderException
import nl.wendyarthouse.wa_backend.service.InvalidProductException
import org.springframework.http.converter.HttpMessageNotReadableException
import nl.wendyarthouse.wa_backend.service.OrderStateException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.servlet.resource.NoResourceFoundException

@RestControllerAdvice
class GlobalExceptionHandler {

    private val log = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(e: MethodArgumentNotValidException): ResponseEntity<Map<String, String>> {
        val errors = e.bindingResult.fieldErrors
            .associate { it.field to (it.defaultMessage ?: "Ongeldige waarde") }
        return ResponseEntity.badRequest().body(errors)
    }

    @ExceptionHandler(NoSuchElementException::class)
    fun handleNotFound(e: NoSuchElementException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(mapOf("error" to "Niet gevonden"))

    @ExceptionHandler(NoResourceFoundException::class)
    fun handleNoResource(e: NoResourceFoundException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.NOT_FOUND).body(mapOf("error" to "Niet gevonden"))

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleMethodNotAllowed(e: HttpRequestMethodNotSupportedException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(mapOf("error" to "Methode niet toegestaan"))

    @ExceptionHandler(InvalidProductException::class, HttpMessageNotReadableException::class)
    fun handleBadRequest(e: Exception): ResponseEntity<Map<String, String>> =
        ResponseEntity.badRequest().body(
            mapOf("error" to if (e is InvalidProductException) (e.message ?: "Ongeldig product") else "Ongeldig verzoek"),
        )

    @ExceptionHandler(InvalidOrderException::class)
    fun handleInvalidOrder(e: InvalidOrderException): ResponseEntity<Map<String, String>> =
        ResponseEntity.badRequest().body(mapOf("error" to (e.message ?: "Ongeldige bestelling")))

    @ExceptionHandler(InsufficientStockException::class, OrderStateException::class)
    fun handleConflict(e: RuntimeException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.CONFLICT).body(mapOf("error" to (e.message ?: "Conflict")))

    @ExceptionHandler(StripeException::class)
    fun handleStripe(e: StripeException): ResponseEntity<Map<String, String>> {
        log.error("Stripe API fout", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(mapOf("error" to "Betalingsfout. Probeer het opnieuw."))
    }

    @ExceptionHandler(IllegalStateException::class)
    fun handleIllegalState(e: IllegalStateException): ResponseEntity<Map<String, String>> {
        log.warn("Illegale staat: ${e.message}")
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(mapOf("error" to "Verzoek kon niet worden verwerkt"))
    }

    @ExceptionHandler(Exception::class)
    fun handleGeneral(e: Exception): ResponseEntity<Map<String, String>> {
        log.error("Onverwachte fout", e)
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(mapOf("error" to "Er is een fout opgetreden"))
    }
}
