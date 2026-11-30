//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import ActivityKit
import AppIntents
import SwiftUI
import WidgetKit

struct ChargingLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: ChargingActivityAttributes.self) { context in
            LockScreenView(attributes: context.attributes, state: context.state, isStale: context.isStale)
                .padding()
                .activityBackgroundTint(Color.black.opacity(0.35))
                .activitySystemActionForegroundColor(.green)
                .widgetURL(ChargeLink.session(context.attributes.transactionId).url)
        } dynamicIsland: { context in
            let state = context.state
            let attributes = context.attributes
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    VStack(alignment: .leading, spacing: 2) {
                        Label(state.finished ? "Finished" : "Charging", systemImage: state.finished ? "checkmark.circle.fill" : "bolt.fill")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.green)
                        Text(attributes.stationName)
                            .font(.caption)
                            .lineLimit(1)
                    }
                    .padding(.leading, 4)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(ChargeFormat.power(state.powerKw))
                            .font(.caption.weight(.semibold))
                        if let soc = ChargeFormat.soc(state.stateOfCharge) {
                            Text(soc)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.trailing, 4)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    HStack(alignment: .center) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(ChargeFormat.energy(state.energyKwh))
                                .font(.title2.weight(.semibold))
                                .contentTransition(.numericText())
                            ElapsedLabel(attributes: attributes, state: state)
                                .font(.caption.monospacedDigit())
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        if !state.finished {
                            Button(intent: StopChargeIntent(sessionId: attributes.transactionId)) {
                                Label("Stop", systemImage: "stop.fill")
                                    .font(.caption.weight(.semibold))
                            }
                            .tint(.red)
                        } else if let price = ChargeFormat.price(state.price, currency: state.currency) {
                            Text(price)
                                .font(.headline)
                        }
                    }
                    .padding(.horizontal, 4)
                }
            } compactLeading: {
                Image(systemName: state.finished ? "checkmark.circle.fill" : "bolt.fill")
                    .foregroundStyle(.green)
            } compactTrailing: {
                Text(ChargeFormat.soc(state.stateOfCharge) ?? ChargeFormat.energy(state.energyKwh))
                    .font(.caption.weight(.semibold))
                    .monospacedDigit()
                    .contentTransition(.numericText())
            } minimal: {
                if let soc = state.stateOfCharge {
                    Gauge(value: Double(soc), in: 0...100) {
                        Image(systemName: "bolt.fill")
                    }
                    .gaugeStyle(.accessoryCircularCapacity)
                    .tint(.green)
                } else {
                    Image(systemName: "bolt.fill")
                        .foregroundStyle(.green)
                }
            }
            .widgetURL(ChargeLink.session(attributes.transactionId).url)
            .keylineTint(.green)
        }
    }
}

private struct LockScreenView: View {
    let attributes: ChargingActivityAttributes
    let state: ChargingActivityAttributes.ContentState
    let isStale: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                Label(state.finished ? "Charge finished" : "Charging", systemImage: state.finished ? "checkmark.circle.fill" : "bolt.fill")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.green)
                Spacer()
                Text("\(attributes.stationName) · \(attributes.connectorId)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            HStack(alignment: .lastTextBaseline) {
                Text(ChargeFormat.energy(state.energyKwh))
                    .font(.largeTitle.weight(.semibold))
                    .contentTransition(.numericText())
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    if !state.finished {
                        Text(ChargeFormat.power(state.powerKw))
                            .font(.headline)
                    }
                    ElapsedLabel(attributes: attributes, state: state)
                        .font(.subheadline.monospacedDigit())
                        .foregroundStyle(.secondary)
                }
            }
            if let soc = state.stateOfCharge {
                Gauge(value: Double(soc), in: 0...100) {
                    EmptyView()
                } currentValueLabel: {
                    Text(ChargeFormat.soc(soc) ?? "")
                }
                .gaugeStyle(.accessoryLinearCapacity)
                .tint(.green)
            }
            HStack {
                if let price = ChargeFormat.price(state.price, currency: state.currency) {
                    Text(state.finished ? "Price \(price)" : "Estimated \(price)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                if isStale && !state.finished {
                    Text("Waiting for the station…")
                        .font(.caption)
                        .foregroundStyle(.orange)
                }
                Spacer()
                if !state.finished {
                    Button(intent: StopChargeIntent(sessionId: attributes.transactionId)) {
                        Label("Stop charging", systemImage: "stop.fill")
                            .font(.caption.weight(.semibold))
                    }
                    .tint(.red)
                }
            }
        }
    }
}

private struct ElapsedLabel: View {
    let attributes: ChargingActivityAttributes
    let state: ChargingActivityAttributes.ContentState

    var body: some View {
        if state.finished {
            Text(ChargeFormat.duration(seconds: state.durationSeconds))
        } else {
            Text(timerInterval: attributes.startDate...Date.distantFuture, countsDown: false)
        }
    }
}

extension ChargingActivityAttributes {
    fileprivate static let preview = ChargingActivityAttributes(
        transactionId: 1,
        stationId: "LYON-01",
        stationName: "Gare de Lyon",
        connectorId: 2,
        startedAt: Date.now.addingTimeInterval(-47 * 60).timeIntervalSince1970
    )
}

extension ChargingActivityAttributes.ContentState {
    fileprivate static let charging = Self(
        energyKwh: 18.4, powerKw: 22, stateOfCharge: 64, price: 6.12, currency: "EUR",
        durationSeconds: 2820, finished: false, stopReason: nil, updatedAt: nil
    )
    fileprivate static let finished = Self(
        energyKwh: 31.2, powerKw: nil, stateOfCharge: 88, price: 10.4, currency: "EUR",
        durationSeconds: 4980, finished: true, stopReason: "EVDisconnected", updatedAt: nil
    )
}

#Preview("Lock screen", as: .content, using: ChargingActivityAttributes.preview) {
    ChargingLiveActivity()
} contentStates: {
    ChargingActivityAttributes.ContentState.charging
    ChargingActivityAttributes.ContentState.finished
}

#Preview("Island", as: .dynamicIsland(.expanded), using: ChargingActivityAttributes.preview) {
    ChargingLiveActivity()
} contentStates: {
    ChargingActivityAttributes.ContentState.charging
}
