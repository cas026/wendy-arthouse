package nl.wendyarthouse.wa_backend.repository

import nl.wendyarthouse.wa_backend.model.Product
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface ProductRepository : JpaRepository<Product, Long> {
    fun findByCategory(category: String): List<Product>
    fun findByCategoryIn(categories: Collection<String>): List<Product>
    fun findByNameContainingIgnoreCase(name: String): List<Product>

    /**
     * Verlaagt de voorraad atomair in de database. De `stock >= :qty`-voorwaarde garandeert dat de
     * voorraad nooit onder nul komt, ook niet bij gelijktijdige betalingen. Geeft 0 terug als er te
     * weinig voorraad is (of het product niet meer bestaat).
     */
    @Modifying(flushAutomatically = true)
    @Query("update Product p set p.stock = p.stock - :qty where p.id = :id and p.stock >= :qty")
    fun decrementStock(@Param("id") id: Long, @Param("qty") qty: Int): Int
}
