//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import AppIntents
import Foundation

/// The work behind the charging intents. Runs on the main actor with the shared app model.
enum ChargeIntentActions {
    struct StartRequest {
        let stationId: String
        let stationName: String
        let connector: Int
        let badge: String
    }

    enum StartPlan {
        case ready(StartRequest)
        case badgeAtStation(String)
        case chooseConnector([Int])
        case noConnector(String)
    }

    enum StartOutcome {
        case started
        case pending
    }

    static func stations() async -> [CustomerStationResponse] {
        let model = AppModel.shared
        await model.bootstrap()
        guard model.isSignedIn else { return [] }
        if model.stations.stations.isEmpty { await model.stations.reload() }
        let here = model.location.location
        return model.stations.stations.sorted {
            ($0.distance(from: here) ?? .infinity, $0.name) < ($1.distance(from: here) ?? .infinity, $1.name)
        }
    }

    static func prepareStart(stationId: String, connector: Int?) async throws -> StartPlan {
        let model = try await signedInModel()
        await model.charging.refresh()
        let station: CustomerStationResponse
        do {
            guard let api = model.api else { throw ChargeIntentError.unavailable }
            station = try await api.station(id: stationId)
        } catch APIError.unauthorized {
            model.sessionExpired()
            throw ChargeIntentError.signedOut
        }
        guard let badge = model.charging.usableBadges.first else {
            return .badgeAtStation(station.name)
        }
        switch pickConnector(on: station, requested: connector) {
        case .chosen(let number):
            return .ready(StartRequest(stationId: station.id, stationName: station.name, connector: number, badge: badge.uid))
        case .ask(let numbers):
            return .chooseConnector(numbers)
        case .none:
            return .noConnector(station.name)
        }
    }

    enum ConnectorChoice: Equatable {
        case chosen(Int)
        case ask([Int])
        case none
    }

    /// The connector the driver most likely means: the one they named, else the one their car is
    /// plugged into, else the only free one. With several free connectors, Siri asks.
    static func pickConnector(on station: CustomerStationResponse, requested: Int?) -> ConnectorChoice {
        if let requested { return .chosen(requested) }
        let startable = station.connectors.filter { ConnectorStatus($0.status).isStartable }.map(\.connectorId)
        let plugged = station.connectors.filter { ConnectorStatus($0.status) == .pluggedIn }.map(\.connectorId)
        if plugged.count == 1 { return .chosen(plugged[0]) }
        if startable.count == 1 { return .chosen(startable[0]) }
        if startable.isEmpty { return .none }
        return .ask(startable)
    }

    static func start(_ request: StartRequest) async throws -> StartOutcome {
        let model = try await signedInModel()
        try await model.charging.requestStart(station: request.stationId, connector: request.connector, badge: request.badge)
        let session = try await model.charging.awaitSession(station: request.stationId, connector: request.connector, timeout: .seconds(20))
        return session == nil ? .pending : .started
    }

    static func stop(sessionId: Int?) async throws -> IntentDialog {
        let model = try await signedInModel()
        await model.charging.refresh()
        guard let api = model.api else { throw ChargeIntentError.unavailable }
        let id: Int
        if let sessionId {
            id = sessionId
        } else if let session = model.charging.active.first(where: { $0.userId == model.principal?.id }) {
            id = session.id
        } else {
            return "You have no charge in progress."
        }
        _ = try await api.stopSession(id: id)
        await model.charging.refresh()
        return "The stop request was sent to the station."
    }

    private static func signedInModel() async throws -> AppModel {
        let model = AppModel.shared
        await model.bootstrap()
        guard model.launch == .ready, model.api != nil else { throw ChargeIntentError.unavailable }
        guard model.isSignedIn else { throw ChargeIntentError.signedOut }
        return model
    }
}

nonisolated enum ChargeIntentError: Error, CustomLocalizedStringResourceConvertible {
    case signedOut
    case unavailable

    var localizedStringResource: LocalizedStringResource {
        switch self {
        case .signedOut: "Sign in to the app before charging with Siri."
        case .unavailable: "The charging service cannot be reached right now. Try again in a moment."
        }
    }
}
