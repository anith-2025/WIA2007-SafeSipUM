
package com.safesip.um.fragments;

import android.text.InputFilter;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.safesip.um.models.WaterStation;
import com.safesip.um.models.MaintenanceNotification;
import com.safesip.um.repositories.NotificationRepository;
import com.safesip.um.repositories.StationRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

// Administrator advisory and station management - Member 4
public class AdminAlertsHelper {

    private final Fragment fragment;
    private final BooleanSupplier accessCheck;

    private final NotificationRepository notificationRepository =
            new NotificationRepository();

    private final StationRepository stationRepository =
            new StationRepository();

    private AlertDialog activeDialog;
    private boolean busy = false;
    private int generation = 0;

    public AdminAlertsHelper(
            Fragment fragment,
            BooleanSupplier accessCheck) {

        this.fragment = fragment;
        this.accessCheck = accessCheck;
    }

    public void openCreateAdvisory() {
        loadStations(true);
    }

    public void openStationStatus() {
        loadStations(false);
    }

    private boolean hasAccess() {
        return fragment.isAdded()
                && fragment.getView() != null
                && accessCheck.getAsBoolean();
    }

    private boolean isActive(int request, String userId) {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return hasAccess()
                && request == generation
                && user != null
                && userId.equals(user.getUid());
    }

    private void loadStations(boolean createAdvisory) {

        if (!hasAccess() || busy || activeDialog != null) {
            return;
        }

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            return;
        }

        final String userId = user.getUid();
        final int request = ++generation;

        busy = true;

        toast("Loading water stations...");

