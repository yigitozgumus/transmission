package com.yigitozgumus.transmission.shop

import android.app.Application
import com.yigitozgumus.transmission.shop.di.initKoin
import org.koin.android.ext.koin.androidContext

class ShopApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin { androidContext(this@ShopApplication) }
    }
}
