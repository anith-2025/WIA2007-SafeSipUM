# Google Maps API Key Security & Rotation Notice (Member 3)

> [!IMPORTANT]
> **Action Required for Member 3**: The previously hardcoded Google Maps API key has been removed from `AndroidManifest.xml` and successfully externalized into `local.properties` using Gradle manifest placeholders (`${MAPS_API_KEY}`). 

## Security Checklist
1. **Rotate API Key**: The old API key (`[REDACTED - old key deleted and rotated]`) has been deleted from the Google Cloud Console and replaced.
2. **Key Restrictions**: Ensure the new API key is strictly restricted to:
   - **Application restrictions**: Restricted to **Maps SDK for Android** (Android package name `com.safesip.um` and authorized debug/release SHA-1 fingerprint signing certificates). Note: SHA-1 fingerprint restrictions can be updated once all teammates' debug SHA-1 signing fingerprints are collected.
   - **API restrictions**: Restricted exclusively to **Maps SDK for Android**.
3. **Local Configuration**: Update your local `local.properties` file with the newly rotated key:
   ```properties
   MAPS_API_KEY=YOUR_NEW_ROTATED_API_KEY
   ```
   *Note: `local.properties` is gitignored and will never be committed to version control.*
