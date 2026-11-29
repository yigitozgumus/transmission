package com.yigitozgumus.transmission.shop.data

import kotlinx.coroutines.delay

interface ProductRepository {
    suspend fun products(): List<Product>
    suspend fun product(id: String): Product?
}

/** In-memory catalog with a short delay that stands in for a network call. */
class FakeProductRepository(private val latencyMillis: Long = 600) : ProductRepository {

    private val catalog = listOf(
        Product("espresso", "House Espresso", "☕", Category.Coffee, 1450, "Dark roast, chocolate and cherry notes. 250 g."),
        Product("filter", "Ethiopia Filter", "🫘", Category.Coffee, 1690, "Light roast, jasmine and bergamot. 250 g."),
        Product("decaf", "Swiss Water Decaf", "🌙", Category.Coffee, 1390, "All the flavour, none of the jitters. 250 g."),
        Product("sencha", "Sencha Green", "🍵", Category.Tea, 990, "Grassy Japanese green tea. 100 g."),
        Product("earlgrey", "Earl Grey", "🫖", Category.Tea, 890, "Black tea with bergamot oil. 100 g."),
        Product("chai", "Masala Chai", "🌶️", Category.Tea, 1090, "Spiced black tea blend. 100 g."),
        Product("croissant", "Butter Croissant", "🥐", Category.Bakery, 350, "Baked every morning."),
        Product("bagel", "Sesame Bagel", "🥯", Category.Bakery, 290, "Boiled, then baked."),
        Product("cookie", "Oat Cookie", "🍪", Category.Bakery, 250, "Chewy, with dark chocolate."),
        Product("grinder", "Hand Grinder", "⚙️", Category.Gear, 8900, "Steel burrs, 40 grind settings."),
        Product("kettle", "Pour-over Kettle", "🫗", Category.Gear, 5400, "Gooseneck spout for a steady pour."),
        Product("mug", "Stoneware Mug", "🍶", Category.Gear, 1800, "Holds 350 ml."),
    )

    override suspend fun products(): List<Product> {
        delay(latencyMillis)
        return catalog
    }

    override suspend fun product(id: String): Product? {
        delay(latencyMillis / 4)
        return catalog.find { it.id == id }
    }
}
