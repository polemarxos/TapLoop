<p align="center"><img src="docs/icon.png" width="128" alt="TapLoop"></p>

# TapLoop

Auto clicker για Android: πατάει και σέρνει μόνο του στα σημεία που ορίζεις, σε όποια εφαρμογή θέλεις.

**[Λήψη: TapLoop.apk](https://github.com/polemarxos/TapLoop/releases/latest/download/TapLoop.apk)** · Android 10 ή νεότερο · χωρίς root

<p><img src="store/screenshots/el/1.png" width="24%" alt="Η πλωτή μπάρα και τα σημεία"> <img src="store/screenshots/el/2.png" width="24%" alt="Χρόνοι και επανάληψη"> <img src="store/screenshots/el/3.png" width="24%" alt="Σε λειτουργία"> <img src="store/screenshots/el/4.png" width="24%" alt="Τα σενάριά σου"></p>

- Όσα σημεία θέλεις, με σειρά: πάτημα, παρατεταμένο πάτημα, σύρσιμο
- Δικός του χρόνος σε κάθε σημείο, από 1 ms
- Μέχρι να το σταματήσεις, για ορισμένες φορές ή για ορισμένο χρόνο. Αλλάζει και πάνω από την άλλη εφαρμογή, με ένα πάτημα στο σημείο
- Σταματά από την πλωτή μπάρα, με κουμπί έντασης, όταν σβήσει ή όταν γυρίσει η οθόνη
- Δεν διαβάζει την οθόνη. Μπαίνει στο internet μόνο για να βρει τις δικές του ενημερώσεις
- Ελληνικά και αγγλικά, φωτεινό και σκούρο θέμα

### Αν είναι γκρι στην Προσβασιμότητα

Το Android κλειδώνει την άδεια σε εφαρμογές που εγκαθίστανται από αρχείο APK («Ελέγχεται από τη Ρύθμιση με περιορισμό»). Ξεκλειδώνει έτσι:

1. Στις «Ληφθείσες εφαρμογές» πάτα πάνω στο γκρι TapLoop και κλείσε το μήνυμα που βγαίνει.
2. Άνοιξε τις «Πληροφορίες εφαρμογής» του TapLoop.
3. Πάτα ⋮ πάνω δεξιά και μετά «Να επιτρέπονται οι περιορισμένες ρυθμίσεις». Αν δεν υπάρχει ⋮, κοίτα στο κάτω μέρος της σελίδας.
4. Γύρνα στις «Ληφθείσες εφαρμογές» και ενεργοποίησε το TapLoop.

---

## English

An auto clicker for Android: it taps and swipes by itself at the points you choose, in any app.

**[Download: TapLoop.apk](https://github.com/polemarxos/TapLoop/releases/latest/download/TapLoop.apk)** · Android 10 or newer · no root

<p><img src="store/screenshots/1.png" width="24%" alt="The floating panel and the points"> <img src="store/screenshots/2.png" width="24%" alt="Times and repeat"> <img src="store/screenshots/3.png" width="24%" alt="Running"> <img src="store/screenshots/4.png" width="24%" alt="Your clickers"></p>

- Any number of points, in order: tap, long press, swipe
- Own times for every point, from 1 ms
- Until you stop it, a number of times or for some time. Tap a point to change it, without leaving the other app
- Stops with the floating panel, a volume key, when the screen turns off or when it is rotated
- Cannot read the screen. Uses the internet only to look for its own updates

### If it is grey in Accessibility

Android locks the permission for apps installed from an APK file (“Controlled by Restricted Setting”). To unlock it: tap the grey TapLoop in “Downloaded apps” and close the message, open its “App info”, tap ⋮ at the top right and then “Allow restricted settings”, go back and turn TapLoop on.

## Build

`./gradlew testDebugUnitTest assembleRelease` · pictures of all screens: `./gradlew testDebugUnitTest -Pscreenshots` → `app/build/layout` and `store/screenshots`

The signing key is not in the repository. Releases need the secrets `ANDROID_KEYSTORE` (base64) and `ANDROID_KEYSTORE_PASSWORD`; without them the APK is a test copy.
