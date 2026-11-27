package com.safesip.um.activities;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.safesip.um.R;

public class LoginActivity extends AppCompatActivity {

    private TextInputEditText etLoginEmail;
    private TextInputEditText etLoginPassword;
    private ImageView ivTogglePassword;
    private ImageView ivLoginMascot;
    private MaterialButton btnLogin;
    private MaterialButton btnGoToRegister;

    private boolean isPasswordVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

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
            ivTogglePassword.setOnClickListener(v -> togglePasswordVisibility());
        }

        if (ivLoginMascot != null) {
            ivLoginMascot.setOnClickListener(v -> animateMascotBounce(v));
        }

        if (btnLogin != null) {
            btnLogin.setOnClickListener(v -> {
                animateButtonPress(v);

                String email = etLoginEmail != null && etLoginEmail.getText() != null
                        ? etLoginEmail.getText().toString().trim()
                        : "";
                String password = etLoginPassword != null && etLoginPassword.getText() != null
                        ? etLoginPassword.getText().toString()
                        : "";

                if (TextUtils.isEmpty(email)) {
                    Toast.makeText(this, "Please enter your UM email or username", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (TextUtils.isEmpty(password)) {
                    Toast.makeText(this, "Please enter your password", Toast.LENGTH_SHORT).show();
                    return;
                }

                // Replace with your team's existing authentication / MainActivity launch logic
                Intent intent = new Intent(LoginActivity.this, MainActivity.class);
                startActivity(intent);
                finish();
            });
        }

        if (btnGoToRegister != null) {
            btnGoToRegister.setOnClickListener(v -> {
                animateButtonPress(v);
                startActivity(new Intent(LoginActivity.this, RegisterActivity.class));
            });
        }
    }

    private void togglePasswordVisibility() {
        if (etLoginPassword == null || ivTogglePassword == null) return;

        Typeface currentTypeface = etLoginPassword.getTypeface();
        int cursorPos = etLoginPassword.getSelectionEnd();

        if (isPasswordVisible) {
            etLoginPassword.setInputType(
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
            );
            ivTogglePassword.setAlpha(0.75f);
            isPasswordVisible = false;
        } else {
            etLoginPassword.setInputType(
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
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
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }

    private void animateMascotBounce(View v) {
        v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(110)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start())
                .start();
    }
}