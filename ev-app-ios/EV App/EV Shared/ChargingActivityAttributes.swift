//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import ActivityKit
import Foundation

/// Describes the Live Activity of a charging session.
/// The server pushes `ContentState` as JSON (see `LiveActivityService.payload`), so its keys
/// and types must stay in sync with that payload. Dates travel as seconds since 1970.
nonisolated struct ChargingActivityAttributes: ActivityAttributes {
    nonisolated struct ContentState: Codable, Hashable, Sendable {
        var energyKwh: Double?
        var powerKw: Double?
        var stateOfCharge: Int?
        var price: Double?
        var currency: String?
        var durationSeconds: Int
        var finished: Bool
        var stopReason: String?
        var updatedAt: Double?
    }

    let transactionId: Int
    let stationId: String
    let stationName: String
    let connectorId: Int
    let startedAt: Double

    var startDate: Date { Date(timeIntervalSince1970: startedAt) }
}
