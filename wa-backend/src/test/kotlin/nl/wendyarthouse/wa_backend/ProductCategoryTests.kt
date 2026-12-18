package nl.wendyarthouse.wa_backend

import nl.wendyarthouse.wa_backend.model.Product
import nl.wendyarthouse.wa_backend.service.ProductCategoryMigration
import nl.wendyarthouse.wa_backend.support.IntegrationTestBase
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.math.BigDecimal
import kotlin.test.assertEquals

class ProductCategoryTests : IntegrationTestBase() {

    @Autowired lateinit var migration: ProductCategoryMigration

    private fun productJson(category: String?) =
        """{"name":"Test","price":10.00,"stock":3${if (category != null) ""","category":"$category"""" else ""}}"""

    private fun admin() = user("admin").roles("ADMIN")

    private fun saved(category: String?, name: String = "P") =
        productRepository.save(Product(name = name, price = BigDecimal("10.00"), stock = 1, category = category))

    // ─── Categorieën-endpoint ───────────────────────────────────────────────

    @Test
    fun `categorieen-endpoint geeft twee groepen met subcategorieen`() {
        mockMvc.perform(get("/api/products/categories"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].name").value("Keramiek"))
            .andExpect(jsonPath("$[0].categories[0]").value("Schaaltjes"))
            .andExpect(jsonPath("$[0].categories[1]").value("Bekers"))
            .andExpect(jsonPath("$[0].categories[2]").value("Kommen"))
            .andExpect(jsonPath("$[0].categories[3]").value("Borden"))
            .andExpect(jsonPath("$[1].name").value("Handgemaakte beelden"))
            .andExpect(jsonPath("$[1].categories[0]").value("Handgemaakte beelden"))
    }

    // ─── Validatie in de backend ────────────────────────────────────────────

    @Test
    fun `geldige categorie wordt geaccepteerd bij aanmaken`() {
        for (category in listOf("Schaaltjes", "Bekers", "Kommen", "Borden", "Handgemaakte beelden")) {
            mockMvc.perform(post("/api/admin/products").with(admin()).contentType(MediaType.APPLICATION_JSON).content(productJson(category)))
                .andExpect(status().isCreated)
        }
        assertEquals(5, productRepository.count())
    }

    @Test
    fun `onbekende categorie wordt geweigerd met 400`() {
        mockMvc.perform(post("/api/admin/products").with(admin()).contentType(MediaType.APPLICATION_JSON).content(productJson("Schalen")))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.category").exists())
        assertEquals(0, productRepository.count())
    }

    @Test
    fun `categorie moet exact overeenkomen (geen andere hoofdletters)`() {
        mockMvc.perform(post("/api/admin/products").with(admin()).contentType(MediaType.APPLICATION_JSON).content(productJson("bekers")))
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `ontbrekende of lege categorie wordt geweigerd`() {
        for (body in listOf(productJson(null), productJson(""), productJson("   "))) {
            mockMvc.perform(post("/api/admin/products").with(admin()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest)
        }
        assertEquals(0, productRepository.count())
    }

    @Test
    fun `ongeldige categorie bij wijzigen laat het product ongemoeid`() {
        val product = saved("Bekers")

        mockMvc.perform(put("/api/admin/products/${product.id}").with(admin()).contentType(MediaType.APPLICATION_JSON).content(productJson("Onzin")))
            .andExpect(status().isBadRequest)

        assertEquals("Bekers", productRepository.findById(product.id).get().category)
    }

    @Test
    fun `categorie wijzigen naar een geldige waarde werkt`() {
        val product = saved("Bekers")

        mockMvc.perform(put("/api/admin/products/${product.id}").with(admin()).contentType(MediaType.APPLICATION_JSON).content(productJson("Borden")))
            .andExpect(status().isOk)

        assertEquals("Borden", productRepository.findById(product.id).get().category)
    }

    @Test
    fun `admin-endpoint blijft afgeschermd zonder login`() {
        mockMvc.perform(post("/api/admin/products").contentType(MediaType.APPLICATION_JSON).content(productJson("Bekers")))
            .andExpect(status().is4xxClientError)
        assertEquals(0, productRepository.count())
    }

    // ─── Filteren op groep ──────────────────────────────────────────────────

    @Test
    fun `filteren op groep Keramiek geeft alleen keramiek`() {
        saved("Schaaltjes", "A"); saved("Bekers", "B"); saved("Kommen", "C"); saved("Borden", "D")
        saved("Handgemaakte beelden", "Beeld")

        mockMvc.perform(get("/api/products").param("group", "Keramiek"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(4))
    }

    @Test
    fun `filteren op groep Handgemaakte beelden geeft alleen beelden`() {
        saved("Bekers", "B"); saved("Handgemaakte beelden", "Beeld")

        mockMvc.perform(get("/api/products").param("group", "Handgemaakte beelden"))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("Beeld"))
    }

    @Test
    fun `onbekende groep geeft 400`() {
        mockMvc.perform(get("/api/products").param("group", "Meubels")).andExpect(status().isBadRequest)
    }

    @Test
    fun `filteren op een subcategorie blijft werken`() {
        saved("Bekers", "B"); saved("Borden", "D")

        mockMvc.perform(get("/api/products").param("category", "Bekers"))
            .andExpect(jsonPath("$.length()").value(1))
    }

    // ─── Migratie van bestaande producten ───────────────────────────────────

    @Test
    fun `migratie herstelt scheefgeschreven, synoniemen, lege en onbekende categorieen`() {
        val netjes = saved("Borden", "netjes")
        val spaties = saved("  bekers ", "spaties")
        val hoofdletters = saved("SCHAALTJES", "hoofdletters")
        val synoniem = saved("Schalen", "synoniem")
        val beeld = saved("beelden", "beeld")
        val leeg = saved(null, "leeg")
        val onbekend = saved("Iets geks", "onbekend")

        val changed = migration.normalize()

        fun category(p: Product) = productRepository.findById(p.id).get().category
        assertEquals("Borden", category(netjes))
        assertEquals("Bekers", category(spaties))
        assertEquals("Schaaltjes", category(hoofdletters))
        assertEquals("Schaaltjes", category(synoniem))
        assertEquals("Handgemaakte beelden", category(beeld))
        assertEquals("Schaaltjes", category(leeg), "lege categorie krijgt de standaardwaarde")
        assertEquals("Schaaltjes", category(onbekend), "onbekende categorie krijgt de standaardwaarde")
        assertEquals(6, changed)
    }

    @Test
    fun `migratie is idempotent en laat alle producten een geldige categorie houden`() {
        saved("Bekers"); saved("rommel"); saved(null)

        migration.normalize()

        assertEquals(0, migration.normalize(), "tweede run mag niets meer wijzigen")
        val valid = setOf("Schaaltjes", "Bekers", "Kommen", "Borden", "Handgemaakte beelden")
        assertEquals(true, productRepository.findAll().all { it.category in valid })
    }
}
