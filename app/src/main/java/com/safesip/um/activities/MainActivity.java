package com.safesip.um.activities;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.safesip.um.R;
import com.safesip.um.fragments.AlertsFragment;
import com.safesip.um.fragments.MapFragment;
import com.safesip.um.fragments.ProfileFragment;
import com.safesip.um.fragments.ReportFragment;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);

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

        // Set Default launcher Fragment on boot
        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(R.id.nav_map);
            loadFragment(new MapFragment());
        }
    }

    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }
}