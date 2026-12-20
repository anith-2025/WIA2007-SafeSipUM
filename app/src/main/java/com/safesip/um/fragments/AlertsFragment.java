package com.safesip.um.fragments;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.safesip.um.R;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Source;
import com.safesip.um.models.MaintenanceNotification;
import com.safesip.um.repositories.NotificationRepository;

import java.util.List;

public class AlertsFragment extends Fragment {

    // Live notification integration - Member 4
    private NotificationRepository notificationRepository;
    private ListenerRegistration notificationListener;

    private TextView tvRepairedCount;
    private TextView tvInProgressCount;
    private TextView tvAlertsSyncStatus;
    private TextView tvMascotSpeech;
    private TextView tvAiReportOverview;

    private LinearLayout containerAlertsList;
    private LinearLayout cardAIAnalysis;
    private MaterialButton btnRetryAlerts;

    // Administrator management controls - Member 4
    private LinearLayout cardAdminControls;
    private MaterialButton btnCreateAdvisory;
    private MaterialButton btnUpdateStationStatus;
    private AdminAlertsHelper adminAlertsHelper;
    private String verifiedAdministratorUid;

    private boolean screenStarted = false;

    private boolean administratorVerified = false;
    private int listenerGeneration = 0;
    private List<MaintenanceNotification> latestNotifications;
    private boolean latestNotificationsFromCache = true;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {

        View view = inflater.inflate(
                R.layout.fragment_alerts, container, false);

        notificationRepository = new NotificationRepository();

        LinearLayout pillHeader =
                view.findViewById(R.id.pillAlertsHeader);

        TextView tvTitle =
                view.findViewById(R.id.tvAlertsTitle);

        cardAIAnalysis =
                view.findViewById(R.id.cardAIAnalysis);

        ImageView ivTriageMascot =
                view.findViewById(R.id.ivTriageMascot);

        tvMascotSpeech =
                view.findViewById(R.id.tvMascotSpeech);

        tvAiReportOverview =
                view.findViewById(R.id.tvAiReportOverview);

        LinearLayout cardRepaired =
                view.findViewById(R.id.cardRepairedSummary);

        tvRepairedCount =
                view.findViewById(R.id.tvRepairedCount);

        LinearLayout cardInProgress =
                view.findViewById(R.id.cardInProgressSummary);

        tvInProgressCount =
                view.findViewById(R.id.tvInProgressCount);

        LinearLayout cardTrends =
                view.findViewById(R.id.cardStationTrends);

        ImageView ivWaveGraph =
                view.findViewById(R.id.ivWaveGraph);

        LinearLayout cardAlertsFeed =
                view.findViewById(R.id.cardAlertsFeed);

        containerAlertsList =
                view.findViewById(R.id.containerAlertsList);

        tvAlertsSyncStatus =
                view.findViewById(R.id.tvAlertsSyncStatus);

        btnRetryAlerts =
                view.findViewById(R.id.btnRetryAlerts);

        // Bind administrator controls - Member 4
        cardAdminControls =
                view.findViewById(R.id.cardAdminControls);

        btnCreateAdvisory =
                view.findViewById(R.id.btnCreateAdvisory);

        btnUpdateStationStatus =
                view.findViewById(R.id.btnUpdateStationStatus);

        cardAdminControls.setVisibility(View.GONE);


        adminAlertsHelper = new AdminAlertsHelper(
                this,
                this::hasAdministratorAccess
        );

        btnCreateAdvisory.setOnClickListener(v -> {

            animateCardTap(v);

            if (hasAdministratorAccess()) {
                adminAlertsHelper.openCreateAdvisory();
            }
        });

        btnUpdateStationStatus.setOnClickListener(v -> {

            animateCardTap(v);

            if (hasAdministratorAccess()) {
                adminAlertsHelper.openStationStatus();
            }
        });


        cardAIAnalysis.setVisibility(View.GONE);

        ivTriageMascot.setOnClickListener(
                v -> animateMascotBounce(v));

        ivWaveGraph.setOnClickListener(
                v -> animateSubtlePulse(v));

        cardRepaired.setOnClickListener(
                v -> animateCardTap(v));

        cardInProgress.setOnClickListener(
                v -> animateCardTap(v));

        btnRetryAlerts.setOnClickListener(v -> {
            animateCardTap(v);
            startNotificationListener();
        });

        animateEntrance(pillHeader, 0);
        animateEntrance(tvTitle, 40);
        animateEntrance(cardRepaired, 100);
        animateEntrance(cardInProgress, 130);
        animateEntrance(cardTrends, 160);
        animateEntrance(cardAlertsFeed, 190);

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        screenStarted = true;
        startNotificationListener();
    }

