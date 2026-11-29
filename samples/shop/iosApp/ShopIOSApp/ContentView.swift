//
//  ContentView.swift
//  ShopIOSApp
//
//  Created by Yiğit Özgümüş on 2025-04-13.
//

import SwiftUI
import Shop

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }
  
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
  
struct ContentView: View {
    var body: some View {
        ComposeView()
                .ignoresSafeArea() // Compose applies the safe-area and keyboard insets itself
    }
}

#Preview {
    ContentView()
}
