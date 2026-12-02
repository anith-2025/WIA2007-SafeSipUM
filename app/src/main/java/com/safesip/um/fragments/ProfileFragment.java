package com.safesip.um.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.safesip.um.R;
import com.safesip.um.activities.LoginActivity;
import com.safesip.um.models.UserProfile;
import com.safesip.um.utils.SessionManager;

public class ProfileFragment extends Fragment {

    private SessionManager sessionManager;
    private TextView tvHeaderPillText, tvName, tvRole, tvEmail, tvReportsCount, tvAccountBadge;
    private ImageView ivProfileAvatar;
    private LinearLayout layoutStudentSections, layoutAdminSections;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        sessionManager = new SessionManager(requireContext());

        LinearLayout pillHeader = view.findViewById(R.id.pillProfileHeader);
        LinearLayout cardIdentity = view.findViewById(R.id.cardIdentity);
        LinearLayout cardRoleActions = view.findViewById(R.id.cardRoleActions);

        tvHeaderPillText = view.findViewById(R.id.tvHeaderPillText);
        ivProfileAvatar = view.findViewById(R.id.ivProfileAvatar);
        tvName = view.findViewById(R.id.tvProfileName);
        tvRole = view.findViewById(R.id.tvProfileRole);
        tvEmail = view.findViewById(R.id.tvProfileEmail);
        tvReportsCount = view.findViewById(R.id.tvReportsCount);
        tvAccountBadge = view.findViewById(R.id.tvAccountBadge);

        layoutStudentSections = view.findViewById(R.id.layoutStudentSections);
        layoutAdminSections = view.findViewById(R.id.layoutAdminSections);

        Button btnStudentQuickReport = view.findViewById(R.id.btnStudentQuickReport);
        Button btnOpenAdminTriage = view.findViewById(R.id.btnOpenAdminTriage);
        MaterialButton btnToggleRole = view.findViewById(R.id.btnSwitchDemoRole);
        MaterialButton btnLogout = view.findViewById(R.id.btnLogout);

        bindProfileData(false);

        bounceIn(pillHeader, 0L);
        bounceIn(cardIdentity, 70L);
        bounceIn(layoutStudentSections.getVisibility() == View.VISIBLE ? layoutStudentSections : layoutAdminSections, 140L);
        bounceIn(cardRoleActions, 200L);

        if (ivProfileAvatar != null) {
            ivProfileAvatar.setOnClickListener(v -> v.animate()
                    .rotationBy(15f)
                    .scaleX(1.15f)
                    .scaleY(1.15f)
                    .setDuration(100L)
                    .withEndAction(() -> v.animate()
                            .rotation(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setInterpolator(new OvershootInterpolator(2.4f))
                            .setDuration(220L)
                            .start())
                    .start());
        }

        if (btnStudentQuickReport != null) {
            addSpringBounce(btnStudentQuickReport);
            btnStudentQuickReport.setOnClickListener(v -> navigateToTabByKeyword("report"));
        }

        if (btnOpenAdminTriage != null) {
            addSpringBounce(btnOpenAdminTriage);
            btnOpenAdminTriage.setOnClickListener(v -> {
                getParentFragmentManager()
                        .beginTransaction()
                        .replace(((ViewGroup) requireView().getParent()).getId(), new AdminTriageFragment())
                        .addToBackStack(null)
                        .commit();
            });
        }
        addSpringBounce(btnToggleRole);
        btnToggleRole.setOnClickListener(v -> {
            UserProfile current = sessionManager.getUserProfile();
            String nextRole = current.isAdmin() ? "STUDENT_STAFF" : "FACILITIES_ADMIN";
            UserProfile updated = new UserProfile(
                    current.getName(),
                    current.getEmail(),
                    nextRole,
                    current.getCampusLocation(),
                    current.getReportsSubmitted()
            );
            sessionManager.saveUserSession(updated);
            bindProfileData(true);
            Toast.makeText(
                    requireContext(),
                    current.isAdmin() ? "Switched to Campus Student layout" : "Switched to Facilities Admin layout",
                    Toast.LENGTH_SHORT
            ).show();
        });

        addSpringBounce(btnLogout);
        btnLogout.setOnClickListener(v -> {
            sessionManager.clearSession();
            Intent intent = new Intent(requireContext(), LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        });

        return view;
    }

    private void navigateToTabByKeyword(String keyword) {
        if (getActivity() == null) return;
        BottomNavigationView nav = getActivity().findViewById(R.id.bottom_navigation);
        if (nav == null) return;

        Menu menu = nav.getMenu();
        for (int i = 0; i < menu.size(); i++) {
            String title = menu.getItem(i).getTitle() != null
                    ? menu.getItem(i).getTitle().toString().toLowerCase()
                    : "";
            if (title.contains(keyword.toLowerCase())) {
                nav.setSelectedItemId(menu.getItem(i).getItemId());
                return;
            }
        }
    }

    private void bindProfileData(boolean animateActiveSection) {
        UserProfile profile = sessionManager.getUserProfile();
        boolean admin = profile.isAdmin();

        tvName.setText(profile.getName() != null && !profile.getName().isEmpty()
                ? profile.getName() : "UM Student");
        tvEmail.setText(profile.getEmail() != null && !profile.getEmail().isEmpty()
                ? profile.getEmail() : "student@siswa.um.edu.my");
        tvReportsCount.setText(String.valueOf(profile.getReportsSubmitted()));

        if (ivProfileAvatar != null) {
            ivProfileAvatar.setImageResource(R.drawable.ic_sippy_mascot);
        }

        if (admin) {
            tvHeaderPillText.setText("Facilities Admin Workspace");
            tvRole.setText("Facilities Admin");
            tvRole.setTextColor(ContextCompat.getColor(requireContext(), R.color.peach_card_bg));
            tvAccountBadge.setText("Admin");

            layoutStudentSections.setVisibility(View.GONE);
            layoutAdminSections.setVisibility(View.VISIBLE);
            if (animateActiveSection) {
                bounceIn(layoutAdminSections, 0L);
            }
        } else {
            tvHeaderPillText.setText("Campus Hydration Hero");
            tvRole.setText("Campus Student");
            tvRole.setTextColor(ContextCompat.getColor(requireContext(), R.color.mint_algae));
            tvAccountBadge.setText("Active");

            layoutStudentSections.setVisibility(View.VISIBLE);
            layoutAdminSections.setVisibility(View.GONE);
            if (animateActiveSection) {
                bounceIn(layoutStudentSections, 0L);
            }
        }
    }

    private void addSpringBounce(View view) {
        view.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90L).start();
            } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                    || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(new OvershootInterpolator(2.0f))
                        .setDuration(200L).start();
            }
            return false;
        });
    }

    private void bounceIn(View target, long delay) {
        if (target == null) return;
        target.setAlpha(0f);
        target.setScaleX(0.94f);
        target.setScaleY(0.94f);
        target.setTranslationY(22f);
        target.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setInterpolator(new OvershootInterpolator(1.35f))
                .setStartDelay(delay)
                .setDuration(360L)
                .start();
    }
}