package com.trendyol.transmission.shop.di

import com.trendyol.transmission.shop.cart.CartTransformer
import com.trendyol.transmission.shop.cart.CartViewModel
import com.trendyol.transmission.shop.cart.PromotionTransformer
import com.trendyol.transmission.shop.catalog.CatalogTransformer
import com.trendyol.transmission.shop.catalog.CatalogViewModel
import com.trendyol.transmission.shop.checkout.CheckoutTransformer
import com.trendyol.transmission.shop.checkout.CheckoutViewModel
import com.trendyol.transmission.shop.data.FakePaymentGateway
import com.trendyol.transmission.shop.data.FakeProductRepository
import com.trendyol.transmission.shop.data.PaymentGateway
import com.trendyol.transmission.shop.data.ProductRepository
import com.trendyol.transmission.shop.lab.CounterTransformer
import com.trendyol.transmission.shop.lab.LabViewModel
import com.trendyol.transmission.shop.lab.OrderingTransformer
import com.trendyol.transmission.shop.lab.ResilienceTransformer
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

val dataModule = module {
    single<ProductRepository> { FakeProductRepository() }
    single<PaymentGateway> { FakePaymentGateway() }
}

/** Transformers are created per ViewModel (factory): each ViewModel's router owns its own instances. */
val transformerModule = module {
    factory { CatalogTransformer(get()) }
    factory { CartTransformer() }
    factory { PromotionTransformer() }
    factory { CheckoutTransformer(get()) }
    factory { OrderingTransformer() }
    factory { CounterTransformer() }
    factory { ResilienceTransformer() }
}

val viewModelModule = module {
    viewModel { CatalogViewModel(get()) }
    viewModel { CartViewModel(get(), get()) }
    viewModel { CheckoutViewModel(get()) }
    viewModel { LabViewModel(get(), get(), get()) }
}

fun initKoin(appDeclaration: KoinAppDeclaration = {}) = startKoin {
    modules(dataModule, transformerModule, viewModelModule)
    appDeclaration()
}
