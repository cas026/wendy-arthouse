package nl.wendyarthouse.wa_backend.controller

import nl.wendyarthouse.wa_backend.dto.CategoryGroupResponse
import nl.wendyarthouse.wa_backend.model.Product
import nl.wendyarthouse.wa_backend.model.ProductCategory
import nl.wendyarthouse.wa_backend.model.ProductCategoryGroup
import nl.wendyarthouse.wa_backend.service.ProductService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/products")
class ProductController(private val productService: ProductService) {

    @GetMapping
    fun getAllProducts(
        @RequestParam(required = false) category: String?,
        @RequestParam(required = false) group: String?,
        @RequestParam(required = false) search: String?,
    ): List<Product> = when {
        category != null -> productService.getProductsByCategory(category)
        group != null    -> productService.getProductsByGroup(group)
        search != null   -> productService.searchProducts(search)
        else             -> productService.getAllProducts()
    }

    /** De toegestane groepen en categorieën; bron voor het filter in de shop en de keuzelijst in de admin. */
    @GetMapping("/categories")
    fun getCategories(): List<CategoryGroupResponse> =
        ProductCategoryGroup.entries.map { group ->
            CategoryGroupResponse(group.label, ProductCategory.inGroup(group).map { it.label })
        }

    @GetMapping("/{id}")
    fun getProductById(@PathVariable id: Long): ResponseEntity<Product> =
        try {
            ResponseEntity.ok(productService.getProductById(id))
        } catch (e: NoSuchElementException) {
            ResponseEntity.notFound().build()
        }
}
