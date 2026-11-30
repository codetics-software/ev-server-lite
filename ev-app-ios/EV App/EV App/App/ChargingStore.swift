//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import Foundation
import Observation

@Observable
final class ChargingStore {
    private(set) var active: [ChargingSessionResponse] = []
    private(set) var tokens: [ChargingTokenResponse] = []
    @ObservationIgnored private var generation = 0

    var current: ChargingSessionResponse? { active.first }

    var usableBadges: [ChargingTokenResponse] {
        tokens
            .filter { $0.enabled && $0.vehicleId == nil && !$0.uid.uppercased().hasPrefix("VID:") }
            .filter { ($0.expiresAt ?? .distantFuture) > .now }
            .sorted { $0.default && !$1.default }
    }

    func reset() {
        generation += 1
        active = []
        tokens = []
        AppModel.shared.widgets.publish(sessions: [])
        Task { await AppModel.shared.liveActivities.endAll() }
    }

    func refresh() async {
        let model = AppModel.shared
        guard let api = model.api, model.isSignedIn else { return }
        let started = generation
        do {
            async let sessions = api.sessions(status: "active", limit: 10)
            async let owned = api.tokens()
            let (page, badges) = try await (sessions, owned)
            guard started == generation else { return }
            active = page.items
            tokens = badges
            model.widgets.publish(sessions: page.items)
            await model.liveActivities.sync(sessions: page.items)
        } catch is CancellationError {
            return
        } catch APIError.unauthorized {
            guard started == generation else { return }
            model.sessionExpired()
        } catch {
            return
        }
    }

    func monitor() async {
        while !Task.isCancelled {
            await refresh()
            let delay: Duration = active.isEmpty ? .seconds(30) : .seconds(5)
            try? await Task.sleep(for: delay)
        }
    }

    func start(station: String, connector: Int, badge: String) async throws -> ChargingSessionResponse {
        try await requestStart(station: station, connector: connector, badge: badge)
        guard let session = try await awaitSession(station: station, connector: connector, timeout: .seconds(90)) else {
            throw ChargeStartError.notStarted
        }
        return session
    }

    /// Sends the remote start command without waiting for the station.
    func requestStart(station: String, connector: Int, badge: String) async throws {
        guard let api = AppModel.shared.api else { throw APIError.invalidResponse }
        _ = try await api.startSession(SessionStartInput(stationId: station, connectorId: connector, tokenUid: badge))
    }

    /// Waits until the station reports a session on the connector, or returns nil after `timeout`.
    func awaitSession(station: String, connector: Int, timeout: Duration) async throws -> ChargingSessionResponse? {
        guard let api = AppModel.shared.api else { throw APIError.invalidResponse }
        let deadline = ContinuousClock.now + timeout
        while ContinuousClock.now < deadline {
            try await Task.sleep(for: .seconds(2))
            let sessions = try await api.sessions(status: "active", stationId: station, limit: 10).items
            if let session = sessions.first(where: { $0.connectorId == connector }) {
                await refresh()
                return session
            }
        }
        return nil
    }
}
