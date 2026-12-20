
package com.safesip.um.activities;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.safesip.um.R;
import com.safesip.um.models.UserProfile;
import com.safesip.um.repositories.AuthRepository;
import com.safesip.um.utils.SessionManager;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText etLoginEmail;
    private TextInputEditText etLoginPassword;
    private ImageView ivTogglePassword;
    private ImageView ivLoginMascot;
    private MaterialButton btnLogin;
    private MaterialButton btnGoToRegister;

    private AuthRepository authRepository;
    private SessionManager sessionManager;

    private boolean isPasswordVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        authRepository = new AuthRepository();
        sessionManager = new SessionManager(this);

        etLoginEmail = findViewById(R.id.etLoginEmail);
        etLoginPassword = findViewById(R.id.etLoginPassword);
        ivTogglePassword = findViewById(R.id.ivTogglePassword);
        ivLoginMascot = findViewById(R.id.ivLoginMascot);
        btnLogin = findViewById(R.id.btnLogin);
        btnGoToRegister = findViewById(R.id.btnGoToRegister);

        if (etLoginPassword != null) {
            etLoginPassword.setSoundEffectsEnabled(false);
        }

        if (ivTogglePassword != null && etLoginPassword != null) {
            ivTogglePassword.setSoundEffectsEnabled(false);
            ivTogglePassword.setAlpha(0.75f);
            ivTogglePassword.setOnClickListener(
                    v -> togglePasswordVisibility()
            );
        }

        if (ivLoginMascot != null) {
            ivLoginMascot.setOnClickListener(
                    v -> animateMascotBounce(v)
            );
        }

        if (btnLogin != null) {
            btnLogin.setOnClickListener(v -> {
                animateButtonPress(v);

                String email = etLoginEmail != null
                        && etLoginEmail.getText() != null
                        ? etLoginEmail.getText().toString().trim()
                        : "";

                String password = etLoginPassword != null
                        && etLoginPassword.getText() != null
                        ? etLoginPassword.getText().toString()
                        : "";

                // Validate email
                if (TextUtils.isEmpty(email)) {
                    Toast.makeText(
                            this,
                            "Please enter your email",
                            Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    if (etLoginEmail != null) {
                        etLoginEmail.setError(
                                "Please enter a valid email address"
                        );
                    }
                    return;
                }

                // Validate password
                if (TextUtils.isEmpty(password)) {
                    Toast.makeText(
                            this,
                            "Please enter your password",
                            Toast.LENGTH_SHORT
                    ).show();
                    return;
                }

                // Prevent duplicate login requests
                setLoading(true, "Signing in...");

                // Authenticate through Firebase
                authRepository.login(
                        email,
                        password,
                        new AuthRepository.AuthCallback() {

                            @Override
                            public void onSuccess(UserProfile profile) {

                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }

                                sessionManager.saveUserSession(profile);

                                Toast.makeText(
                                        LoginActivity.this,
                                        "Welcome back, "
                                                + profile.getName() + "!",
                                        Toast.LENGTH_SHORT
                                ).show();

                                openMainActivity();
                            }

                            @Override
                            public void onFailure(String errorMessage) {

                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }

                                setLoading(false, "Login");

                                Toast.makeText(
                                        LoginActivity.this,
                                        errorMessage != null
                                                ? errorMessage
                                                : "Login failed. Please try again.",
                                        Toast.LENGTH_LONG
                                ).show();
                            }
                        }
                );
            });
        }

        if (btnGoToRegister != null) {
            btnGoToRegister.setOnClickListener(v -> {
                animateButtonPress(v);

                startActivity(
                        new Intent(
                                LoginActivity.this,
                                RegisterActivity.class
                        )
                );
            });
        }

        // Restore an existing Firebase login session
        restoreSession();
    }

    private void restoreSession() {

        if (!authRepository.isLoggedIn()) {
            sessionManager.clearSession();
            return;
        }

        setLoading(true, "Checking session...");

        authRepository.getCurrentProfile(
                new AuthRepository.AuthCallback() {

                    @Override
                    public void onSuccess(UserProfile profile) {

                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        sessionManager.saveUserSession(profile);
                        openMainActivity();
                    }

                    @Override
                    public void onFailure(String errorMessage) {

                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        authRepository.logout();
                        sessionManager.clearSession();

                        setLoading(false, "Login");

                        Toast.makeText(
                                LoginActivity.this,
                                "Please sign in again.",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
        );
    }

    private void setLoading(boolean loading, String buttonText) {

        if (btnLogin != null) {
            btnLogin.setEnabled(!loading);
            btnLogin.setText(buttonText);
        }

        if (btnGoToRegister != null) {
            btnGoToRegister.setEnabled(!loading);
        }

        if (etLoginEmail != null) {
            etLoginEmail.setEnabled(!loading);
        }

        if (etLoginPassword != null) {
            etLoginPassword.setEnabled(!loading);
        }
    }

    private void openMainActivity() {

        Intent intent = new Intent(
                LoginActivity.this,
                MainActivity.class
        );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK |
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);
        finish();
    }

    private void togglePasswordVisibility() {
        if (etLoginPassword == null || ivTogglePassword == null) return;

        Typeface currentTypeface = etLoginPassword.getTypeface();
        int cursorPos = etLoginPassword.getSelectionEnd();

        if (isPasswordVisible) {
            etLoginPassword.setInputType(
                    InputType.TYPE_CLASS_TEXT |
                            InputType.TYPE_TEXT_VARIATION_PASSWORD
            );

            ivTogglePassword.setAlpha(0.75f);
            isPasswordVisible = false;

        } else {
            etLoginPassword.setInputType(
                    InputType.TYPE_CLASS_TEXT |
                            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            );

            ivTogglePassword.setAlpha(1.0f);
            isPasswordVisible = true;
        }

        etLoginPassword.setSoundEffectsEnabled(false);

        if (currentTypeface != null) {
            etLoginPassword.setTypeface(currentTypeface);
        }

        if (cursorPos >= 0 && cursorPos <= etLoginPassword.length()) {
            etLoginPassword.setSelection(cursorPos);
        }
    }

    private void animateButtonPress(View v) {
        v.animate().scaleX(0.98f).scaleY(0.98f).setDuration(80)
                .withEndAction(() -> v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(120)
                        .start())
                .start();
    }

    private void animateMascotBounce(View v) {
        v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(110)
                .withEndAction(() -> v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(140)
                        .start())
                .start();
    }
}
