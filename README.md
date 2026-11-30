# Attendants (মওজুদ / موجود) — KMP Company Attendance Mobile App

**Kotlin Multiplatform (KMP) + Compose Multiplatform** mobile application for **Android & iOS**, modeled after the Arab/GCC **Mawjood (موجود)** attendance & HR platform.

## Key Capabilities
- **Single App, Role-Based Modes:** Seamless **Employee Mode** & **Admin Control Center** (Super Admin, HR Admin, Department Manager, Employee).
- **Trilingual + RTL:** Full **বাংলা (Bangla)**, **العربية (Arabic RTL)**, and **English** UI with Light & Dark themes.
- **Biometric & Anti-Proxy Attendance:** Native Android `BiometricPrompt` & iOS `LAContext` (Face ID / Fingerprint / PIN), GPS Geofencing with Haversine distance & Mock/Fake-GPS anti-fraud guard, Device Binding, Break Tracking, Live Duty Timer, and Offline Sync Queue.
- **Requests & Approvals:** Annual/Sick/Casual/Unpaid Leave, Short Permission (**استئذان**), Work Mission (**مهام عمل**), Missed Punch Correction, and Expense Claims with 1-tap approval.
- **Expanded Admin Control Center:** Live Workforce Dashboard, Multi-Branch Geofence Manager, Iqama/Passport/Visa/Health Card **60/30/7-day Expiry Alerts**, Field Task Assignment, Salafa (Advance) Installments, Automated Payroll + **WPS Excel/CSV Export**, **Digital PDF Payslip**, GCC **End-of-Service Benefit (EOSB / Gratuity)** Calculator, Company Assets, Digital HR Letters (Warning / NOC / Salary Certificate), Multi-Channel Notice Broadcast (Push / WhatsApp / SMS), and Immutable Audit Log.

## Demo Login Credentials (or use 1-Tap Demo Cards)
| Role | Code | PIN |
| :--- | :--- | :--- |
| Super Admin (Tariq Al-Harbi) | `ADM001` | `1234` |
| Employee / Field Supervisor (Rafiqul Islam) | `EMP101` | `1111` |
| HR Manager (Nadia Al-Qahtani) | `HR002` | `2222` |
| Fleet Manager (Kamrul Hasan) | `MGR003` | `3333` |

## Build & Run

### Android (Windows / macOS / Linux — requires JDK 21)
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
.\gradlew.bat :composeApp:testDebugUnitTest
.\gradlew.bat :composeApp:assembleDebug
```
Debug APK output: `composeApp/build/outputs/apk/debug/composeApp-debug.apk`

### iOS (macOS + Xcode or GitHub Actions `macos-15`)
```bash
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64
```
Then generate the Xcode project with XcodeGen and run it:
```bash
brew install xcodegen
cd iosApp && xcodegen generate && open iosApp.xcodeproj
```
Or trigger `.github/workflows/build-kmp.yml` (builds the iOS app on `macos-15`).

## Modules
- `shared/` — domain models, attendance/payroll engine, sync commands + reducer, API contract (Android, iOS, JVM)
- `composeApp/` — Compose Multiplatform mobile app
- `server/` — Ktor backend (auth, device binding, command-based sync)

## Backend server & sync
```powershell
.\gradlew.bat :server:run      # http://localhost:8080 (PORT / DATA_FILE env vars)
```
On the login screen, enter the server address (emulator: `http://10.0.2.2:8080`). Leave it blank for demo mode.
Every change is a command applied locally (works offline), queued on the device, and pushed to the server,
which re-validates permissions and applies it with the same shared reducer. PINs are PBKDF2-hashed on the server,
employees only receive their own data, and retries are idempotent. HTTP is allowed for local testing only — use HTTPS in production.

## Data persistence
All data is saved on-device (Android SharedPreferences / iOS NSUserDefaults, JSON snapshot) and survives app restarts.
In demo mode, admins can restore the demo company from **Governance → Reset all data**.

## Project status & roadmap
See [PROJECT_STATUS.md](PROJECT_STATUS.md) (folder map, completed features, remaining work).
