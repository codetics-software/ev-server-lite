//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import Foundation

/// The last charging state the app saw, shared with the widgets through the App Group.
nonisolated struct ChargingSnapshot: Codable, Hashable, Sendable {
    enum Status: String, Codable, Sendable {
        case signedOut
        case idle
        case charging
    }

    var status: Status
    var transactionId: Int?
    var stationName: String?
    var connectorId: Int?
    var startedAt: Date?
    var energyKwh: Double?
    var powerKw: Double?
    var stateOfCharge: Int?
    var price: Double?
    var currency: String?
    var updatedAt: Date

    static let signedOut = ChargingSnapshot(status: .signedOut, updatedAt: .now)

    /// Same charge, same figures: the widget would draw the same thing.
    func looksLike(_ other: ChargingSnapshot?) -> Bool {
        guard let other else { return false }
        var mine = self
        var theirs = other
        mine.updatedAt = .distantPast
        theirs.updatedAt = .distantPast
        return mine == theirs
    }
}

nonisolated enum SharedContainer {
    /// Set by the `EV_APP_GROUP` build setting through the `EVAppGroup` Info.plist key.
    static var appGroup: String? {
        (Bundle.main.object(forInfoDictionaryKey: "EVAppGroup") as? String).flatMap { $0.isEmpty ? nil : $0 }
    }

    private static let key = "charging.snapshot"

    private static var defaults: UserDefaults? {
        appGroup.flatMap(UserDefaults.init(suiteName:))
    }

    static func load() -> ChargingSnapshot? {
        guard let data = defaults?.data(forKey: key) else { return nil }
        return try? JSONDecoder().decode(ChargingSnapshot.self, from: data)
    }

    static func save(_ snapshot: ChargingSnapshot) {
        guard let data = try? JSONEncoder().encode(snapshot) else { return }
        defaults?.set(data, forKey: key)
    }
}
