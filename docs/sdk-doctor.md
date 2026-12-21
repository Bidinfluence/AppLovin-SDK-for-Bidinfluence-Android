# Bidinfluence adapter doctor

Source and release checks for the AppLovin MAX adapter.

```bash
python3 scripts/sdk_doctor.py --repo . --strict
./gradlew sdkDoctor
./gradlew sdkDoctorRelease -PskipSigning=true
```

The doctor verifies adapter sources, the vendored `sdk/` module, version **1.0.0**, Maven group `com.bidinfluence`, and staged adapter AARs.
