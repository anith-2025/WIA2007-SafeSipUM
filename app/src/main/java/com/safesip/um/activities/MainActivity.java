
package com.safesip.um.activities;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.safesip.um.R;
import com.safesip.um.fragments.AlertsFragment;
import com.safesip.um.fragments.MapFragment;
import com.safesip.um.fragments.ProfileFragment;
import com.safesip.um.fragments.ReportFragment;
import com.safesip.um.utils.SessionManager;

public class MainActivity extends AppCompatActivity {

    private SessionManager sessionManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        sessionManager = new SessionManager(this);

        // Prevent unauthenticated access
        if (!sessionManager.isLoggedIn()) {
            redirectToLogin();
            return;
        }

        setContentView(R.layout.activity_main);

        BottomNavigationView bottomNav =
                findViewById(R.id.bottom_navigation);

        bottomNav.setOnItemSelectedListener(item -> {

            int id = item.getItemId();
            Fragment selected;

            if (id == R.id.nav_map) {
                selected = new MapFragment();

            } else if (id == R.id.nav_report) {
                selected = new ReportFragment();

            } else if (id == R.id.nav_updates) {
                selected = new AlertsFragment();

            } else if (id == R.id.nav_profile) {
                selected = new ProfileFragment();

            } else {
                return false;
            }

            loadFragment(selected);
            return true;
        });

        // Set the map as the default screen
        if (savedInstanceState == null) {

            if (bottomNav.getSelectedItemId() == R.id.nav_map) {
                loadFragment(new MapFragment());
            } else {
                bottomNav.setSelectedItemId(R.id.nav_map);
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();

        // Recheck authentication when returning to the app
        if (sessionManager != null &&
                !sessionManager.isLoggedIn() &&
                !isFinishing()) {

            redirectToLogin();
        }
    }

    private void redirectToLogin() {

        sessionManager.clearSession();

        Intent intent = new Intent(
                MainActivity.this,
                LoginActivity.class
        );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK |
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);
        finish();
    }

    private void loadFragment(Fragment fragment) {

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }
}
