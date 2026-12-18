package nl.wendyarthouse.wa_backend.validation

import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload
import nl.wendyarthouse.wa_backend.model.ProductCategory
import kotlin.reflect.KClass

/** De waarde moet exact een van de toegestane productcategorieën zijn (verplicht). */
@Target(AnnotationTarget.FIELD, AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [ProductCategoryValidator::class])
annotation class ValidProductCategory(
    val message: String = "Kies een geldige categorie",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

class ProductCategoryValidator : ConstraintValidator<ValidProductCategory, String?> {
    override fun isValid(value: String?, context: ConstraintValidatorContext): Boolean =
        ProductCategory.fromLabel(value) != null
}
