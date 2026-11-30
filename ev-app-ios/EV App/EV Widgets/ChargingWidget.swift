//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import SwiftUI
import WidgetKit

nonisolated struct ChargingEntry: TimelineEntry {
    let date: Date
    let snapshot: ChargingSnapshot
}

nonisolated struct ChargingProvider: TimelineProvider {
    func placeholder(in context: Context) -> ChargingEntry {
        ChargingEntry(date: .now, snapshot: .sample)
    }

    func getSnapshot(in context: Context, completion: @escaping (ChargingEntry) -> Void) {
        let snapshot = context.isPreview ? .sample : (SharedContainer.load() ?? .signedOut)
        completion(ChargingEntry(date: .now, snapshot: snapshot))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<ChargingEntry>) -> Void) {
        let snapshot = SharedContainer.load() ?? .signedOut
        let next: Date = snapshot.status == .charging ? .now + 15 * 60 : .now + 60 * 60
        completion(Timeline(entries: [ChargingEntry(date: .now, snapshot: snapshot)], policy: .after(next)))
    }
}

struct ChargingWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "fr.codetics.evapp.charging", provider: ChargingProvider()) { entry in
            ChargingWidgetView(snapshot: entry.snapshot)
                .containerBackground(.fill.tertiary, for: .widget)
                .widgetURL(entry.snapshot.link.url)
        }
        .configurationDisplayName("Charging")
        .description("Follow your charge and start a new one in a tap.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

struct ChargingWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let snapshot: ChargingSnapshot

    var body: some View {
        switch family {
        case .accessoryCircular: circular
        case .accessoryRectangular: rectangular
        case .accessoryInline: inline
        case .systemMedium: medium
        default: small
        }
    }

    @ViewBuilder
    private var small: some View {
        switch snapshot.status {
        case .charging:
            VStack(alignment: .leading, spacing: 4) {
                ChargingBadge()
                Spacer(minLength: 0)
                Text(ChargeFormat.energy(snapshot.energyKwh))
                    .font(.title2.weight(.semibold))
                    .minimumScaleFactor(0.6)
                    .contentTransition(.numericText())
                Text(ChargeFormat.power(snapshot.powerKw))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                if let startedAt = snapshot.startedAt {
                    ElapsedText(since: startedAt)
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(.secondary)
                }
                if let soc = snapshot.stateOfCharge {
                    ProgressView(value: Double(soc), total: 100)
                        .tint(.green)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        case .idle:
            IdleView(compact: true)
        case .signedOut:
            SignedOutView()
        }
    }

    @ViewBuilder
    private var medium: some View {
        switch snapshot.status {
        case .charging:
            HStack(alignment: .top, spacing: 16) {
                VStack(alignment: .leading, spacing: 4) {
                    ChargingBadge()
                    Text(snapshot.stationName ?? "")
                        .font(.headline)
                        .lineLimit(1)
                    if let connector = snapshot.connectorId {
                        Text("Connector \(connector)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 0)
                    Text("Updated \(snapshot.updatedAt, style: .relative) ago")
                        .font(.caption2)
                        .foregroundStyle(.tertiary)
                }
                Spacer(minLength: 0)
                VStack(alignment: .trailing, spacing: 4) {
                    Text(ChargeFormat.energy(snapshot.energyKwh))
                        .font(.title.weight(.semibold))
                        .minimumScaleFactor(0.6)
                    Text(ChargeFormat.power(snapshot.powerKw))
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    if let startedAt = snapshot.startedAt {
                        ElapsedText(since: startedAt)
                            .font(.subheadline.monospacedDigit())
                            .foregroundStyle(.secondary)
                    }
                    if let price = ChargeFormat.price(snapshot.price, currency: snapshot.currency) {
                        Text(price)
                            .font(.subheadline)
                    }
                    if let soc = snapshot.stateOfCharge {
                        Gauge(value: Double(soc), in: 0...100) {
                            EmptyView()
                        } currentValueLabel: {
                            Text(ChargeFormat.soc(soc) ?? "")
                        }
                        .gaugeStyle(.accessoryLinearCapacity)
                        .tint(.green)
                        .frame(maxWidth: 120)
                    }
                }
            }
        case .idle:
            IdleView(compact: false)
        case .signedOut:
            SignedOutView()
        }
    }

    @ViewBuilder
    private var circular: some View {
        if snapshot.status == .charging {
            if let soc = snapshot.stateOfCharge {
                Gauge(value: Double(soc), in: 0...100) {
                    Image(systemName: "bolt.fill")
                } currentValueLabel: {
                    Text("\(soc)")
                }
                .gaugeStyle(.accessoryCircularCapacity)
            } else {
                ZStack {
                    AccessoryWidgetBackground()
                    VStack(spacing: 0) {
                        Image(systemName: "bolt.fill")
                        Text(snapshot.energyKwh.map { $0.formatted(.number.precision(.fractionLength(0...1))) } ?? "—")
                            .font(.caption.weight(.semibold))
                            .minimumScaleFactor(0.6)
                    }
                }
            }
        } else {
            ZStack {
                AccessoryWidgetBackground()
                Image(systemName: "ev.charger")
                    .font(.title3)
            }
        }
    }

    @ViewBuilder
    private var rectangular: some View {
        switch snapshot.status {
        case .charging:
            VStack(alignment: .leading, spacing: 1) {
                Label("Charging", systemImage: "bolt.fill")
                    .font(.headline)
                    .widgetAccentable()
                Text("\(ChargeFormat.energy(snapshot.energyKwh)) · \(ChargeFormat.power(snapshot.powerKw))")
                if let startedAt = snapshot.startedAt {
                    ElapsedText(since: startedAt)
                        .monospacedDigit()
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        case .idle:
            VStack(alignment: .leading) {
                Label("No charge", systemImage: "ev.charger")
                    .font(.headline)
                    .widgetAccentable()
                Text("Tap to start charging")
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        case .signedOut:
            Label("Sign in to charge", systemImage: "person.crop.circle")
        }
    }

    @ViewBuilder
    private var inline: some View {
        if snapshot.status == .charging {
            Label("\(ChargeFormat.energy(snapshot.energyKwh)) · \(ChargeFormat.power(snapshot.powerKw))", systemImage: "bolt.fill")
        } else {
            Label("No charge in progress", systemImage: "ev.charger")
        }
    }
}

private struct ChargingBadge: View {
    var body: some View {
        Label("Charging", systemImage: "bolt.fill")
            .font(.caption.weight(.semibold))
            .foregroundStyle(.green)
            .symbolEffect(.pulse, options: .repeating)
    }
}

private struct ElapsedText: View {
    let since: Date

    var body: some View {
        Text(timerInterval: since...Date.distantFuture, countsDown: false)
    }
}

private struct IdleView: View {
    let compact: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: "ev.charger.fill")
                .font(.title2)
                .foregroundStyle(.tint)
            Spacer(minLength: 0)
            Text("No charge in progress")
                .font(compact ? .subheadline.weight(.semibold) : .headline)
            Text("Tap to start charging")
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }
}

private struct SignedOutView: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: "person.crop.circle.badge.exclamationmark")
                .font(.title2)
                .foregroundStyle(.secondary)
            Spacer(minLength: 0)
            Text("Sign in to follow your charges")
                .font(.subheadline.weight(.semibold))
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }
}

extension ChargingSnapshot {
    var link: ChargeLink {
        if status == .charging, let transactionId { return .session(transactionId) }
        return .charge
    }

    nonisolated static let sample = ChargingSnapshot(
        status: .charging,
        transactionId: 1,
        stationName: "Gare de Lyon",
        connectorId: 2,
        startedAt: .now - 47 * 60,
        energyKwh: 18.4,
        powerKw: 22,
        stateOfCharge: 64,
        price: 6.12,
        currency: "EUR",
        updatedAt: .now
    )
}

#Preview(as: .systemSmall) {
    ChargingWidget()
} timeline: {
    ChargingEntry(date: .now, snapshot: .sample)
    ChargingEntry(date: .now, snapshot: ChargingSnapshot(status: .idle, updatedAt: .now))
}

#Preview(as: .systemMedium) {
    ChargingWidget()
} timeline: {
    ChargingEntry(date: .now, snapshot: .sample)
}
