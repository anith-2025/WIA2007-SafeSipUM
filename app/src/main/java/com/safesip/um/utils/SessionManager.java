package com.safesip.um.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.safesip.um.models.UserProfile;

public class SessionManager {

    private static final String PREF_NAME = "SafeSipSession";
    private static final String KEY_LOGGED_IN = "isLoggedIn";
    private static final String KEY_NAME = "userName";
    private static final String KEY_EMAIL = "userEmail";
    private static final String KEY_ROLE = "userRole";
    private static final String KEY_LOCATION = "campusLocation";
    private static final String KEY_REPORTS = "reportsSubmitted";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveUserSession(UserProfile user) {
        prefs.edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putString(KEY_NAME, user.getName())
                .putString(KEY_EMAIL, user.getEmail())
                .putString(KEY_ROLE, user.getRole())
                .putString(KEY_LOCATION, user.getCampusLocation())
                .putInt(KEY_REPORTS, user.getReportsSubmitted())
                .apply();
    }

    public UserProfile getUserProfile() {
        return new UserProfile(
                prefs.getString(KEY_NAME, "UM Student"),
                prefs.getString(KEY_EMAIL, "student@siswa.um.edu.my"),
                prefs.getString(KEY_ROLE, "STUDENT_STAFF"),
                prefs.getString(KEY_LOCATION, "FSKTM, Universiti Malaya"),
                prefs.getInt(KEY_REPORTS, 0)
        );
    }

    public boolean isLoggedIn() {
        return prefs.getBoolean(KEY_LOGGED_IN, false);
    }

    public void clearSession() {
        prefs.edit().clear().apply();
    }
}