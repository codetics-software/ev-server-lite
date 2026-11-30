//
//  EV Supervision Lite — built by Kevin Vavelin, Codetics
//  https://codetics.fr
//  Copyright (c) 2026 Kevin Vavelin, Codetics
//  SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0
//

import SwiftUI
import WidgetKit

@main
struct EVWidgetsBundle: WidgetBundle {
    var body: some Widget {
        ChargingWidget()
        ChargingLiveActivity()
    }
}
