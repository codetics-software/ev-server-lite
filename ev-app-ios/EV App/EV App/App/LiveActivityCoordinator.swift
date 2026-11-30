//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import ActivityKit
import Foundation

/// Mirrors the user's running charging sessions as Live Activities (lock screen and Dynamic Island).
///
/// - The app starts an activity for each session it sees and updates it while it runs.
/// - For a session started without the app (a badge at the station), the server starts the activity
///   with the push-to-start token this coordinator registers; the system then wakes the app, which
///   hands the new activity's own push token back to the server.
/// - While the app is suspended, the server pushes updates and ends the activity with the session.
final class LiveActivityCoordinator {
    private var observers: [String: Task<Void, Never>] = [:]
    private var pushTokens: [Int: String] = [:]
    private var lastStates: [String: ChargingActivityAttributes.ContentState] = [:]
    private var watchers: [Task<Void, Never>] = []
    private var startToken: String?
    private var registeredStartToken: String?

    private var environment: String {
        #if DEBUG
        "sandbox"
        #else
        "production"
        #endif
    }

    private var serverPushes: Bool {
        let model = AppModel.shared
        return model.server?.pushEnabled == true && !model.isDemo
    }

    /// Called once at launch, before any scene: also runs when the system wakes the app after a push start.
    func watch() {
        guard watchers.isEmpty else { return }
        watchers.append(Task { [weak self] in
            for await activity in Activity<ChargingActivityAttributes>.activityUpdates {
                self?.observe(activity)
            }
        })
        watchers.append(Task { [weak self] in
            for await data in Activity<ChargingActivityAttributes>.pushToStartTokenUpdates {
                self?.startToken = Self.hex(data)
                await self?.registerStartToken()
            }
        })
        Activity<ChargingActivityAttributes>.activities.forEach(observe)
    }

    /// Hands the push-to-start token to the server once the user is signed in.
    func registerStartToken() async {
        let model = AppModel.shared
        await model.bootstrap()
        guard let token = startToken, token != registeredStartToken, model.isSignedIn, serverPushes, let api = model.api else { return }
        do {
            try await api.registerLiveActivityStartToken(
                LiveActivityStartTokenInput(token: token, environment: environment, locale: AppLanguage.current)
            )
            registeredStartToken = token
        } catch {
            return
        }
    }

    func sync(sessions: [ChargingSessionResponse]) async {
        let model = AppModel.shared
        guard let principal = model.principal else { return }
        let mine = sessions.filter { $0.isActive && $0.userId == principal.id }
        var running: [Activity<ChargingActivityAttributes>] = []

        for activity in Activity<ChargingActivityAttributes>.activities {
            guard activity.activityState == .active || activity.activityState == .stale else { continue }
            if running.contains(where: { $0.attributes.transactionId == activity.attributes.transactionId }) {
                // The app and the server both started one for the same session: keep the first.
                await activity.end(nil, dismissalPolicy: .immediate)
                forget(activity)
            } else if let session = mine.first(where: { $0.id == activity.attributes.transactionId }) {
                running.append(activity)
                observe(activity)
                await update(activity, with: Self.state(for: session))
            } else {
                await finish(activity)
            }
        }

        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        for session in mine where !running.contains(where: { $0.attributes.transactionId == session.id }) {
            start(session, stationName: model.stations.station(id: session.stationId)?.name ?? session.stationId)
        }
    }

    func endAll() async {
        let api = AppModel.shared.api
        for (transaction, token) in pushTokens {
            try? await api?.unregisterLiveActivity(token: token)
            pushTokens[transaction] = nil
        }
        if let registeredStartToken {
            try? await api?.unregisterLiveActivityStartToken(token: registeredStartToken)
            self.registeredStartToken = nil
        }
        observers.values.forEach { $0.cancel() }
        observers = [:]
        lastStates = [:]
        for activity in Activity<ChargingActivityAttributes>.activities {
            await activity.end(nil, dismissalPolicy: .immediate)
        }
    }

    private func start(_ session: ChargingSessionResponse, stationName: String) {
        let attributes = ChargingActivityAttributes(
            transactionId: session.id,
            stationId: session.stationId,
            stationName: stationName,
            connectorId: session.connectorId,
            startedAt: session.startedAt.timeIntervalSince1970
        )
        do {
            let activity = try Activity.request(
                attributes: attributes,
                content: ActivityContent(state: Self.state(for: session), staleDate: .now + 600),
                pushType: serverPushes ? .token : nil
            )
            observe(activity)
        } catch {
            return
        }
    }

    private func update(_ activity: Activity<ChargingActivityAttributes>, with state: ChargingActivityAttributes.ContentState) async {
        var comparable = state
        comparable.updatedAt = nil
        guard lastStates[activity.id] != comparable else { return }
        lastStates[activity.id] = comparable
        await activity.update(ActivityContent(state: state, staleDate: .now + 600))
    }

    private func finish(_ activity: Activity<ChargingActivityAttributes>) async {
        var state = activity.content.state
        if let session = try? await AppModel.shared.api?.session(id: activity.attributes.transactionId) {
            state = Self.state(for: session)
        }
        state.finished = true
        state.powerKw = nil
        await activity.end(ActivityContent(state: state, staleDate: nil), dismissalPolicy: .after(.now + 30 * 60))
        forget(activity)
    }

    private func forget(_ activity: Activity<ChargingActivityAttributes>) {
        observers.removeValue(forKey: activity.id)?.cancel()
        lastStates[activity.id] = nil
        if pushTokens[activity.attributes.transactionId] == activity.pushToken.map(Self.hex) {
            pushTokens[activity.attributes.transactionId] = nil
        }
    }

    private func observe(_ activity: Activity<ChargingActivityAttributes>) {
        guard observers[activity.id] == nil else { return }
        let transaction = activity.attributes.transactionId
        observers[activity.id] = Task { [weak self] in
            for await data in activity.pushTokenUpdates {
                await self?.register(token: Self.hex(data), transaction: transaction)
            }
        }
    }

    private func register(token: String, transaction: Int) async {
        let model = AppModel.shared
        await model.bootstrap()
        guard pushTokens[transaction] != token, model.isSignedIn, let api = model.api else { return }
        do {
            try await api.registerLiveActivity(LiveActivityInput(transactionId: transaction, token: token, environment: environment))
            pushTokens[transaction] = token
        } catch {
            return
        }
    }

    nonisolated static func hex(_ data: Data) -> String {
        data.map { String(format: "%02x", $0) }.joined()
    }

    static func state(for session: ChargingSessionResponse) -> ChargingActivityAttributes.ContentState {
        ChargingActivityAttributes.ContentState(
            energyKwh: session.energyKwh,
            powerKw: session.isActive ? session.currentPowerKw : nil,
            stateOfCharge: session.stateOfCharge,
            price: session.price.map { NSDecimalNumber(decimal: $0).doubleValue },
            currency: session.currency,
            durationSeconds: session.durationSeconds,
            finished: !session.isActive,
            stopReason: session.stopReason,
            updatedAt: Date.now.timeIntervalSince1970
        )
    }
}