        // Recheck the administrator role before opening a form.
        FirebaseFirestore.getInstance()
                .collection("users")
                .document(userId)
                .get(Source.SERVER)
                .addOnSuccessListener(profile -> {

                    if (request != generation) {
                        return;
                    }

                    if (!isActive(request, userId)) {
                        busy = false;
                        return;
                    }

                    if (!profile.exists()
                            || !"FACILITIES_ADMIN".equals(
                            profile.get("role"))) {

                        busy = false;
                        toast("Administrator access is required.");
                        return;
                    }

                    stationRepository.getStations(
                            new StationRepository.StationsCallback() {

                                @Override
                                public void onSuccess(
                                        @NonNull List<WaterStation> stations,
                                        boolean isFromCache) {

                                    if (request != generation) {
                                        return;
                                    }

                                    busy = false;

                                    if (!isActive(request, userId)) {
                                        return;
                                    }

                                    if (isFromCache) {
                                        toast("Connect to the server and try again.");
                                        return;
                                    }

                                    if (stations.isEmpty()) {
                                        toast("No water stations available.");
                                        return;
                                    }

                                    if (createAdvisory) {
                                        showCreateDialog(
                                                stations, request, userId);
                                    } else {
                                        showStationDialog(
                                                stations, request, userId);
                                    }
                                }

                                @Override
                                public void onFailure(
                                        @NonNull String errorMessage) {

                                    if (request != generation) {
                                        return;
                                    }

                                    busy = false;

                                    if (isActive(request, userId)) {
                                        toast("Unable to load water stations.");
                                    }
                                }
                            });
                })
                .addOnFailureListener(error -> {

                    if (request != generation) {
                        return;
                    }

                    busy = false;

                    if (isActive(request, userId)) {
                        toast("Unable to verify administrator access.");
                    }
                });
    }

    // --------------------------------------------------
    // CREATE CAMPUS ADVISORY
    // --------------------------------------------------

    private void showCreateDialog(
            List<WaterStation> stations,
            int request,
            String userId) {

        LinearLayout form = createForm();

        addLabel(form, "Water station");

        Spinner stationSpinner =
                createStationSpinner(stations);

        form.addView(stationSpinner);

        addLabel(form, "Advisory title");

        EditText title = new EditText(fragment.requireContext());
        title.setHint("Enter advisory title");
        title.setSingleLine(true);
        title.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(150)
        });

        form.addView(title);

        addLabel(form, "Advisory message");

        EditText message = new EditText(fragment.requireContext());
        message.setHint("Describe the maintenance update");
        message.setInputType(
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);

        message.setMinLines(3);
        message.setMaxLines(6);
        message.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(2000)
        });

        form.addView(message);

        addLabel(form, "Advisory status");

        String[] statuses = {
                NotificationRepository.STATUS_IN_PROGRESS,
                NotificationRepository.STATUS_REPAIRED
        };

        Spinner statusSpinner = createSpinner(statuses);
        form.addView(statusSpinner);

        addLabel(form,
                "This publishes an advisory only. "
                        + "It does not change the station condition "
                        + "or resolve submitted reports.");

        AlertDialog dialog =
                new MaterialAlertDialogBuilder(
                        fragment.requireContext())
                        .setTitle("Create Campus Advisory")
                        .setView(wrapForm(form))
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Publish", null)
                        .create();

        showDialog(dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {

                    if (!isActive(request, userId) || busy) {
                        return;
                    }

                    WaterStation station = stations.get(
                            stationSpinner.getSelectedItemPosition());

                    String advisoryTitle =
                            title.getText().toString().trim();

                    String advisoryMessage =
                            message.getText().toString().trim();

                    String status =
                            statusSpinner.getSelectedItem().toString();

                    String validationError =
                            NotificationRepository.validateNotificationInput(
                                    station.getId(),
                                    advisoryTitle,
                                    advisoryMessage,
                                    status);

                    if (validationError != null) {
                        toast(validationError);
                        return;
                    }

                    setSubmitting(dialog, true);

                    stationSpinner.setEnabled(false);
                    title.setEnabled(false);
                    message.setEnabled(false);
                    statusSpinner.setEnabled(false);

                    notificationRepository.createNotification(
                            station.getId(),
                            advisoryTitle,
                            advisoryMessage,
                            status,
                            new NotificationRepository.CreateCallback() {

                                @Override
                                public void onSuccess(String notificationId) {

                                    finishOperation(
                                            dialog,
                                            request,
                                            userId,
                                            true,
                                            "Campus advisory published.");
                                }

                                @Override
                                public void onFailure(String errorMessage) {

                                    if (!isActive(request, userId)) {
                                        return;
                                    }

                                    stationSpinner.setEnabled(true);
                                    title.setEnabled(true);
                                    message.setEnabled(true);
                                    statusSpinner.setEnabled(true);

                                    finishOperation(
                                            dialog,
                                            request,
                                            userId,
                                            false,
                                            errorMessage);
                                }
                            });
                });
    }

    // --------------------------------------------------
    // UPDATE INDEPENDENT STATION STATUS
    // --------------------------------------------------

    private void showStationDialog(
            List<WaterStation> stations,
            int request,
            String userId) {

        LinearLayout form = createForm();

        addLabel(form, "Water station");

        Spinner stationSpinner =
                createStationSpinner(stations);

        form.addView(stationSpinner);

        addLabel(form, "New station condition");

        String[] statuses = {
                "Working",
                "Low Pressure",
                "Out of Order"
        };

        Spinner statusSpinner = createSpinner(statuses);
        form.addView(statusSpinner);

        addLabel(form,
                "Stations with active coordinated maintenance "
                        + "must be managed through the maintenance workflow.");

        AlertDialog dialog =
                new MaterialAlertDialogBuilder(
                        fragment.requireContext())
                        .setTitle("Update Station Status")
                        .setView(wrapForm(form))
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Update", null)
                        .create();

        showDialog(dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {

                    if (!isActive(request, userId) || busy) {
                        return;
                    }

                    WaterStation station = stations.get(
                            stationSpinner.getSelectedItemPosition());

                    String newStatus =
                            statusSpinner.getSelectedItem().toString();

                    if (station.getStatus().equals(newStatus)) {
                        toast("The station already has this status.");
                        return;
                    }

                    setSubmitting(dialog, true);

                    stationSpinner.setEnabled(false);
                    statusSpinner.setEnabled(false);

                    stationRepository.updateStationStatus(
                            station.getId(),
                            newStatus,
                            new StationRepository.UpdateCallback() {

                                @Override
                                public void onSuccess() {

                                    finishOperation(
                                            dialog,
                                            request,
                                            userId,
                                            true,
                                            "Station status updated.");
                                }

                                @Override
                                public void onFailure(
                                        @NonNull String errorMessage) {

                                    if (!isActive(request, userId)) {
                                        return;
                                    }

                                    stationSpinner.setEnabled(true);
                                    statusSpinner.setEnabled(true);

                                    finishOperation(
                                            dialog,
                                            request,
                                            userId,
                                            false,
                                            errorMessage);
                                }
                            });
                });
    }






    public void markAdvisoryRepaired(
            MaintenanceNotification notification) {

        if (!NotificationRepository.STATUS_IN_PROGRESS
                .equals(notification.getStatus())) {
            return;
        }

        confirmAdvisoryAction(notification, false);
    }

    public void deleteAdvisory(
            MaintenanceNotification notification) {

        confirmAdvisoryAction(notification, true);
    }

    private void confirmAdvisoryAction(
            MaintenanceNotification notification,
            boolean delete) {

        if (!hasAccess()
                || busy
                || activeDialog != null
                || notification.hasAssociatedReports()) {
            return;
        }

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            return;
        }

        final String userId = user.getUid();
        final int request = ++generation;

        String title = delete
                ? "Delete Campus Advisory?"
                : "Mark Advisory as Repaired?";

        String message = notification.getStationId()
                + " - "
                + notification.getTitle()
                + "\n\n"
                + (delete
                ? "This permanently removes the advisory."
                : "This marks the advisory as completed.")
                + "\n\nThis does not change the station condition "
                + "or resolve submitted reports.";

        AlertDialog dialog =
                new MaterialAlertDialogBuilder(
                        fragment.requireContext())
                        .setTitle(title)
                        .setMessage(message)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton(
                                delete ? "Delete" : "Mark Repaired",
                                null)
                        .create();

        showDialog(dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {

                    if (!isActive(request, userId) || busy) {
                        return;
                    }

                    setSubmitting(dialog, true);

                    FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(userId)
                            .get(Source.SERVER)
                            .addOnSuccessListener(profile -> {

                                if (!isActive(request, userId)) {
                                    return;
                                }

                                if (!profile.exists()
                                        || !"FACILITIES_ADMIN".equals(
                                        profile.get("role"))) {

                                    finishOperation(
                                            dialog,
                                            request,
                                            userId,
                                            false,
                                            "Administrator access is required.");

                                    return;
                                }

                                NotificationRepository.UpdateCallback callback =
                                        new NotificationRepository.UpdateCallback() {

                                            @Override
                                            public void onSuccess() {

                                                finishOperation(
                                                        dialog,
                                                        request,
                                                        userId,
                                                        true,
                                                        delete
                                                                ? "Advisory deleted."
                                                                : "Advisory marked as repaired.");
                                            }

                                            @Override
                                            public void onFailure(
                                                    String errorMessage) {

                                                finishOperation(
                                                        dialog,
                                                        request,
                                                        userId,
                                                        false,
                                                        errorMessage);
                                            }
                                        };

                                if (delete) {

                                    notificationRepository.deleteNotification(
                                            notification.getId(),
                                            callback);

                                } else {

                                    notificationRepository.updateNotificationStatus(
                                            notification.getId(),
                                            NotificationRepository.STATUS_REPAIRED,
                                            callback);
                                }
                            })
                            .addOnFailureListener(error -> {

                                finishOperation(
                                        dialog,
                                        request,
                                        userId,
                                        false,
                                        "Unable to verify administrator access.");
                            });
                });
    }

