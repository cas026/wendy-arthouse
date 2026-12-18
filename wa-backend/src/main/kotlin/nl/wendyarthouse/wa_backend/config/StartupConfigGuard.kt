package nl.wendyarthouse.wa_backend.config

import jakarta.annotation.PostConstruct
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.util.Base64

/**
 * De configuratie die de applicatie nodig heeft om veilig te starten. [problems] geeft per probleem
 * een melding met de naam van de variabele, nooit met de waarde (geheimen horen niet in logs).
 */
data class StartupConfigCheck(
    val adminUsername: String,
    val adminPassword: String,
    val jwtSecret: String,
    val stripeSecretKey: String,
    val stripeWebhookSecret: String,
    val stripePaymentMethodConfiguration: String,
    val datasourcePassword: String,
    val contactToEmail: String,
    val demoMode: Boolean,
) {
    fun problems(): List<String> {
        val problems = mutableListOf<String>()

        if (adminUsername.isBlank()) problems += "ADMIN_USERNAME (admin.username) ontbreekt"

        when {
            adminPassword.isBlank() -> problems += "ADMIN_PASSWORD (admin.password) is leeg"
            isPlaceholder(adminPassword) ->
                problems += "ADMIN_PASSWORD (admin.password) is een voorbeeldwaarde; kies een eigen wachtwoord"
            adminPassword.length < MIN_ADMIN_PASSWORD_LENGTH ->
                problems += "ADMIN_PASSWORD (admin.password) is korter dan $MIN_ADMIN_PASSWORD_LENGTH tekens"
        }

        val jwtBytes = runCatching { Base64.getDecoder().decode(jwtSecret.trim()) }.getOrNull()
        when {
            jwtSecret.isBlank() -> problems += "JWT_SECRET (jwt.secret) ontbreekt"
            isPlaceholder(jwtSecret) -> problems += "JWT_SECRET (jwt.secret) is een voorbeeldwaarde"
            jwtBytes == null -> problems += "JWT_SECRET (jwt.secret) is geen geldige base64-tekst"
            jwtBytes.size < MIN_JWT_SECRET_BYTES ->
                problems += "JWT_SECRET (jwt.secret) is korter dan $MIN_JWT_SECRET_BYTES bytes; maak er een met: openssl rand -base64 64"
        }

        val keyLooksValid = STRIPE_SECRET_KEY.matches(stripeSecretKey)
        when {
            stripeSecretKey.isBlank() -> problems += "STRIPE_SECRET_KEY (stripe.secret.key) ontbreekt"
            isPlaceholder(stripeSecretKey) || !keyLooksValid ->
                problems += "STRIPE_SECRET_KEY (stripe.secret.key) is geen geldige Stripe secret key (sk_test_… of sk_live_…)"
        }
        if (demoMode && stripeSecretKey.isNotBlank() && !stripeSecretKey.startsWith("sk_test_") && !stripeSecretKey.startsWith("rk_test_")) {
            problems += "DEMO_MODE staat aan, maar STRIPE_SECRET_KEY is geen testsleutel (sk_test_…): in de demo kan niets echt worden afgerekend"
        }

        when {
            stripeWebhookSecret.isBlank() -> problems += "STRIPE_WEBHOOK_SECRET (stripe.webhook.secret) ontbreekt"
            isPlaceholder(stripeWebhookSecret) || !stripeWebhookSecret.startsWith("whsec_") ->
                problems += "STRIPE_WEBHOOK_SECRET (stripe.webhook.secret) is geen geldig webhook-geheim (whsec_…)"
        }

        when {
            stripePaymentMethodConfiguration.isBlank() ->
                problems += "STRIPE_PAYMENT_METHOD_CONFIGURATION (stripe.payment-method-configuration) ontbreekt"
            isPlaceholder(stripePaymentMethodConfiguration) || !stripePaymentMethodConfiguration.startsWith("pmc_") ->
                problems += "STRIPE_PAYMENT_METHOD_CONFIGURATION (stripe.payment-method-configuration) is geen geldige pmc_…-id"
        }

        // Een leeg wachtwoord blijft toegestaan voor een lokale database; in Docker vangt Compose dat al af.
        if (datasourcePassword.isNotEmpty() && isPlaceholder(datasourcePassword)) {
            problems += "DB_PASSWORD (spring.datasource.password) is een voorbeeldwaarde"
        }

        if (contactToEmail.isBlank()) problems += "CONTACT_TO_EMAIL (contact.to-email) ontbreekt"

        return problems
    }

    private fun isPlaceholder(value: String): Boolean {
        val lower = value.lowercase()
        return PLACEHOLDER_MARKERS.any { lower.contains(it) }
    }

    companion object {
        const val MIN_ADMIN_PASSWORD_LENGTH = 12
        const val MIN_JWT_SECRET_BYTES = 32

        private val STRIPE_SECRET_KEY = Regex("^(sk|rk)_(test|live)_\\S+$")

        /** Stukken tekst uit .env.example en application.properties.example die nooit een echte waarde zijn. */
        private val PLACEHOLDER_MARKERS = listOf("jouw", "verander", "changeme", "voorbeeld", "example", "placeholder", "...")
    }
}

/**
 * Weigert te starten bij een onveilige of onvolledige configuratie, zodat de fout bij het opstarten
 * zichtbaar is en niet pas als een admin zonder wachtwoord of een stille mislukking in productie.
 */
@Component
class StartupConfigGuard(
    @Value("\${admin.username}") private val adminUsername: String,
    @Value("\${admin.password}") private val adminPassword: String,
    @Value("\${jwt.secret}") private val jwtSecret: String,
    @Value("\${stripe.secret.key}") private val stripeSecretKey: String,
    @Value("\${stripe.webhook.secret}") private val stripeWebhookSecret: String,
    @Value("\${stripe.payment-method-configuration}") private val stripePaymentMethodConfiguration: String,
    @Value("\${spring.datasource.password:}") private val datasourcePassword: String,
    @Value("\${contact.to-email}") private val contactToEmail: String,
    @Value("\${demo.mode:false}") private val demoMode: Boolean,
) {
    @PostConstruct
    fun verify() {
        val problems = StartupConfigCheck(
            adminUsername = adminUsername,
            adminPassword = adminPassword,
            jwtSecret = jwtSecret,
            stripeSecretKey = stripeSecretKey,
            stripeWebhookSecret = stripeWebhookSecret,
            stripePaymentMethodConfiguration = stripePaymentMethodConfiguration,
            datasourcePassword = datasourcePassword,
            contactToEmail = contactToEmail,
            demoMode = demoMode,
        ).problems()

        if (problems.isNotEmpty()) {
            throw IllegalStateException(
                "De applicatie start niet vanwege een ongeldige configuratie. Controleer je .env:\n" +
                    problems.joinToString("\n") { " - $it" },
            )
        }
    }
}
