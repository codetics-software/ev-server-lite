//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import AppIntents
import Foundation

/// Starts a charge from Siri or Shortcuts with the badge registered on the user's account.
/// Without a usable badge on the account, Siri asks the user to badge the card on the station instead.
struct StartChargeIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "Start Charging"
    static let description = IntentDescription("Starts charging at a station with the badge registered on your account.")
    static let openAppWhenRun = false

    @Parameter(title: "Station", requestValueDialog: "At which station do you want to charge?")
    var station: StationEntity

    @Parameter(title: "Connector", inclusiveRange: (1, 100))
    var connector: Int?

    static var parameterSummary: some ParameterSummary {
        Summary("Start charging at \(\.$station)") {
            \.$connector
        }
    }

    init() {}

    @MainActor
    func perform() async throws -> some IntentResult & ProvidesDialog {
        let plan = try await ChargeIntentActions.prepareStart(stationId: station.id, connector: connector)
        switch plan {
        case .badgeAtStation(let name):
            return .result(dialog: "No badge on your account can start a charge remotely. Badge your card on the reader of \(name) to start charging.")
        case .chooseConnector(let numbers):
            let list = numbers.map(String.init).formatted(.list(type: .or))
            throw $connector.needsValueError("Which connector do you want to use: \(list)?")
        case .noConnector(let name):
            return .result(dialog: "No connector is available at \(name) right now.")
        case .ready(let request):
            let outcome = try await ChargeIntentActions.start(request)
            switch outcome {
            case .started:
                return .result(dialog: "Charging started at \(request.stationName), connector \(request.connector).")
            case .pending:
                return .result(dialog: "The start request was sent to \(request.stationName). If charging does not begin, check that your vehicle is plugged in or badge your card on the station.")
            }
        }
    }
}
