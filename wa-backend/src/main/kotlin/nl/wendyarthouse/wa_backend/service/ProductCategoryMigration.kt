package nl.wendyarthouse.wa_backend.service

import nl.wendyarthouse.wa_backend.model.ProductCategory
import nl.wendyarthouse.wa_backend.repository.ProductRepository
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Zorgt dat bestaande producten (met een vrij ingetypte categorie) een geldige categorie houden.
 * Draait bij elke start in alle profielen en is idempotent: een tweede run wijzigt niets meer.
 */
@Component
class ProductCategoryMigration(private val productRepository: ProductRepository) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(ProductCategoryMigration::class.java)

    override fun run(args: ApplicationArguments) {
        normalize()
    }

    /** Geeft het aantal gewijzigde producten terug. */
    @Transactional
    fun normalize(): Int {
        var changed = 0
        val fallbackIds = mutableListOf<Long>()
        productRepository.findAll().forEach { product ->
            val recognised = ProductCategory.normalize(product.category)
            val target = recognised ?: ProductCategory.DEFAULT
            if (product.category != target.label) {
                if (recognised == null) fallbackIds += product.id
                productRepository.save(product.copy(category = target.label))
                changed++
            }
        }
        if (fallbackIds.isNotEmpty()) {
            log.warn(
                "{} product(en) hadden een onbekende of lege categorie en zijn op '{}' gezet; controleer in de admin: ids {}",
                fallbackIds.size, ProductCategory.DEFAULT.label, fallbackIds,
            )
        }
        if (changed > 0) log.info("Productcategorieën genormaliseerd: {} product(en) bijgewerkt", changed)
        return changed
    }
}
