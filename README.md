# VimiS Android

Native Android client using Kotlin and Jetpack Compose. It is intended to share validated marketplace domain rules with [`vimis-core`](https://github.com/Saidmurod-Nova/vimis-core) through UniFFI-generated bindings.

## Current foundation

- Native Gradle project for Android 8.7+ / Kotlin 2.0 / Compose.
- Supabase email/password sign-in and Keystore-encrypted session storage.
- Server profile role is used to select buyer, seller, courier, or admin flows.
- Buyer store catalog and orders, seller businesses and orders, courier state, and admin overview are loaded through Supabase REST/RPC APIs.
- Checkout, inventory changes, order status changes, courier transitions, and role authorization must continue through Supabase RLS and server RPCs.

## Supabase configuration

Create `local.properties` in the repository root:

```properties
supabase.url=https://<project-ref>.supabase.co
supabase.publishableKey=<publishable-key>
```

`local.properties` is ignored. Do not put the Supabase `service_role` secret in this project.

## Build

Open this repository in Android Studio and sync Gradle, or use an installed Gradle distribution:

```sh
gradle :app:assembleDebug
```

## Remaining integration

- UniFFI-bind `vimis-core` native libraries and domain types.
- Add full cart and location checkout screens.
- Add product, inventory, branch, and business management flows for sellers.
- Add courier application, available delivery, accept/pick-up/navigation, and completion flows.
- Add admin courier approvals and category management.
