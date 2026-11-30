//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import AppIntents
import Foundation

/// Stops a charging session. Used by Siri and by the Stop button of the Live Activity.
/// The system always runs it in the app process, so only the app target performs the work.
struct StopChargeIntent: LiveActivityIntent {
    static let title = LocalizedStringResource("Stop Charging", table: "Charging")
    static let description = IntentDescription(LocalizedStringResource("Stops your charging session.", table: "Charging"))

    @Parameter(title: LocalizedStringResource("Session", table: "Charging"))
    var sessionId: Int?

    init() {}

    init(sessionId: Int) {
        self.sessionId = sessionId
    }

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        #if WIDGET_EXTENSION
        return .result(dialog: IntentDialog(LocalizedStringResource("Open the app to stop charging.", table: "Charging")))
        #else
        return .result(dialog: try await ChargeIntentActions.stop(sessionId: sessionId))
        #endif
    }
}
