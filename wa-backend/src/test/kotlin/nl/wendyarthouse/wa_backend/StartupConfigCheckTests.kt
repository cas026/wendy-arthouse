package nl.wendyarthouse.wa_backend

import nl.wendyarthouse.wa_backend.config.StartupConfigCheck
import nl.wendyarthouse.wa_backend.config.StartupConfigGuard
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StartupConfigCheckTests {

    private val strongJwtSecret = Base64.getEncoder().encodeToString(ByteArray(64) { (it * 7 + 3).toByte() })

    private fun valid() = StartupConfigCheck(
        adminUsername = "admin",
        adminPassword = "Sterk-wachtwoord-123",
        jwtSecret = strongJwtSecret,
        stripeSecretKey = "sk_test_51Habc123def456",
        stripeWebhookSecret = "whsec_abc123def456",
        stripePaymentMethodConfiguration = "pmc_1Habc123def456",
        datasourcePassword = "x9f8s7d6f5g4",
        contactToEmail = "info@example.com",
        demoMode = false,
    )

    private fun problemsMention(check: StartupConfigCheck, name: String) =
        check.problems().any { it.contains(name) }

    // ─── Geldige configuratie ───────────────────────────────────────────────

    @Test
    fun `een geldige configuratie geeft geen problemen`() {
        assertEquals(emptyList(), valid().problems())
    }

    // ─── ADMIN_PASSWORD ─────────────────────────────────────────────────────

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "   ", "kort", "elf-tekens1", // leeg of korter dan 12 tekens
            "jouw_veilige_wachtwoord", "JOUW_ADMIN_WACHTWOORD", // voorbeeldwaarden uit .env.example en application.properties.example
            "verander_mij_nu_echt", "changeme-changeme", "dit-is-een-voorbeeld-1", "PLACEHOLDER-wachtwoord",
        ],
    )
    fun `leeg, kort of voorbeeld-wachtwoord voor admin wordt geweigerd`(password: String) {
        assertTrue(problemsMention(valid().copy(adminPassword = password), "ADMIN_PASSWORD"), "'$password' had geweigerd moeten worden")
    }

    @Test
    fun `een wachtwoord van precies 12 tekens is genoeg`() {
        assertEquals(emptyList(), valid().copy(adminPassword = "Kz8!mQ2#vL9x").problems())
    }

    @Test
    fun `een lege admin-gebruikersnaam wordt geweigerd`() {
        assertTrue(problemsMention(valid().copy(adminUsername = " "), "ADMIN_USERNAME"))
    }

    // ─── JWT_SECRET ─────────────────────────────────────────────────────────

    @ParameterizedTest
    @ValueSource(strings = ["", "jouw_base64_jwt_secret_van_64_bytes", "JOUW_BASE64_JWT_SECRET_VAN_64_BYTES", "%%%geen-base64%%%", "dGVrb3J0"])
    fun `ontbrekend, voorbeeld of te kort JWT-geheim wordt geweigerd`(secret: String) {
        assertTrue(problemsMention(valid().copy(jwtSecret = secret), "JWT_SECRET"), "'$secret' had geweigerd moeten worden")
    }

    // ─── Stripe ─────────────────────────────────────────────────────────────

    @ParameterizedTest
    @ValueSource(strings = ["", "sk_live_...", "sk_test_...", "geen-sleutel", "pk_test_51Habc123def456"])
    fun `ontbrekende of ongeldige Stripe secret key wordt geweigerd`(key: String) {
        assertTrue(problemsMention(valid().copy(stripeSecretKey = key), "STRIPE_SECRET_KEY"), "'$key' had geweigerd moeten worden")
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "whsec_...", "abc123", "whsec_JOUW_WEBHOOK_SIGNING_SECRET"])
    fun `ontbrekend of voorbeeld webhook-geheim wordt geweigerd`(secret: String) {
        assertTrue(problemsMention(valid().copy(stripeWebhookSecret = secret), "STRIPE_WEBHOOK_SECRET"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "pmc_...", "xyz", "pmc_JOUW_PAYMENT_METHOD_CONFIGURATION_ID"])
    fun `ontbrekende of voorbeeld payment method configuration wordt geweigerd`(id: String) {
        assertTrue(problemsMention(valid().copy(stripePaymentMethodConfiguration = id), "STRIPE_PAYMENT_METHOD_CONFIGURATION"))
    }

    // ─── Database en overig ─────────────────────────────────────────────────

    @Test
    fun `voorbeeld database-wachtwoord wordt geweigerd, een leeg wachtwoord (lokale ontwikkeling) niet`() {
        assertTrue(problemsMention(valid().copy(datasourcePassword = "verander_mij"), "DB_PASSWORD"))
        assertEquals(emptyList(), valid().copy(datasourcePassword = "").problems())
    }

    @Test
    fun `een leeg contactadres wordt geweigerd`() {
        assertTrue(problemsMention(valid().copy(contactToEmail = ""), "CONTACT_TO_EMAIL"))
    }

    // ─── Demomodus ──────────────────────────────────────────────────────────

    @ParameterizedTest
    @ValueSource(strings = ["sk_live_51Habc123def456", "rk_live_51Habc123def456", "sk_prod_abc123"])
    fun `demomodus weigert een live Stripe-sleutel`(key: String) {
        assertTrue(problemsMention(valid().copy(demoMode = true, stripeSecretKey = key), "DEMO_MODE"), "'$key' had geweigerd moeten worden")
    }

    @ParameterizedTest
    @ValueSource(strings = ["sk_test_51Habc123def456", "rk_test_51Habc123def456"])
    fun `demomodus accepteert testsleutels`(key: String) {
        assertEquals(emptyList(), valid().copy(demoMode = true, stripeSecretKey = key).problems())
    }

    @Test
    fun `zonder demomodus is een live sleutel toegestaan (echte livegang)`() {
        assertEquals(emptyList(), valid().copy(demoMode = false, stripeSecretKey = "sk_live_51Habc123def456").problems())
    }

    // ─── Geheimen komen nooit in de melding ─────────────────────────────────

    @Test
    fun `meldingen bevatten nooit de waarde van een geheim`() {
        val check = valid().copy(
            adminPassword = "kortgeheim",
            jwtSecret = "GEHEIMJWTWAARDE",
            stripeSecretKey = "sk_live_SUPERGEHEIMEWAARDE",
            stripeWebhookSecret = "GEHEIMWEBHOOK",
            demoMode = true,
        )
        val text = check.problems().joinToString("\n")
        assertTrue(text.isNotBlank())
        for (secret in listOf("kortgeheim", "GEHEIMJWTWAARDE", "SUPERGEHEIMEWAARDE", "GEHEIMWEBHOOK")) {
            assertFalse(text.contains(secret), "'$secret' staat in de melding")
        }
    }

    // ─── Koppeling met Spring: de applicatie start niet ─────────────────────

    private val runner = ApplicationContextRunner()
        .withUserConfiguration(StartupConfigGuard::class.java)
        .withPropertyValues(
            "admin.username=admin",
            "admin.password=Sterk-wachtwoord-123",
            "jwt.secret=$strongJwtSecret",
            "stripe.secret.key=sk_test_51Habc123def456",
            "stripe.webhook.secret=whsec_abc123def456",
            "stripe.payment-method-configuration=pmc_1Habc123def456",
            "contact.to-email=info@example.com",
        )

    @Test
    fun `de applicatie start met een geldige configuratie`() {
        runner.run { context -> assertNull(context.startupFailure) }
    }

    @Test
    fun `de applicatie start niet bij een leeg ADMIN_PASSWORD`() {
        runner.withPropertyValues("admin.password=").run { context ->
            val failure = assertNotNull(context.startupFailure)
            assertTrue(generateSequence<Throwable>(failure) { it.cause }.any { it.message?.contains("ADMIN_PASSWORD") == true })
        }
    }

    @Test
    fun `de applicatie start niet met een voorbeeldwachtwoord`() {
        runner.withPropertyValues("admin.password=jouw_veilige_wachtwoord").run { context ->
            assertNotNull(context.startupFailure)
        }
    }

    @Test
    fun `de applicatie start niet zonder verplichte variabele`() {
        ApplicationContextRunner().withUserConfiguration(StartupConfigGuard::class.java).run { context ->
            assertNotNull(context.startupFailure)
        }
    }

    @Test
    fun `de applicatie start niet in demomodus met een live Stripe-sleutel`() {
        runner.withPropertyValues("demo.mode=true", "stripe.secret.key=sk_live_51Habc123def456").run { context ->
            val failure = assertNotNull(context.startupFailure)
            assertTrue(generateSequence<Throwable>(failure) { it.cause }.any { it.message?.contains("DEMO_MODE") == true })
        }
    }
}
