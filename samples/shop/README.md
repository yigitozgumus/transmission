# Transmission Shop

A small coffee shop app for Android, desktop and iOS (Compose Multiplatform) where every Transmission feature does a
real job. Each screen opens with a note that names the feature it demonstrates, and a live inspector shows signals,
effects and data flowing between routers.

## Run it

| Platform | Command |
| --- | --- |
| Desktop | `./gradlew :samples:shop:desktopApp:run` |
| Android | `./gradlew :samples:shop:androidApp:installDebug` |
| iOS | Open `samples/shop/iosApp/ShopIOSApp.xcodeproj` in Xcode and run |
| Tests | `./gradlew :samples:shop:shared:desktopTest` |

The sample follows the Kotlin Multiplatform layout for AGP 9: shared code in one module and one entry point per
platform.

| Module | Contents |
| --- | --- |
| `samples/shop/shared` | All screens, ViewModels, transformers and tests; builds the `Shop` iOS framework |
| `samples/shop/androidApp` | `MainActivity`, `ShopApplication`, manifest and resources |
| `samples/shop/desktopApp` | `main()` for the desktop window |
| `samples/shop/iosApp` | Xcode project that embeds the `Shop` framework |

## What each screen shows

| Screen | Router | Library features | Code |
| --- | --- | --- | --- |
| Catalog | `catalog-router`, global | Data holders; signals handled in order (search shows the last query typed); a broadcast effect received by another router; a cached computation other routers query | `catalog/CatalogTransformer.kt` |
| Cart | `cart-router`, global | Effects from another router; cross-router computation (`productById`); targeted effects from `PromotionTransformer`; a computation and an execution checkout uses | `cart/CartTransformer.kt`, `cart/PromotionTransformer.kt` |
| Checkout | `checkout-router`, global | A multi-step flow in one handler with `pauseOn` and `validate`, released by the same transformer; retry after a declined card; cancel; cross-router computation and execution | `checkout/CheckoutTransformer.kt` |
| Lab | `lab-router`, isolated | 10,000 signals arrive in order; no lost updates on a plain `var`; a throwing handler is reported to `onError` and processing continues; an isolated router cannot reach the cart | `lab/LabTransformers.kt` |
| Inspector | all | Collecting `router.streamData()` / `streamEffect()` from a plain ViewModel | `inspector/` |

Try it:

- Search quickly: the list always matches the final query.
- Add items, then apply `SAVE10` or `HALFOFF` in the cart.
- Check out with a card ending in `0000` to see the declined-card retry, then use `4242 4242 4242 4242`.
- In the Lab, publish `AddItem` from the isolated router: the cart badge does not change.

## How it is put together

- Transformers use the builder API: `transformer(Cart) { state(...); on<T> { }; answer(...); handle(...) }`, with
  each feature's state, queries and commands declared in a `Contracts` object (`Cart`, `Catalog`, `Checkout`).
- Checkout is one handler that waits for the user's next step with `awaitSignal`.
- Each screen's ViewModel is a plain `ViewModel` owning a router created with `viewModelScope.router(...)`, which
  is cleared with the ViewModel. Catalog, cart and checkout call `global()`; the lab does not. A small base class,
  `InspectedViewModel`, adds the inspector logging.
- Each ViewModel's router owns its own transformer instances (`di/ShopModule.kt`).
- The data layer is in memory (`data/`): `FakeProductRepository` and `FakePaymentGateway` add short delays that stand
  in for network calls.

## Tests

`shared/src/commonTest` shows both testing styles:

- `CatalogTransformerTest`, `CartTransformerTest`, `CheckoutTransformerTest`: one transformer with `transmission-test`,
  mocking the contracts it depends on, including a two-checkpoint checkout.
- `ShopFlowTest`: the real routers working together through the global router.
