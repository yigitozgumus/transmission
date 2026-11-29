package com.yigitozgumus.transmission.shop.di

import com.yigitozgumus.transmission.shop.cart.CartViewModel
import com.yigitozgumus.transmission.shop.cart.cartTransformer
import com.yigitozgumus.transmission.shop.cart.promotionTransformer
import com.yigitozgumus.transmission.shop.catalog.catalogTransformer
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

/** Each ViewModel's router owns its own transformer instances. */
val transformerModule = module {
    factory { CheckoutTransformer(get()) }
    factory { OrderingTransformer() }
    factory { CounterTransformer() }
    factory { ResilienceTransformer() }
}

val viewModelModule = module {
    viewModel { CatalogViewModel(catalogTransformer(get())) }
    viewModel { CartViewModel(cartTransformer(), promotionTransformer()) }
    viewModel { CheckoutViewModel(get()) }
    viewModel { LabViewModel(get(), get(), get()) }
}

fun initKoin(appDeclaration: KoinAppDeclaration = {}) = startKoin {
    modules(dataModule, transformerModule, viewModelModule)
    appDeclaration()
}
