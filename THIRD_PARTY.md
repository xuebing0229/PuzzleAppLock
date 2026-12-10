# Third-party components
- WinEventHook 0.3.6 (Unlicense), https://github.com/OpenByteDev/WinEventHook — used directly via NuGet.
- iammert/AppLocker (Apache-2.0), https://github.com/iammert/AppLocker — foreground query algorithm adapted from app/src/main/java/com/momentolabs/app/security/applocker/service/stateprovider/AppForegroundObservable.kt; overlay mechanism based on OverlayViewLayoutParams.kt and AppLockerService.kt. Modified to use Handler, 250 ms interval, opt-in app selection, no forced restart, no database/RxJava/Dagger. See licenses/AppLocker.txt. 
- Android SDK and WPF/.NET platform APIs, Gradle and Kotlin build tools. Build-time dependencies are not bundled as application features. 

- NSIS 3.12 and Modern UI 2: standard installer/uninstaller, open-source commercial use permitted. https://nsis.sourceforge.io/License
