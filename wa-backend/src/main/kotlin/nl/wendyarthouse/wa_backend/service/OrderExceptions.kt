package nl.wendyarthouse.wa_backend.service

/** De bestelling zelf is ongeldig (400). */
class InvalidOrderException(message: String) : RuntimeException(message)

/** Er is te weinig voorraad voor het gevraagde aantal (409). */
class InsufficientStockException(productName: String, available: Int) :
    RuntimeException(
        if (available <= 0) "\"$productName\" is helaas uitverkocht"
        else "Van \"$productName\" zijn nog maar $available stuks beschikbaar",
    )

/** De order is niet (meer) in een status waarin deze actie mag (409). */
class OrderStateException(message: String) : RuntimeException(message)

/** Intern: voorraad bleek bij het verwerken van de betaling niet meer voldoende. Zorgt voor rollback. */
class StockExhaustedDuringFulfillmentException : RuntimeException("Voorraad onvoldoende bij verwerken betaling")

/** Ongeldige productgegevens, bijvoorbeeld een onbekende categorie of groep (400). */
class InvalidProductException(message: String) : RuntimeException(message)
