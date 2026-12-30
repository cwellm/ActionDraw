// The Colour room (docs/Architecture.md, lib/feature): choosing colours — the wheel and its
// harmonies, palettes side by side, a contrast checker — the room's state over the domain's
// preferences, its screens on the design contract. It knows no other room: the way out is its
// host's (ColourHost), which the app fills.
plugins {
    id("actiondraw.compose")
    kotlin("plugin.serialization")
}

dependencies {
    api(project(":lib:domain"))
    api(project(":lib:design:contract"))
    // The room as it was left, kept as JSON among the preferences.
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // Its tests stand the lib up over a temp folder and draw in the default design.
    testImplementation(project(":lib:data"))
    testImplementation(project(":lib:design:atelier"))
}