// --------------------------------------------------
// GENERAL ADVISORY MANAGEMENT
// --------------------------------------------------
    private LinearLayout createForm() {

        LinearLayout form =
                new LinearLayout(fragment.requireContext());

        form.setOrientation(LinearLayout.VERTICAL);

        int padding = dp(20);

        form.setPadding(
                padding, dp(8), padding, dp(8));

        return form;
    }

    private ScrollView wrapForm(LinearLayout form) {

        ScrollView scroll =
                new ScrollView(fragment.requireContext());

        scroll.addView(form);

        return scroll;
    }

    private void addLabel(
            LinearLayout form,
            String text) {

        TextView label =
                new TextView(fragment.requireContext());

        label.setText(text);
        label.setTextSize(13f);
        label.setPadding(0, dp(12), 0, dp(4));

        form.addView(label);
    }

    private Spinner createStationSpinner(
            List<WaterStation> stations) {

        List<String> labels = new ArrayList<>();

        for (WaterStation station : stations) {

            labels.add(
                    station.getId()
                            + " - "
                            + station.getName()
                            + " ("
                            + station.getStatus()
                            + ")");
        }

        return createSpinner(labels.toArray(new String[0]));
    }

    private Spinner createSpinner(String[] values) {

        Spinner spinner =
                new Spinner(fragment.requireContext());

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                        fragment.requireContext(),
                        android.R.layout.simple_spinner_item,
                        values);

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinner.setAdapter(adapter);
        spinner.setMinimumHeight(dp(48));

        return spinner;
    }

    private void showDialog(AlertDialog dialog) {

        activeDialog = dialog;

        dialog.setOnDismissListener(unused -> {

            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });

        dialog.show();
    }

    private void setSubmitting(
            AlertDialog dialog,
            boolean submitting) {

        busy = submitting;

        dialog.setCancelable(!submitting);
        dialog.setCanceledOnTouchOutside(!submitting);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setEnabled(!submitting);

        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                .setEnabled(!submitting);
    }

    private void finishOperation(
            AlertDialog dialog,
            int request,
            String userId,
            boolean success,
            String message) {

        if (request != generation) {
            return;
        }

        busy = false;

        if (!isActive(request, userId)) {
            return;
        }

        if (success) {
            dialog.dismiss();
        } else {
            setSubmitting(dialog, false);
        }

        toast(message == null
                ? "Unable to complete operation."
                : message);
    }

    private void toast(String message) {

        if (fragment.isAdded()) {

            Toast.makeText(
                    fragment.requireContext(),
                    message,
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private int dp(int value) {

        return Math.round(
                value * fragment.requireContext()
                        .getResources()
                        .getDisplayMetrics().density);
    }

    // Dismiss dialogs and invalidate callbacks when leaving Alerts.
    public void close() {

        generation++;
        busy = false;

        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }
    }
}
