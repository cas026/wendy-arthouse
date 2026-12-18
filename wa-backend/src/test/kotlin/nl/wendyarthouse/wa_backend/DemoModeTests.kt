package nl.wendyarthouse.wa_backend

import nl.wendyarthouse.wa_backend.support.IntegrationTestBase
import org.junit.jupiter.api.Test
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class DemoModeOffTests : IntegrationTestBase() {
    @Test
    fun `config-endpoint is publiek en meldt standaard geen demomodus`() {
        mockMvc.perform(get("/api/config"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.demoMode").value(false))
    }
}

@TestPropertySource(properties = ["demo.mode=true"])
class DemoModeOnTests : IntegrationTestBase() {
    @Test
    fun `config-endpoint meldt demomodus als die aan staat`() {
        mockMvc.perform(get("/api/config"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.demoMode").value(true))
    }

    @Test
    fun `config-endpoint geeft geen geheimen of andere instellingen prijs`() {
        val body = mockMvc.perform(get("/api/config")).andReturn().response.contentAsString
        kotlin.test.assertEquals("""{"demoMode":true}""", body)
    }
}