    @Override
    public void onStop() {
        screenStarted = false;
        stopNotificationListener();
        super.onStop();
    }

    private void startNotificationListener() {

        stopNotificationListener();

        if (!screenStarted || getView() == null) {
            return;
        }

        final int generation = listenerGeneration;

        tvRepairedCount.setText("--");
        tvInProgressCount.setText("--");
        tvMascotSpeech.setText(
                "Sippy's maintenance overview");

        tvAiReportOverview.setText(
                "Waiting for current advisory records...");

        containerAlertsList.removeAllViews();

        tvAlertsSyncStatus.setText(
                "Connecting to live updates...");

        btnRetryAlerts.setVisibility(View.GONE);
        cardAIAnalysis.setVisibility(View.GONE);
        administratorVerified = false;
        cardAdminControls.setVisibility(View.GONE);

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            showNotificationError("Please sign in first.");
            return;
        }

        final String userId = user.getUid();

        verifyAdministrator(generation, userId);

        notificationListener =
                notificationRepository.listenToNotifications(
                        new NotificationRepository.NotificationsCallback() {

                            @Override
                            public void onSuccess(
                                    List<MaintenanceNotification> notifications,
                                    boolean isFromCache) {

                                if (!isListenerActive(generation, userId)) {
                                    return;
                                }

                                renderNotifications(
                                        notifications, isFromCache);
                            }

                            @Override
                            public void onFailure(String errorMessage) {

                                if (!isListenerActive(generation, userId)) {
                                    return;
                                }

                                showNotificationError(
                                        "Unable to synchronize advisories.");
                            }
                        });
    }


    private void stopNotificationListener() {

        listenerGeneration++;

        administratorVerified = false;
        verifiedAdministratorUid = null;
        latestNotifications = null;
        latestNotificationsFromCache = true;

        if (adminAlertsHelper != null) {
            adminAlertsHelper.close();
        }

        if (cardAdminControls != null) {
            cardAdminControls.setVisibility(View.GONE);
        }

        if (notificationListener != null) {
            notificationListener.remove();
            notificationListener = null;
        }
    }


    private boolean isListenerActive(
            int generation, String userId) {

        FirebaseUser currentUser =
                FirebaseAuth.getInstance().getCurrentUser();

        return screenStarted
                && isAdded()
                && getView() != null
                && generation == listenerGeneration
                && currentUser != null
                && userId.equals(currentUser.getUid());
    }


    private boolean hasAdministratorAccess() {

        FirebaseUser currentUser =
                FirebaseAuth.getInstance().getCurrentUser();

        return administratorVerified
                && screenStarted
                && isAdded()
                && getView() != null
                && currentUser != null
                && verifiedAdministratorUid != null
                && verifiedAdministratorUid.equals(
                currentUser.getUid());
    }


    private void verifyAdministrator(
            int generation, String userId) {

        FirebaseFirestore.getInstance()
                .collection("users")
                .document(userId)
                .get(Source.SERVER)
                .addOnSuccessListener(snapshot -> {

                    if (!isListenerActive(
                            generation, userId)) {
                        return;
                    }

                    boolean isAdmin = snapshot.exists()
                            && "FACILITIES_ADMIN".equals(
                            snapshot.getString("role"));

                    administratorVerified = isAdmin;
                    verifiedAdministratorUid = isAdmin ? userId : null;

                    cardAIAnalysis.setVisibility(
                            isAdmin ? View.VISIBLE : View.GONE);

                    cardAdminControls.setVisibility(
                            isAdmin ? View.VISIBLE : View.GONE);

                    if (isAdmin) {
                        animateEntrance(cardAIAnalysis, 0);
                        animateEntrance(cardAdminControls, 40);
                    }

                    if (latestNotifications != null) {
                        renderNotifications(
                                latestNotifications,
                                latestNotificationsFromCache);
                    }
                })
                .addOnFailureListener(error -> {

                    if (isListenerActive(
                            generation, userId)) {

                        administratorVerified = false;

                        cardAIAnalysis.setVisibility(View.GONE);
                        cardAdminControls.setVisibility(View.GONE);
                    }
                });
    }

    private void renderNotifications(
            List<MaintenanceNotification> notifications,
            boolean isFromCache) {
        latestNotifications = notifications;
        latestNotificationsFromCache = isFromCache;
        int repairedCount = 0;
        int inProgressCount = 0;

        containerAlertsList.removeAllViews();

        for (MaintenanceNotification notification
                : notifications) {

            String status = notification.getStatus();

            if (NotificationRepository.STATUS_REPAIRED
                    .equals(status)) {

                repairedCount++;

            } else if (
                    NotificationRepository.STATUS_IN_PROGRESS
                            .equals(status)) {

                inProgressCount++;
            }

            addAlertItem(
                    containerAlertsList,
                    notification.getStationId()
                            + " - "
                            + notification.getTitle(),
                    notification.getMessage(),
                    status,
                    notification
            );
        }

        tvRepairedCount.setText(
                String.valueOf(repairedCount));

        tvInProgressCount.setText(
                String.valueOf(inProgressCount));

        btnRetryAlerts.setVisibility(View.GONE);

        if (isFromCache) {

            tvAlertsSyncStatus.setText(
                    notifications.isEmpty()
                            ? "No cached advisories. Waiting for server..."
                            : "Showing cached advisories");

        } else if (notifications.isEmpty()) {

            tvAlertsSyncStatus.setText(
                    "No campus advisories yet");

        } else {

            tvAlertsSyncStatus.setText(
                    "Live updates connected");
        }

        tvMascotSpeech.setText(
                "Sippy's maintenance overview");

        tvAiReportOverview.setText(
                inProgressCount + " active advisories and "
                        + repairedCount
                        + " completed advisories."
                        + (isFromCache
                        ? " Based on cached data."
                        : " Based on current notification records."));
    }

    private void showNotificationError(String message) {

        containerAlertsList.removeAllViews();
        latestNotifications = null;
        latestNotificationsFromCache = true;

        tvRepairedCount.setText("--");
        tvInProgressCount.setText("--");

        tvAlertsSyncStatus.setText(message);
        btnRetryAlerts.setVisibility(View.VISIBLE);

        tvMascotSpeech.setText(
                "Maintenance overview unavailable");

        tvAiReportOverview.setText(
                "Reconnect to retrieve current advisories.");
    }

    @Override
    public void onDestroyView() {

        screenStarted = false;
        stopNotificationListener();

        tvRepairedCount = null;
        tvInProgressCount = null;
        tvAlertsSyncStatus = null;
        tvMascotSpeech = null;
        tvAiReportOverview = null;

        containerAlertsList = null;
        cardAIAnalysis = null;

        btnRetryAlerts = null;

        cardAdminControls = null;
        btnCreateAdvisory = null;
        btnUpdateStationStatus = null;
        adminAlertsHelper = null;

        super.onDestroyView();

    }

    private void addAlertItem(
            @NonNull LinearLayout parent,
            @NonNull String title,
            @NonNull String detail,
            @NonNull String status,
            @NonNull MaintenanceNotification notification) {

        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundResource(R.drawable.bg_art_pill);
        row.setBackgroundTintList(ColorStateList.valueOf(0xFFEBF6FE));
        int padH = dpToPx(14);
        int padV = dpToPx(10);
        row.setPadding(padH, padV, padH, padV);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = dpToPx(8);
        row.setLayoutParams(params);

        TextView tvItemTitle = new TextView(requireContext());
        tvItemTitle.setText(title + " \u2022 " + status);
        tvItemTitle.setTextColor(requireContext().getColor(R.color.text_inky));
        tvItemTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvItemTitle.setTypeface(tvItemTitle.getTypeface(), Typeface.BOLD);

        TextView tvItemDetail = new TextView(requireContext());
        tvItemDetail.setText(detail);
        tvItemDetail.setTextColor(requireContext().getColor(R.color.text_muted_blue));
        tvItemDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        detailParams.topMargin = dpToPx(2);
        tvItemDetail.setLayoutParams(detailParams);


        row.addView(tvItemTitle);
        row.addView(tvItemDetail);

        // Administrator actions for general advisories only.
        if (hasAdministratorAccess()
                && !latestNotificationsFromCache
                && !notification.hasAssociatedReports()
                && adminAlertsHelper != null) {

            LinearLayout actions =
                    new LinearLayout(requireContext());

            actions.setOrientation(LinearLayout.HORIZONTAL);

            LinearLayout.LayoutParams actionsParams =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);

            actionsParams.topMargin = dpToPx(8);
            actions.setLayoutParams(actionsParams);

            if (NotificationRepository.STATUS_IN_PROGRESS
                    .equals(status)) {

                MaterialButton btnRepair =
                        new MaterialButton(requireContext());

                btnRepair.setText("Mark Repaired");
                btnRepair.setAllCaps(false);
                btnRepair.setTextSize(12f);
                btnRepair.setCornerRadius(dpToPx(18));

                btnRepair.setBackgroundTintList(
                        ColorStateList.valueOf(
                                requireContext().getColor(
                                        R.color.water_royal)));

                btnRepair.setTextColor(0xFFFFFFFF);

                LinearLayout.LayoutParams repairParams =
                        new LinearLayout.LayoutParams(
                                0, dpToPx(48), 1f);

                repairParams.rightMargin = dpToPx(6);

                btnRepair.setLayoutParams(repairParams);

                btnRepair.setOnClickListener(v -> {

                    animateCardTap(v);

                    if (hasAdministratorAccess()
                            && !latestNotificationsFromCache
                            && adminAlertsHelper != null) {

                        adminAlertsHelper.markAdvisoryRepaired(
                                notification);
                    }
                });

                actions.addView(btnRepair);
            }

            MaterialButton btnDelete =
                    new MaterialButton(requireContext());

            btnDelete.setText("Delete");
            btnDelete.setAllCaps(false);
            btnDelete.setTextSize(12f);
            btnDelete.setCornerRadius(dpToPx(18));

            btnDelete.setBackgroundTintList(
                    ColorStateList.valueOf(0xFFFFE4E4));

            btnDelete.setTextColor(0xFFB3261E);

            btnDelete.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            0, dpToPx(48), 1f));

            btnDelete.setOnClickListener(v -> {

                animateCardTap(v);

                if (hasAdministratorAccess()
                        && !latestNotificationsFromCache
                        && adminAlertsHelper != null) {

                    adminAlertsHelper.deleteAdvisory(
                            notification);
                }
            });

            actions.addView(btnDelete);
            row.addView(actions);
        }

        parent.addView(row);

    }

    private int dpToPx(int dp) {
        return Math.round(dp * requireContext().getResources().getDisplayMetrics().density);
    }

    private void animateEntrance(@Nullable View v, long delayMs) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        v.setAlpha(0f);
        v.setTranslationY(12f);
        v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(240)
                .start();
    }

    private void animateCardTap(@NonNull View v) {
        v.animate()
                .scaleX(0.98f)
                .scaleY(0.98f)
                .setDuration(80)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }

    private void animateMascotBounce(@NonNull View v) {
        v.animate()
                .scaleX(1.14f)
                .scaleY(1.14f)
                .setDuration(110)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start())
                .start();
    }

    private void animateSubtlePulse(@NonNull View v) {
        v.animate()
                .scaleX(0.99f)
                .scaleY(0.99f)
                .setDuration(90)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start())
                .start();
    }
}