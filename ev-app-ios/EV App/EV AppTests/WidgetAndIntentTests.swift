//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import Foundation
import Testing
@testable import EV_App

@MainActor
struct ChargeLinkTests {
    @Test func roundTripsWidgetLinks() {
        #expect(ChargeLink(url: ChargeLink.charge.url) == .charge)
        #expect(ChargeLink(url: ChargeLink.session(42).url) == .session(42))
        #expect(ChargeLink.session(42).url.absoluteString == "evapp://session/42")
    }

    @Test func ignoresForeignLinks() {
        #expect(ChargeLink(url: URL(string: "https://example.test/charge/abc")!) == nil)
        #expect(ChargeLink(url: URL(string: "evapp://session/abc")!) == nil)
        #expect(ChargeLink(url: URL(string: "evapp://unknown")!) == nil)
    }
}

@MainActor
struct ChargingSnapshotTests {
    @Test func comparesFiguresWithoutTheTimestamp() {
        let first = ChargingSnapshot(status: .charging, transactionId: 7, energyKwh: 3.2, updatedAt: .now)
        var second = first
        second.updatedAt = .now + 30
        #expect(first.looksLike(second))
        second.energyKwh = 3.4
        #expect(!first.looksLike(second))
        #expect(!first.looksLike(nil))
    }

    @Test func survivesEncoding() throws {
        let snapshot = ChargingSnapshot(
            status: .charging, transactionId: 7, stationName: "Gare", connectorId: 2, startedAt: TestData.instant,
            energyKwh: 3.2, powerKw: 11, stateOfCharge: 50, price: 1.2, currency: "EUR", updatedAt: TestData.instant
        )
        let decoded = try JSONDecoder().decode(ChargingSnapshot.self, from: JSONEncoder().encode(snapshot))
        #expect(decoded == snapshot)
    }
}

@MainActor
struct LiveActivityStateTests {
    @Test func mirrorsARunningSession() {
        let state = LiveActivityCoordinator.state(for: TestData.session(energy: 12.5, power: 11, soc: 64, price: 5.37))
        #expect(state.energyKwh == 12.5)
        #expect(state.powerKw == 11)
        #expect(state.stateOfCharge == 64)
        #expect(state.price == 5.37)
        #expect(state.currency == "EUR")
        #expect(state.durationSeconds == 5_400)
        #expect(!state.finished)
    }

    @Test func finishedSessionsDropThePower() {
        let state = LiveActivityCoordinator.state(for: TestData.session(stoppedAt: TestData.instant, power: 11, stopReason: "EVDisconnected"))
        #expect(state.finished)
        #expect(state.powerKw == nil)
        #expect(state.stopReason == "EVDisconnected")
    }

    /// Mirrors `LiveActivityService.payload` on the server: if a key changes there, this test breaks.
    @Test func decodesTheServerPush() throws {
        let json = """
        {"energyKwh":7.5,"powerKw":null,"stateOfCharge":null,"price":2.4,"currency":"EUR",
         "durationSeconds":3600,"finished":true,"stopReason":"Local","updatedAt":1793000000.0}
        """
        let state = try JSONDecoder().decode(ChargingActivityAttributes.ContentState.self, from: Data(json.utf8))
        #expect(state.energyKwh == 7.5)
        #expect(state.finished)
        #expect(state.durationSeconds == 3600)
        #expect(state.powerKw == nil)
    }
}

@MainActor
struct LiveActivityPushStartTests {
    /// Mirrors `LiveActivityService.startPayload` on the server: the system decodes these attributes itself.
    @Test func decodesTheServerAttributes() throws {
        let json = """
        {"transactionId":42,"stationId":"BADGE","stationName":"Borne BADGE","connectorId":1,"startedAt":1793000000.0}
        """
        let attributes = try JSONDecoder().decode(ChargingActivityAttributes.self, from: Data(json.utf8))
        #expect(attributes.transactionId == 42)
        #expect(attributes.stationName == "Borne BADGE")
        #expect(attributes.connectorId == 1)
        #expect(attributes.startDate == Date(timeIntervalSince1970: 1_793_000_000))
    }

    @Test func encodesPushTokensAsLowercaseHex() {
        #expect(LiveActivityCoordinator.hex(Data([0x0A, 0xBC, 0xFF])) == "0abcff")
    }
}

@MainActor
struct SiriConnectorChoiceTests {
    @Test func keepsTheConnectorTheDriverNamed() {
        let station = TestData.station(connectors: [TestData.connector(1, status: "Charging")])
        #expect(ChargeIntentActions.pickConnector(on: station, requested: 3) == .chosen(3))
    }

    @Test func prefersThePluggedInConnector() {
        let station = TestData.station(connectors: [TestData.connector(1), TestData.connector(2, status: "Preparing")])
        #expect(ChargeIntentActions.pickConnector(on: station, requested: nil) == .chosen(2))
    }

    @Test func picksTheOnlyFreeConnector() {
        let station = TestData.station(connectors: [TestData.connector(1, status: "Charging"), TestData.connector(2)])
        #expect(ChargeIntentActions.pickConnector(on: station, requested: nil) == .chosen(2))
    }

    @Test func asksWhenSeveralAreFree() {
        let station = TestData.station(connectors: [TestData.connector(1), TestData.connector(2), TestData.connector(3, status: "Faulted")])
        #expect(ChargeIntentActions.pickConnector(on: station, requested: nil) == .ask([1, 2]))
    }

    @Test func reportsAFullStation() {
        let station = TestData.station(connectors: [TestData.connector(1, status: "Charging"), TestData.connector(2, status: "Faulted")])
        #expect(ChargeIntentActions.pickConnector(on: station, requested: nil) == .none)
    }
}
