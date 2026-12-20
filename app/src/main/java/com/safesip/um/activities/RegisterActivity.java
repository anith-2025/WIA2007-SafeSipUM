package com.safesip.um.activities;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.safesip.um.R;
import com.safesip.um.models.UserProfile;
import com.safesip.um.repositories.AuthRepository;
import com.safesip.um.utils.SessionManager;

public class RegisterActivity extends AppCompatActivity {

    private AuthRepository authRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        authRepository = new AuthRepository();

        View pillBadge = findViewById(R.id.pillRegisterBadge);
        ImageView mascot = findViewById(R.id.ivRegisterMascot);
        View title = findViewById(R.id.tvRegisterTitle);
        View formCard = findViewById(R.id.cardRegisterForm);

        EditText etName = findViewById(R.id.etRegisterName);
        EditText etEmail = findViewById(R.id.etRegisterEmail);
        EditText etCampus = findViewById(R.id.etRegisterCampus);
        EditText etPassword = findViewById(R.id.etRegisterPassword);
        Button btnSubmit = findViewById(R.id.btnRegisterSubmit);
        TextView tvBackToLogin = findViewById(R.id.tvBackToLogin);

        bounceEnter(pillBadge, 0L);
        bounceEnter(mascot, 60L);
        bounceEnter(title, 110L);
        bounceEnter(formCard, 170L);

        if (mascot != null) {
            mascot.setOnClickListener(v -> v.animate()
                    .rotationBy(16f)
                    .scaleX(1.15f)
                    .scaleY(1.15f)
                    .setDuration(110L)
                    .withEndAction(() -> v.animate()
                            .rotation(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setInterpolator(new OvershootInterpolator(2.5f))
                            .setDuration(240L)
                            .start())
                    .start());
        }

        if (btnSubmit != null) {
            btnSubmit.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    v.animate().scaleX(0.96f).scaleY(0.96f)
                            .setDuration(85L).start();
                } else if (event.getAction() == MotionEvent.ACTION_UP
                        || event.getAction() == MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f)
                            .setInterpolator(new OvershootInterpolator(2.0f))
                            .setDuration(200L).start();
                }
                return false;
            });

            btnSubmit.setOnClickListener(v -> {
                String name = etName != null
                        ? etName.getText().toString().trim() : "";

                String email = etEmail != null
                        ? etEmail.getText().toString().trim() : "";

                String campus = etCampus != null
                        ? etCampus.getText().toString().trim() : "";

                String password = etPassword != null
                        ? etPassword.getText().toString() : "";

                // Validate name
                if (TextUtils.isEmpty(name)) {
                    if (etName != null) {
                        etName.setError("Please enter your name");
                    }
                    return;
                }

                // Validate email
                if (TextUtils.isEmpty(email)) {
                    if (etEmail != null) {
                        etEmail.setError("Please enter your UM email");
                    }
                    return;
                }

                if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    if (etEmail != null) {
                        etEmail.setError("Please enter a valid email address");
                    }
                    return;
                }

                // Validate password
                if (TextUtils.isEmpty(password)) {
                    if (etPassword != null) {
                        etPassword.setError("Please create a password");
                    }
                    return;
                }

                if (password.length() < 6) {
                    if (etPassword != null) {
                        etPassword.setError(
                                "Password must contain at least 6 characters"
                        );
                    }
                    return;
                }

                // Use default campus if the field is empty
                String campusLocation = TextUtils.isEmpty(campus)
                        ? "FSKTM / UM" : campus;

                // Prevent duplicate registration requests
                CharSequence originalButtonText = btnSubmit.getText();

                btnSubmit.setEnabled(false);
                btnSubmit.setText("Creating account...");

                if (tvBackToLogin != null) {
                    tvBackToLogin.setEnabled(false);
                }

                // Register through Firebase
                authRepository.register(
                        name,
                        email,
                        password,
                        campusLocation,
                        new AuthRepository.AuthCallback() {

                            @Override
                            public void onSuccess(UserProfile profile) {

                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }

                                SessionManager sessionManager =
                                        new SessionManager(RegisterActivity.this);

                                sessionManager.saveUserSession(profile);

                                Toast.makeText(
                                        RegisterActivity.this,
                                        "Welcome to SafeSip UM, "
                                                + profile.getName() + "!",
                                        Toast.LENGTH_SHORT
                                ).show();

                                Intent intent = new Intent(
                                        RegisterActivity.this,
                                        MainActivity.class
                                );

                                intent.setFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK |
                                                Intent.FLAG_ACTIVITY_CLEAR_TASK
                                );

                                startActivity(intent);
                                finish();
                            }

                            @Override
                            public void onFailure(String errorMessage) {

                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }

                                btnSubmit.setEnabled(true);
                                btnSubmit.setText(originalButtonText);

                                if (tvBackToLogin != null) {
                                    tvBackToLogin.setEnabled(true);
                                }

                                Toast.makeText(
                                        RegisterActivity.this,
                                        errorMessage != null
                                                ? errorMessage
                                                : "Registration failed. Please try again.",
                                        Toast.LENGTH_LONG
                                ).show();
                            }
                        }
                );
            });
        }

        if (tvBackToLogin != null) {
            tvBackToLogin.setOnClickListener(v -> {
                startActivity(new Intent(this, LoginActivity.class));
                finish();
            });
        }
    }

    private void bounceEnter(View view, long delay) {
        if (view == null) return;

        view.setAlpha(0f);
        view.setScaleX(0.93f);
        view.setScaleY(0.93f);
        view.setTranslationY(20f);

        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setInterpolator(new OvershootInterpolator(1.3f))
                .setStartDelay(delay)
                .setDuration(350L)
                .start();
    }
}
