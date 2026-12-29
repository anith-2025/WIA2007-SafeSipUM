
package com.safesip.um.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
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
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.safesip.um.R;
import com.safesip.um.activities.LoginActivity;
import com.safesip.um.models.UserProfile;
import com.safesip.um.utils.SessionManager;

public class ProfileFragment extends Fragment {

    private SessionManager sessionManager;
    private FirebaseFirestore db;

    private TextView tvHeaderPillText;
    private TextView tvName;
    private TextView tvRole;
    private TextView tvEmail;
    private TextView tvCampusLocation;
    private TextView tvPendingReportsCount;
    private TextView tvActiveTicketsCount;
    private TextView tvReportsCount;
    private TextView tvAccountBadge;

    private ImageView ivProfileAvatar;
    private LinearLayout layoutStudentSections;
    private LinearLayout layoutAdminSections;

    private Button btnOpenAdminTriage;

    private boolean profileLoading = false;
    private int profileGeneration = 0;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {

        View view = inflater.inflate(
                R.layout.fragment_profile,
                container,
                false
        );

        sessionManager = new SessionManager(requireContext());
        db = FirebaseFirestore.getInstance();

        LinearLayout pillHeader =
                view.findViewById(R.id.pillProfileHeader);

        LinearLayout cardIdentity =
                view.findViewById(R.id.cardIdentity);

        LinearLayout cardRoleActions =
                view.findViewById(R.id.cardRoleActions);

        tvHeaderPillText =
                view.findViewById(R.id.tvHeaderPillText);

        ivProfileAvatar =
                view.findViewById(R.id.ivProfileAvatar);

        tvName = view.findViewById(R.id.tvProfileName);
        tvRole = view.findViewById(R.id.tvProfileRole);
        tvEmail = view.findViewById(R.id.tvProfileEmail);
        tvCampusLocation =
                view.findViewById(R.id.tvProfileCampusLocation);

        tvPendingReportsCount =
                view.findViewById(R.id.tvAdminHighPriorityCount);

        tvActiveTicketsCount =
                view.findViewById(R.id.tvAdminOpenRepairsCount);
        tvReportsCount = view.findViewById(R.id.tvReportsCount);
        tvAccountBadge = view.findViewById(R.id.tvAccountBadge);

        layoutStudentSections =
                view.findViewById(R.id.layoutStudentSections);

        layoutAdminSections =
                view.findViewById(R.id.layoutAdminSections);

        Button btnStudentQuickReport =
                view.findViewById(R.id.btnStudentQuickReport);

        // Report history buttons - Member 4
        MaterialButton btnMyReports =
                view.findViewById(R.id.btnMyReports);

        MaterialButton btnViewSubmittedReports =
                view.findViewById(R.id.btnViewSubmittedReports);

        btnOpenAdminTriage =
                view.findViewById(R.id.btnOpenAdminTriage);

        MaterialButton btnRefreshProfile =
                view.findViewById(R.id.btnRefreshProfile);

        MaterialButton btnLogout =
                view.findViewById(R.id.btnLogout);

        // Hide role-specific sections until the profile is verified
        layoutStudentSections.setVisibility(View.GONE);
        layoutAdminSections.setVisibility(View.GONE);

        tvName.setText("Loading profile...");
        tvRole.setText("Checking account");
        tvEmail.setText("");
        tvReportsCount.setText("--");

        bounceIn(pillHeader, 0L);
        bounceIn(cardIdentity, 70L);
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
                            .setInterpolator(
                                    new OvershootInterpolator(2.4f)
                            )
                            .setDuration(220L)
                            .start())
                    .start());
        }

        // Report history navigation - Member 4
        addSpringBounce(btnMyReports);
        addSpringBounce(btnViewSubmittedReports);

        btnMyReports.setOnClickListener(v ->
                openReportHistory(false));

        btnViewSubmittedReports.setOnClickListener(v ->
                openReportHistory(true));

        if (btnStudentQuickReport != null) {
            addSpringBounce(btnStudentQuickReport);

            btnStudentQuickReport.setOnClickListener(v -> {
                if (getActivity() == null) return;

                BottomNavigationView nav =
                        getActivity().findViewById(
                                R.id.bottom_navigation
                        );

                if (nav != null) {
                    nav.setSelectedItemId(R.id.nav_report);
                }
            });
        }

        if (btnOpenAdminTriage != null) {
            addSpringBounce(btnOpenAdminTriage);

            btnOpenAdminTriage.setEnabled(false);

            btnOpenAdminTriage.setOnClickListener(
                    v -> openAdminTriage()
            );
        }

        if (btnRefreshProfile != null) {
            addSpringBounce(btnRefreshProfile);

            btnRefreshProfile.setOnClickListener(
                    v -> refreshProfile()
            );
        }

        if (btnLogout != null) {
            addSpringBounce(btnLogout);

            btnLogout.setOnClickListener(
                    v -> logout()
            );
        }

        return view;
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        refreshProfile();
    }

    // Verify that a profile callback belongs to the latest refresh.
    private boolean isProfileRequestActive(
            String userId,
            View currentView,
            int generation) {

        return isAdded()
                && getView() == currentView
                && generation == profileGeneration
                && userId.equals(sessionManager.getCurrentUserId());
    }

    // Retrieve the latest user profile from Firestore
    private void refreshProfile() {

        if (!isAdded() || getView() == null || profileLoading) {
            return;
        }

        String userId = sessionManager.getCurrentUserId();

        if (userId == null) {
            logout();
            return;
        }

        View currentView = getView();
        int generation = ++profileGeneration;

        profileLoading = true;

        layoutStudentSections.setVisibility(View.GONE);
        layoutAdminSections.setVisibility(View.GONE);

        tvHeaderPillText.setText("My Profile");
        tvName.setText("Loading profile...");
        tvRole.setText("Checking account");
        tvEmail.setText("");
        tvCampusLocation.setText("");
        tvAccountBadge.setText("--");

        tvReportsCount.setText("--");
        tvPendingReportsCount.setText("--");
        tvActiveTicketsCount.setText("--");

        if (btnOpenAdminTriage != null) {
            btnOpenAdminTriage.setEnabled(false);
        }

        db.collection("users")
                .document(userId)
                .get(Source.SERVER)
                .addOnSuccessListener(document -> {

                    if (!isProfileRequestActive(
                            userId, currentView, generation)) {
                        return;
                    }

                    profileLoading = false;

                    if (!document.exists()) {
                        Toast.makeText(
                                requireContext(),
                                "User profile not found.",
                                Toast.LENGTH_LONG
                        ).show();

                        logout();
                        return;
                    }

                    String name = document.getString("name");
                    String email = document.getString("email");
                    String role = document.getString("role");
                    String campus =
                            document.getString("campusLocation");

                    if (!"STUDENT_STAFF".equals(role)
                            && !"FACILITIES_ADMIN".equals(role)) {

                        tvName.setText("Profile unavailable");
                        tvRole.setText("Invalid account role");

                        Toast.makeText(
                                requireContext(),
                                "Account role could not be verified.",
                                Toast.LENGTH_LONG
                        ).show();

                        return;
                    }

                    Long count =
                            document.getLong("reportsSubmitted");

                    UserProfile profile = new UserProfile(
                            name,
                            email,
                            role,
                            campus,
                            count == null ? 0 : count.intValue()
                    );

                    sessionManager.saveUserSession(profile);

                    bindProfileData(profile);

                    if ("FACILITIES_ADMIN".equals(role)) {
                        loadAdminStatistics(
                                userId, currentView, generation);
                    } else {
                        loadReportsCount(
                                userId, currentView, generation);
                    }

                })
                .addOnFailureListener(error -> {

                    if (!isProfileRequestActive(
                            userId, currentView, generation)) {
                        return;
                    }

                    profileLoading = false;

                    tvName.setText("Profile unavailable");
                    tvRole.setText("Unable to verify profile");

                    Toast.makeText(
                            requireContext(),
                            "Could not refresh profile. Please try again.",
                            Toast.LENGTH_LONG
                    ).show();
                });
    }

    // Count actual reports submitted by the current user
    private void loadReportsCount(
            String userId,
            View currentView,
            int generation) {

        tvReportsCount.setText("--");

        db.collection("reports")
                .whereEqualTo("userId", userId)
                .count()
                .get(AggregateSource.SERVER)
                .addOnSuccessListener(snapshot -> {

                    if (!isProfileRequestActive(
                            userId, currentView, generation)) {
                        return;
                    }

                    tvReportsCount.setText(
                            String.valueOf(snapshot.getCount())
                    );
                })
                .addOnFailureListener(error -> {

                    if (!isProfileRequestActive(
                            userId, currentView, generation)) {
                        return;
                    }

                    tvReportsCount.setText("--");
                });
    }

    // Retrieve administrator statistics from current server records.
    private void loadAdminStatistics(
            String userId,
            View currentView,
            int generation) {

        tvPendingReportsCount.setText("--");
        tvActiveTicketsCount.setText("--");

        // Count reports awaiting maintenance action.
        db.collection("reports")
                .whereEqualTo("status", "Pending")
                .count()
                .get(AggregateSource.SERVER)
                .addOnSuccessListener(snapshot -> {

                    if (!isProfileRequestActive(
                            userId, currentView, generation)) {
                        return;
                    }

                    tvPendingReportsCount.setText(
                            String.valueOf(snapshot.getCount())
                    );
                })
                .addOnFailureListener(error -> {

                    if (!isProfileRequestActive(
                            userId, currentView, generation)) {
                        return;
                    }

                    tvPendingReportsCount.setText("--");
                });

        // Count active report-linked maintenance operations.
        db.collection("notifications")
                .whereEqualTo("status", "In Progress")
                .get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {

                    if (!isProfileRequestActive(
                            userId, currentView, generation)) {
                        return;
                    }

                    int activeTickets = 0;

                    for (com.google.firebase.firestore.DocumentSnapshot
                            document : snapshot.getDocuments()) {

                        Object reportIds = document.get("reportIds");

                        if (reportIds instanceof java.util.List
                                && !((java.util.List<?>) reportIds).isEmpty()) {

                            activeTickets++;
                        }
                    }

                    tvActiveTicketsCount.setText(
                            String.valueOf(activeTickets)
                    );
                })
                .addOnFailureListener(error -> {

                    if (!isProfileRequestActive(
                            userId, currentView, generation)) {
                        return;
                    }

                    tvActiveTicketsCount.setText("--");
                });
    }



    // Display the verified user profile
    private void bindProfileData(UserProfile profile) {

        if (profile == null) {
            return;
        }

        boolean admin =
                "FACILITIES_ADMIN".equals(profile.getRole());

        tvName.setText(
                profile.getName() != null
                        && !profile.getName().isEmpty()
                        ? profile.getName()
                        : "UM User"
        );

        tvEmail.setText(
                profile.getEmail() != null
                        ? profile.getEmail()
                        : ""
        );

        String campusLocation = profile.getCampusLocation();

        tvCampusLocation.setText(
                campusLocation != null
                        && !campusLocation.trim().isEmpty()
                        ? "Campus: " + campusLocation
                        : "Campus: Not specified"
        );

        if (ivProfileAvatar != null) {
            ivProfileAvatar.setImageResource(
                    R.drawable.ic_sippy_mascot
            );
        }

        if (admin) {

            tvHeaderPillText.setText(
                    "Facilities Admin Workspace"
            );

            tvRole.setText("Facilities Admin");

            tvRole.setTextColor(
                    ContextCompat.getColor(
                            requireContext(),
                            R.color.peach_card_bg
                    )
            );

            tvAccountBadge.setText("Admin");

            layoutStudentSections.setVisibility(View.GONE);
            layoutAdminSections.setVisibility(View.VISIBLE);

            if (btnOpenAdminTriage != null) {
                btnOpenAdminTriage.setEnabled(true);
            }

            bounceIn(layoutAdminSections, 0L);

        } else {

            tvHeaderPillText.setText(
                    "Campus Hydration Hero"
            );

            tvRole.setText("Campus Student / Staff");

            tvRole.setTextColor(
                    ContextCompat.getColor(
                            requireContext(),
                            R.color.mint_algae
                    )
            );

            tvAccountBadge.setText("Active");

            layoutStudentSections.setVisibility(View.VISIBLE);
            layoutAdminSections.setVisibility(View.GONE);

            if (btnOpenAdminTriage != null) {
                btnOpenAdminTriage.setEnabled(false);
            }

            bounceIn(layoutStudentSections, 0L);
        }
    }

    // Open the shared report history viewer - Member 4
    private void openReportHistory(boolean adminMode) {

        if (!isAdded()
                || getView() == null
                || profileLoading
                || getParentFragmentManager().isStateSaved()) {
            return;
        }

        getParentFragmentManager()
                .beginTransaction()
                .replace(
                        R.id.fragment_container,
                        ReportHistoryFragment.newInstance(adminMode)
                )
                .addToBackStack(null)
                .commit();
    }

    // Verify the administrator role before opening triage
    private void openAdminTriage() {

        String userId = sessionManager.getCurrentUserId();

        if (userId == null) {
            logout();
            return;
        }

        if (profileLoading || getView() == null) {
            return;
        }

        View currentView = getView();

        btnOpenAdminTriage.setEnabled(false);

        db.collection("users")
                .document(userId)
                .get(Source.SERVER)
                .addOnSuccessListener(document -> {

                    if (!isAdded()
                            || getView() != currentView
                            || !userId.equals(
                            sessionManager.getCurrentUserId()
                    )) {
                        return;
                    }

                    String role = document.getString("role");

                    if (!document.exists()
                            || !"FACILITIES_ADMIN".equals(role)) {

                        Toast.makeText(
                                requireContext(),
                                "Administrator access required.",
                                Toast.LENGTH_SHORT
                        ).show();

                        refreshProfile();
                        return;
                    }

                    if (getParentFragmentManager().isStateSaved()) {
                        btnOpenAdminTriage.setEnabled(true);
                        return;
                    }

                    btnOpenAdminTriage.setEnabled(true);

                    getParentFragmentManager()
                            .beginTransaction()
                            .replace(
                                    R.id.fragment_container,
                                    new AdminTriageFragment()
                            )
                            .addToBackStack(null)
                            .commit();
                })
                .addOnFailureListener(error -> {

                    if (!isAdded()
                            || getView() != currentView
                            || !userId.equals(
                            sessionManager.getCurrentUserId()
                    )) {
                        return;
                    }

                    btnOpenAdminTriage.setEnabled(true);

                    Toast.makeText(
                            requireContext(),
                            "Could not verify administrator access.",
                            Toast.LENGTH_LONG
                    ).show();
                });
    }

    // Sign out from Firebase and clear the local cache
    private void logout() {

        if (!isAdded()) return;

        sessionManager.clearSession();

        Intent intent = new Intent(
                requireContext(),
                LoginActivity.class
        );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK |
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
        );

        startActivity(intent);

        if (getActivity() != null) {
            getActivity().finish();
        }
    }

    private void addSpringBounce(View view) {

        if (view == null) return;

        view.setOnTouchListener((v, event) -> {

            if (event.getAction()
                    == android.view.MotionEvent.ACTION_DOWN) {

                v.animate()
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(90L)
                        .start();

            } else if (event.getAction()
                    == android.view.MotionEvent.ACTION_UP
                    || event.getAction()
                    == android.view.MotionEvent.ACTION_CANCEL) {

                v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setInterpolator(
                                new OvershootInterpolator(2.0f)
                        )
                        .setDuration(200L)
                        .start();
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
                .setInterpolator(
                        new OvershootInterpolator(1.35f)
                )
                .setStartDelay(delay)
                .setDuration(360L)
                .start();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();

        profileGeneration++;
        profileLoading = false;

        tvHeaderPillText = null;
        tvName = null;
        tvRole = null;
        tvEmail = null;
        tvCampusLocation = null;
        tvReportsCount = null;
        tvPendingReportsCount = null;
        tvActiveTicketsCount = null;
        tvAccountBadge = null;
        ivProfileAvatar = null;
        layoutStudentSections = null;
        layoutAdminSections = null;
        btnOpenAdminTriage = null;
    }
}
