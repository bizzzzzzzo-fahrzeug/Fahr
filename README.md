# Fahr

Native Android ride-hailing app rewritten in Kotlin and Jetpack Compose from the Deutschland Ride project.

## Features

- **Ride Booking (`Buchen` / `Ride`)**: Berlin street map banner (light and dark), quick hub cards (`Hauptbahnhof`, `Flughafen BER`, `Alexanderplatz`, `Zoologischer Garten`, `Ostkreuz`), recent trips ("Ride again"), 4 ride tiers (`Fahr`, `Fahr Green`, `Fahr XL`, `Taxi`), automatic demo ride progression (searching, arriving, onboard) with German Euro license plate reveal, and cancellation with undo.
- **Destination Search**: Live filtering across 12 Berlin locations by name or district with instant fare estimates.
- **Trip History (`Fahrten` / `Trips`)**: Monthly spend summary, trip list with 24-hour German timestamps, empty state, and clearing example trips with undo.
- **Receipts**: Full breakdown with net amount and reduced 7 % German VAT (MwSt.), Euro license plate, driver details, and interactive 5-star tap/drag rating.
- **Driver Mode (`Fahrer` / `Drive`)**: Today's earnings (85 % driver share), online toggle, animated incoming ride requests with accept/decline actions, today's rides list, and driver papers overview.
- **Bilingual UI**: Instant German/English toggle persisted locally via DataStore.

## Tech Stack

- Kotlin 2.2, Jetpack Compose, Material 3
- Type-safe Navigation Compose with `kotlinx.serialization`
- DataStore Preferences for local state persistence
- Bundled `Barlow Condensed` display typography
- Adaptive `NavigationBar` / `NavigationRail` layout with edge-to-edge insets
