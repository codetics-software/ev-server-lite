//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import AppIntents

struct EVAppShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: StartChargeIntent(),
            phrases: [
                "Start charging with \(.applicationName)",
                "Charge my car with \(.applicationName)",
                "Start a charge with \(.applicationName)",
                "Start charging at \(\.$station) with \(.applicationName)",
            ],
            shortTitle: "Start Charging",
            systemImageName: "bolt.car"
        )
        AppShortcut(
            intent: StopChargeIntent(),
            phrases: [
                "Stop charging with \(.applicationName)",
                "Stop my charge with \(.applicationName)",
            ],
            shortTitle: "Stop Charging",
            systemImageName: "stop.circle"
        )
    }
}
