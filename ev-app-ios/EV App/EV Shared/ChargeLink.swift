//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import Foundation

/// Links opened by the widgets and the Live Activity. The scheme is declared in the app's Info.plist.
nonisolated enum ChargeLink: Equatable {
    case charge
    case session(Int)

    static let scheme = "evapp"

    var url: URL {
        switch self {
        case .charge: URL(string: "\(Self.scheme)://charge")!
        case .session(let id): URL(string: "\(Self.scheme)://session/\(id)")!
        }
    }

    init?(url: URL) {
        guard url.scheme == Self.scheme else { return nil }
        switch url.host() {
        case "charge":
            self = .charge
        case "session":
            guard let id = url.pathComponents.dropFirst().first.flatMap(Int.init) else { return nil }
            self = .session(id)
        default:
            return nil
        }
    }
}
