# VimiS Android

Native Android client using Kotlin and Jetpack Compose. It is intended to share validated marketplace domain rules with [`vimis-core`](https://github.com/Saidmurod-Nova/vimis-core) through UniFFI-generated bindings.

## Current foundation

- Native Gradle project for Android 8.7+ / Kotlin 2.0 / Compose.
- Role-aware navigation shells for buyer, seller, courier, and admin.
- The current role picker and screen copy are local scaffolding only; they are not authentication or production role authorization.

## Build

Open this repository in Android Studio and sync Gradle, or use an installed Gradle distribution:

```sh
gradle :app:assembleDebug
```

## Integration requirements

- Connect Supabase Auth and persist sessions using Android Keystore-backed storage.
- Use the existing VimiS database schema and secured RPCs for checkout, order changes, and courier actions. Never ship service-role credentials in the app.
- Replace the local role picker with the authenticated profile role and server-authorized capabilities.
- Generate and link Rust UniFFI bindings from `vimis-core` for shared calculations and validation.
- Implement the buyer, seller, courier, and admin screens against the corresponding web flows before treating the app as feature-complete.
