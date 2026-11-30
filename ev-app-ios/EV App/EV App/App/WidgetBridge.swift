//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import Foundation
import WidgetKit

/// Shares the charging state with the home screen and lock screen widgets.
final class WidgetBridge {
    private var lastReload = Date.distantPast

    func publish(sessions: [ChargingSessionResponse]) {
        let model = AppModel.shared
        guard let principal = model.principal else {
            write(.signedOut)
            return
        }
        guard let session = sessions.first(where: { $0.isActive && $0.userId == principal.id }) else {
            write(ChargingSnapshot(status: .idle, updatedAt: .now))
            return
        }
        write(
            ChargingSnapshot(
                status: .charging,
                transactionId: session.id,
                stationName: model.stations.station(id: session.stationId)?.name ?? session.stationId,
                connectorId: session.connectorId,
                startedAt: session.startedAt,
                energyKwh: session.energyKwh,
                powerKw: session.currentPowerKw,
                stateOfCharge: session.stateOfCharge,
                price: session.price.map { NSDecimalNumber(decimal: $0).doubleValue },
                currency: session.currency,
                updatedAt: .now
            )
        )
    }

    private func write(_ snapshot: ChargingSnapshot) {
        let previous = SharedContainer.load()
        SharedContainer.save(snapshot)
        let changedState = previous?.status != snapshot.status || previous?.transactionId != snapshot.transactionId
        let changedFigures = !snapshot.looksLike(previous)
        guard changedState || (changedFigures && Date.now.timeIntervalSince(lastReload) > 60) else { return }
        lastReload = .now
        WidgetCenter.shared.reloadAllTimelines()
    }
}
