//
//  ShopIOSAppApp.swift
//  ShopIOSApp
//
//  Created by Yiğit Özgümüş on 2025-04-13.
//

import SwiftUI
import Shop

@main
struct ShopIOSAppApp: App {
    init() {
        HelperKt.doInitKoin()
    }
    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
