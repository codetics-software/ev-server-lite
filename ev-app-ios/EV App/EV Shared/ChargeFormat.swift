//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import Foundation

/// Compact formatting for the widgets and the Live Activity, where space is tight.
nonisolated enum ChargeFormat {
    static func energy(_ kwh: Double?) -> String {
        guard let kwh else { return "—" }
        return Measurement(value: kwh, unit: UnitEnergy.kilowattHours)
            .formatted(.measurement(width: .abbreviated, usage: .asProvided, numberFormatStyle: .number.precision(.fractionLength(kwh < 100 ? 1 : 0))))
    }

    static func power(_ kw: Double?) -> String {
        guard let kw else { return "—" }
        return Measurement(value: kw, unit: UnitPower.kilowatts)
            .formatted(.measurement(width: .abbreviated, usage: .asProvided, numberFormatStyle: .number.precision(.fractionLength(0...1))))
    }

    static func price(_ value: Double?, currency: String?) -> String? {
        guard let value else { return nil }
        return value.formatted(.currency(code: currency ?? "EUR").precision(.fractionLength(2)))
    }

    static func duration(seconds: Int) -> String {
        Duration.seconds(seconds).formatted(.units(allowed: [.hours, .minutes], width: .abbreviated, maximumUnitCount: 2))
    }

    static func soc(_ value: Int?) -> String? {
        value.map { (Double($0) / 100).formatted(.percent.precision(.fractionLength(0))) }
    }
}
