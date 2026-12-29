
package com.safesip.um.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.safesip.um.models.UserProfile;

public class SessionManager {

    private static final String PREF_NAME = "SafeSipSession";
    private static final String KEY_USER_ID = "userId";
    private static final String KEY_NAME = "userName";
    private static final String KEY_EMAIL = "userEmail";
    private static final String KEY_ROLE = "userRole";
    private static final String KEY_LOCATION = "campusLocation";
    private static final String KEY_REPORTS = "reportsSubmitted";

    private final SharedPreferences prefs;
    private final FirebaseAuth auth;

    public SessionManager(Context context) {
        prefs = context.getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
        );

        auth = FirebaseAuth.getInstance();
    }

    // Save the authenticated user's profile locally
    public void saveUserSession(UserProfile user) {

        FirebaseUser firebaseUser = auth.getCurrentUser();

        if (firebaseUser == null || user == null) {
            return;
        }

        prefs.edit()
                .putString(KEY_USER_ID, firebaseUser.getUid())
                .putString(KEY_NAME, user.getName())
                .putString(KEY_EMAIL, user.getEmail())
                .putString(KEY_ROLE, user.getRole())
                .putString(KEY_LOCATION, user.getCampusLocation())
                .putInt(KEY_REPORTS, user.getReportsSubmitted())
                .apply();
    }

    // Retrieve the cached user profile
    public UserProfile getUserProfile() {

        FirebaseUser firebaseUser = auth.getCurrentUser();

        if (firebaseUser == null) {
            return null;
        }

        String cachedUserId = prefs.getString(KEY_USER_ID, "");

        // Prevent access to another user's cached profile
        if (!firebaseUser.getUid().equals(cachedUserId)) {
            return null;
        }

        return new UserProfile(
                prefs.getString(KEY_NAME, "UM Student"),
                prefs.getString(KEY_EMAIL, firebaseUser.getEmail()),
                prefs.getString(KEY_ROLE, "STUDENT_STAFF"),
                prefs.getString(KEY_LOCATION, "FSKTM, Universiti Malaya"),
                prefs.getInt(KEY_REPORTS, 0)
        );
    }

    // Check the actual Firebase authentication session
    public boolean isLoggedIn() {
        return auth.getCurrentUser() != null;
    }

    // Retrieve the authenticated user's unique ID
    public String getCurrentUserId() {

        FirebaseUser user = auth.getCurrentUser();

        return user == null ? null : user.getUid();
    }

    // Check the cached user role for UI purposes
    public boolean isAdmin() {

        UserProfile profile = getUserProfile();

        return profile != null && profile.isAdmin();
    }

    // Clear only the local profile cache
    public void clearLocalCache() {
        prefs.edit().clear().apply();
    }

    // Sign out from Firebase and clear local data
    public void clearSession() {
        auth.signOut();
        clearLocalCache();
    }
}
