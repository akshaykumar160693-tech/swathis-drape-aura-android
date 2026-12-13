# Swathi's Drape Aura — Firebase-integrated Android app

Native Kotlin + Jetpack Compose Android app with Firebase Authentication, Cloud Firestore, callable Cloud Functions, FCM topic notifications, and UPI manual verification.

## Implemented in this project

- **Admin sign-in:** Firebase email/password authentication. The app only unlocks admin tools when the signed-in Firebase user has the server-managed custom claim `admin: true`. There is no public admin-mode toggle.
- **Customer access:** Customers are signed in anonymously to obtain a private booking identity; no customer password is required.
- **Cloud data:** Service catalogue, prices, UPI ID, availability and booking status synchronize through Firestore listeners across phones.
- **Booking lock:** `createBooking` Cloud Function atomically checks and reserves the slot and calculates a minimum 20% advance. A slot cannot be double-booked by simultaneous customers.
- **Payment:** UPI intent opens a UPI app using the configured UPI ID. The customer enters the UTR/reference. No payment is claimed as automatically verified.
- **Admin review:** `reviewBooking` checks the admin claim and updates the booking. Approval confirms the booking; rejection releases the slot.
- **Notification:** New booking requests trigger an FCM topic notification for devices subscribed to `drape-aura-admin`.
- **Default service prices:** Bridal Draping ₹1,200; Madisar Draping ₹1,500; Bridesmaid Draping ₹600; Pre-pleated Saree Draping ₹500; Pressed Pleats ₹500; Fluffy Pleats ₹800.
- **Default UPI ID:** `rishir.santhosh@okicici`.

## Required one-time Firebase setup (cannot be completed without your Firebase project access)

1. Create a Firebase project at https://console.firebase.google.com/ and register an Android app with package name `com.swathisdrapeaura.app`.
2. Download that project's `google-services.json` and place it at `app/google-services.json` (same folder as `app/build.gradle.kts`). Do not share service-account private keys in the app or commit them to a public repository.
3. In Firebase Authentication, enable **Email/Password** and **Anonymous** providers. Create Swathi's admin user with **rishir.santhosh@gmail.com** and a strong password. The email is prefilled on the app sign-in screen; you must still create the account in Firebase Authentication and grant its admin claim.
4. Create the Firestore database in production mode. Deploy the included rules: `firebase deploy --only firestore:rules`.
5. From `firebase/functions`, run `npm install`, then `npm run build`; from the project root deploy functions with `firebase deploy --only functions`.
6. Set the admin custom claim from a trusted machine with Firebase Admin SDK credentials. Find the new user's UID in Authentication, then run:
   `GOOGLE_APPLICATION_CREDENTIALS=/secure/path/service-account.json node firebase/scripts/set-admin-claim.mjs FIREBASE_USER_UID`
   The script uses the Admin SDK and must never run in the Android app. Swathi must sign out and sign back in after the claim is set.
7. Seed initial services and settings from a trusted environment. After `npm run build`, run `node firebase/functions/lib/seed.js` with Application Default Credentials and the correct Firebase project selected. This preserves existing service prices when rerun.
8. Build the Android app in Android Studio. Firebase Functions are configured for `asia-south1`.

## Important operational notes

- This repository contains the Firebase integration code and rules, but it is **not connected to a live Firebase project** until you add `app/google-services.json`, deploy the rules/functions, seed the database, and create/grant Swathi's admin account.
- The Cloud Function's 20% advance is a booking deposit amount. The app does not verify UPI settlement; Swathi must compare the UTR against the bank/UPI app before approving. Never approve based only on a screenshot.
- Rejected bookings release the held slot. Pending bookings hold the slot until reviewed. Add an expiry policy/automated cleanup before broad public rollout if pending payments should time out.
- FCM topic notifications require notification permission on Android 13+; notification display behavior depends on device/app state. Firestore live updates remain the source of truth.
- Firestore rules intentionally deny all direct client writes to bookings. Booking creation and review must go through the callable Cloud Functions.
- Admin custom claims are security-sensitive. Keep the service-account key private and grant the claim only to Swathi's account.
- The customer booking screen displays booking records for the signed-in anonymous identity. If the customer clears app data or changes phones, that anonymous identity is lost; production customer account recovery (OTP/phone auth) should be added before a public launch.

## Visual design — 4.0.0

- Premium Material 3 landing page with a deep plum/champagne palette, editorial hero, soft ivory surfaces, elevated cards and Material icons.
- Five-card horizontal gallery carousel that advances automatically every 5 seconds.
- Reusable, parameterized December offer banner: “DECEMBER DHAMAKA OFFER”, “PLEATS UPTO 15% OFF”, valid till January 15, 2027.
- Three compact price cards: Normal Saree Prepleat ₹500, Fluffy Pleat ₹800 and Madisar ₹1,500. Admin pricing remains editable in the studio dashboard.
- Full-width booking call-to-action opens a white Material 3 modal bottom sheet with 28dp rounded top corners, dimmed scrim, slide-up motion, swipe/back dismissal, close icon, customer fields, live available-slot chips and a full-width blue payment CTA.
- Booking continues to use the existing UPI advance and manual UTR verification flow.

**Photo note:** The files supplied with this project did not include five Swathi's Drape Aura saree-work photographs. The carousel currently uses branded visual placeholders and clearly marks the five photo positions; replace these with original studio photos before publishing the app. Do not present the placeholders as customer work.

## Project details

- Package: `com.swathisdrapeaura.app`
- Minimum Android: 7.0 (API 24)
- Target SDK: 35
- App version: 4.0.0


## Build toolchain fix (JVM target mismatch)

The Android module pins the Kotlin JVM toolchain and Java source/target compatibility to **17**. This prevents the mismatch seen when the Codespaces host runs a newer JDK (for example JDK 22/25) while Java compilation remains at 1.8. Use JDK 17 for the build environment as well. In Codespaces, check `java -version`; if the workspace is not using JDK 17, switch the Java runtime to 17, then run `gradle --stop` followed by `gradle --no-daemon clean assembleDebug`. Do not set `sdk.dir` to a guessed path: use the actual Android SDK directory printed by `echo "$ANDROID_HOME"` or `echo "$ANDROID_SDK_ROOT"`.
