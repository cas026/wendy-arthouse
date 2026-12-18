package nl.wendyarthouse.wa_backend.model

enum class ProductCategoryGroup(val label: String) {
    KERAMIEK("Keramiek"),
    BEELDEN("Handgemaakte beelden"),
    ;

    companion object {
        fun fromLabel(label: String?): ProductCategoryGroup? = entries.firstOrNull { it.label == label }
    }
}

/**
 * De enige toegestane productcategorieën. In de database staat het label als tekst (bijv. "Bekers"),
 * zodat bestaande producten ongewijzigd blijven. Frontend (filter, admin-keuzelijst) haalt deze lijst op
 * via `GET /api/products/categories`, zodat de lijst maar op één plek staat.
 */
enum class ProductCategory(val label: String, val group: ProductCategoryGroup) {
    SCHAALTJES("Schaaltjes", ProductCategoryGroup.KERAMIEK),
    BEKERS("Bekers", ProductCategoryGroup.KERAMIEK),
    KOMMEN("Kommen", ProductCategoryGroup.KERAMIEK),
    BORDEN("Borden", ProductCategoryGroup.KERAMIEK),
    HANDGEMAAKTE_BEELDEN("Handgemaakte beelden", ProductCategoryGroup.BEELDEN),
    ;

    companion object {
        /** Categorie voor producten waarvan de oude waarde leeg of niet te herkennen is. */
        val DEFAULT = SCHAALTJES

        private val SYNONYMS = mapOf(
            "schaal" to SCHAALTJES, "schalen" to SCHAALTJES, "schaaltje" to SCHAALTJES,
            "beker" to BEKERS, "kopje" to BEKERS, "kopjes" to BEKERS, "mok" to BEKERS, "mokken" to BEKERS,
            "kom" to KOMMEN,
            "bord" to BORDEN,
            "beeld" to HANDGEMAAKTE_BEELDEN, "beelden" to HANDGEMAAKTE_BEELDEN,
            "beeldje" to HANDGEMAAKTE_BEELDEN, "beeldjes" to HANDGEMAAKTE_BEELDEN,
            "sculptuur" to HANDGEMAAKTE_BEELDEN, "sculpturen" to HANDGEMAAKTE_BEELDEN,
        )

        /** Strikte controle: alleen een exact label is geldig (voor invoer van de admin). */
        fun fromLabel(label: String?): ProductCategory? = entries.firstOrNull { it.label == label }

        /** Ruime herkenning van oude, vrij ingetypte waarden (hoofdletters, spaties, synoniemen). */
        fun normalize(raw: String?): ProductCategory? {
            val key = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
            return entries.firstOrNull { it.label.lowercase() == key } ?: SYNONYMS[key]
        }

        fun inGroup(group: ProductCategoryGroup): List<ProductCategory> = entries.filter { it.group == group }
    }
}
