//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import AppIntents
import Foundation

/// A charging station the signed-in user can charge at, as Siri and Shortcuts see it.
nonisolated struct StationEntity: AppEntity, Identifiable, Sendable {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Charging Station"
    static let defaultQuery = StationQuery()

    let id: String
    let name: String
    let place: String?

    var displayRepresentation: DisplayRepresentation {
        if let place {
            DisplayRepresentation(title: "\(name)", subtitle: "\(place)")
        } else {
            DisplayRepresentation(title: "\(name)")
        }
    }

    init(id: String, name: String, place: String?) {
        self.id = id
        self.name = name
        self.place = place
    }

    init(_ station: CustomerStationResponse) {
        self.init(id: station.id, name: station.name, place: station.siteName ?? station.city)
    }
}

nonisolated struct StationQuery: EntityStringQuery {
    func entities(for identifiers: [StationEntity.ID]) async throws -> [StationEntity] {
        let stations = await ChargeIntentActions.stations()
        return identifiers.compactMap { id in stations.first { $0.id == id }.map(StationEntity.init) }
    }

    func entities(matching string: String) async throws -> [StationEntity] {
        let needle = string.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: .current)
        return await ChargeIntentActions.stations()
            .filter { station in
                [station.name, station.id, station.siteName, station.city]
                    .compactMap { $0?.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: .current) }
                    .contains { $0.contains(needle) }
            }
            .map(StationEntity.init)
    }

    func suggestedEntities() async throws -> [StationEntity] {
        await ChargeIntentActions.stations().prefix(20).map(StationEntity.init)
    }
}
