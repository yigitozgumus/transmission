package com.yigitozgumus.transmission.shop.di

import com.yigitozgumus.transmission.shop.cart.CartTransformer
import com.yigitozgumus.transmission.shop.cart.CartViewModel
import com.yigitozgumus.transmission.shop.cart.PromotionTransformer
import com.yigitozgumus.transmission.shop.catalog.CatalogTransformer
import com.yigitozgumus.transmission.shop.catalog.CatalogViewModel
import com.yigitozgumus.transmission.shop.checkout.CheckoutTransformer
import com.yigitozgumus.transmission.shop.checkout.CheckoutViewModel
import com.yigitozgumus.transmission.shop.data.FakePaymentGateway
import com.yigitozgumus.transmission.shop.data.FakeProductRepository
import com.yigitozgumus.transmission.shop.data.PaymentGateway
import com.yigitozgumus.transmission.shop.data.ProductRepository
import com.yigitozgumus.transmission.shop.lab.CounterTransformer
import com.yigitozgumus.transmission.shop.lab.LabViewModel
import com.yigitozgumus.transmission.shop.lab.OrderingTransformer
import com.yigitozgumus.transmission.shop.lab.ResilienceTransformer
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
