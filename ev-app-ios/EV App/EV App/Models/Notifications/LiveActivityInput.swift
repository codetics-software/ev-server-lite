//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import Foundation

nonisolated struct LiveActivityInput: Encodable, Sendable {
    let transactionId: Int
    let token: String
    let environment: String
}

nonisolated struct LiveActivityStartTokenInput: Encodable, Sendable {
    let token: String
    let environment: String
    let locale: String?
}
