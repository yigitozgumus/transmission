package com.yigitozgumus.transmission.shop.data

enum class Category(val label: String) {
    Coffee("Coffee"),
    Tea("Tea"),
    Bakery("Bakery"),
    Gear("Gear"),
}

data class Product(
    val id: String,
    val name: String,
    val emoji: String,
    val category: Category,
    val priceCents: Long,
    val description: String,
)

/** Formats an amount in cents as dollars, for example 1250 -> "$12.50". */
fun Long.formatPrice(): String {
    val sign = if (this < 0) "-" else ""
    val absolute = if (this < 0) -this else this
    return "$sign$" + (absolute / 100) + "." + (absolute % 100).toString().padStart(2, '0')
}
