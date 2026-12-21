# Google Maps API Key Security & Rotation Notice (Member 3)

> [!IMPORTANT]
> **Action Required for Member 3**: The previously hardcoded Google Maps API key has been removed from `AndroidManifest.xml` and successfully externalized into `local.properties` using Gradle manifest placeholders (`${MAPS_API_KEY}`). 

## Security Checklist
1. **Rotate API Key**: Please generate a new Google Maps API Key in the [Google Cloud Console](https://console.cloud.google.com/) to replace the exposed key (`AIzaSyB9i1a7GsdZ9roo51pEoaRY1yPEOkhdWt8`).
2. **Key Restrictions**: Ensure the new API key is strictly restricted to:
   - **Application restrictions**: Android apps with package name `com.safesip.um` and your authorized release/debug SHA-1 signing certificate fingerprints.
   - **API restrictions**: Restricted exclusively to **Maps SDK for Android** (and related Maps APIs needed by the app).
3. **Local Configuration**: Update your local `local.properties` file with the newly rotated key:
   ```properties
   MAPS_API_KEY=YOUR_NEW_ROTATED_API_KEY
   ```
   *Note: `local.properties` is gitignored and will never be committed to version control.*
