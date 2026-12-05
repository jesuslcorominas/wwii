import SwiftUI
import UIKit
import WwiiUi

/// Lets the shared UI decide the orientations: menus stay in portrait on phones, the game rotates.
class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        supportedInterfaceOrientationsFor window: UIWindow?
    ) -> UIInterfaceOrientationMask {
        OrientationPolicy.shared.portraitOnly ? .portrait : .allButUpsideDown
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
