package com.safesip.um.fragments;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.safesip.um.R;
import com.safesip.um.models.StationReport;
import com.safesip.um.repositories.ReportRepository;

import java.util.Collections;
import java.util.List;

// Shared report history and photo viewer - Member 4
public class ReportHistoryFragment extends Fragment {

    private static final String ARG_ADMIN_MODE = "admin_mode";

    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private ReportRepository reportRepository;

    private TextView tvTitle;
    private TextView tvStatus;
    private ProgressBar progressReports;
    private ImageButton btnRefresh;
    private RecyclerView recyclerView;

    private ReportHistoryAdapter adapter;

    private boolean adminMode;
    private boolean loadingReports;
    private boolean loadingPhoto;

    private int viewGeneration = 0;

    private AlertDialog photoDialog;

    // Create the viewer in student or administrator mode.
    public static ReportHistoryFragment newInstance(
            boolean adminMode
    ) {

        ReportHistoryFragment fragment =
                new ReportHistoryFragment();

        Bundle arguments = new Bundle();

        arguments.putBoolean(
                ARG_ADMIN_MODE,
                adminMode
        );

        fragment.setArguments(arguments);

        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {

        return inflater.inflate(
                R.layout.fragment_report_history,
                container,
                false
        );
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState
    ) {

        super.onViewCreated(view, savedInstanceState);

        viewGeneration++;

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        reportRepository = new ReportRepository();

        adminMode = getArguments() != null
                && getArguments().getBoolean(
                ARG_ADMIN_MODE,
                false
        );

        tvTitle = view.findViewById(
                R.id.tvReportHistoryTitle
        );

        tvStatus = view.findViewById(
                R.id.tvReportHistoryStatus
        );

        progressReports = view.findViewById(
                R.id.progressReports
        );

        btnRefresh = view.findViewById(
                R.id.btnRefreshReports
        );

        recyclerView = view.findViewById(
                R.id.rvReportHistory
        );

        ImageButton btnBack = view.findViewById(
                R.id.btnBackReports
        );

        tvTitle.setText(
                adminMode
                        ? "Submitted Reports"
                        : "My Reports"
        );

        adapter = new ReportHistoryAdapter(
                this::viewReportPhoto
        );

        recyclerView.setLayoutManager(
                new LinearLayoutManager(requireContext())
        );

        recyclerView.setAdapter(adapter);

        btnBack.setOnClickListener(v -> {

            if (!getParentFragmentManager().isStateSaved()) {
                getParentFragmentManager().popBackStack();
            }
        });

        btnRefresh.setOnClickListener(v -> loadReports());

        loadReports();
    }

    // Verify the account role before retrieving reports.
    private void loadReports() {

        if (!isAdded()
                || getView() == null
                || loadingReports
                || loadingPhoto) {
            return;
        }

        FirebaseUser currentUser = auth.getCurrentUser();

        if (currentUser == null) {

            adapter.setReports(Collections.emptyList());
            tvStatus.setText("Please sign in first.");
            return;
        }

        final String userId = currentUser.getUid();
        final int generation = viewGeneration;

        loadingReports = true;

        adapter.setReports(Collections.emptyList());

        updateLoadingState();

        tvStatus.setText("Verifying account...");

        db.collection("users")
                .document(userId)
                .get(Source.SERVER)
                .addOnSuccessListener(document -> {

                    if (!isViewActive(generation)) {
                        return;
                    }

                    if (!isCurrentUser(userId)) {
                        showLoadError("Your session has changed.");
                        return;
                    }

                    String role = document.getString("role");

                    boolean validRole = adminMode
                            ? "FACILITIES_ADMIN".equals(role)
                            : "STUDENT_STAFF".equals(role);

                    if (!document.exists() || !validRole) {

                        showLoadError(
                                "You do not have permission "
                                        + "to view these reports."
                        );

                        return;
                    }

                    tvStatus.setText("Loading reports...");

                    retrieveReports(userId, generation);
                })
                .addOnFailureListener(error -> {

                    if (!isViewActive(generation)) {
                        return;
                    }

                    showLoadError(
                            "Unable to verify your account. "
                                    + "Please refresh and try again."
                    );
                });
    }

    // Retrieve the appropriate report collection.
    private void retrieveReports(
            String userId,
            int generation
    ) {

        ReportRepository.ReportsCallback callback =
                new ReportRepository.ReportsCallback() {

                    @Override
                    public void onSuccess(
                            List<StationReport> reports,
                            boolean isFromCache
                    ) {

                        if (!isViewActive(generation)) {
                            return;
                        }

                        if (!isCurrentUser(userId)) {
                            showLoadError(
                                    "Your session has changed."
                            );
                            return;
                        }

                        loadingReports = false;

                        adapter.setReports(reports);

                        updateLoadingState();

                        if (reports.isEmpty()) {

                            tvStatus.setText(
                                    isFromCache
                                            ? "No cached reports available."
                                            : adminMode
                                            ? "No reports have been submitted."
                                            : "You have not submitted any reports."
                            );

                        } else {

                            String countText =
                                    reports.size()
                                            + (reports.size() == 1
                                            ? " submitted report"
                                            : " submitted reports");

                            if (isFromCache) {
                                countText += " (cached data)";
                            }

                            tvStatus.setText(countText);
                        }
                    }

                    @Override
                    public void onFailure(String errorMessage) {

                        if (!isViewActive(generation)) {
                            return;
                        }

                        showLoadError(errorMessage);
                    }
                };

        if (adminMode) {

            reportRepository.getAllReports(callback);

        } else {

            reportRepository.getMyReports(callback);
        }
    }

    // Retrieve an individual photo only when requested.
    private void viewReportPhoto(StationReport report) {

        if (!isAdded()
                || getView() == null
                || loadingReports
                || loadingPhoto) {
            return;
        }

        FirebaseUser currentUser = auth.getCurrentUser();

        if (currentUser == null) {
            showMessage("Please sign in first.");
            return;
        }

        final String userId = currentUser.getUid();
        final int generation = viewGeneration;

        if (!adminMode
                && !userId.equals(report.getUserId())) {

            showMessage(
                    "You cannot access another user's photo."
            );

            return;
        }

        loadingPhoto = true;

        updateLoadingState();

        showMessage("Retrieving report photo...");

        reportRepository.getReportPhoto(
                report.getId(),
                new ReportRepository.PhotoCallback() {

                    @Override
                    public void onSuccess(
                            @Nullable byte[] photoBytes
                    ) {

                        if (!isViewActive(generation)) {
                            return;
                        }

                        loadingPhoto = false;

                        updateLoadingState();

                        if (!isCurrentUser(userId)) {

                            adapter.setReports(
                                    Collections.emptyList()
                            );

                            tvStatus.setText(
                                    "Your session has changed."
                            );

                            return;
                        }

                        if (photoBytes == null) {

                            showMessage(
                                    "No photo is attached to this report."
                            );

                            return;
                        }

                        // Inspect image dimensions before decoding.
                        BitmapFactory.Options bounds =
                                new BitmapFactory.Options();

                        bounds.inJustDecodeBounds = true;

                        BitmapFactory.decodeByteArray(
                                photoBytes,
                                0,
                                photoBytes.length,
                                bounds
                        );

                        if (bounds.outWidth <= 0
                                || bounds.outHeight <= 0
                                || !"image/jpeg".equals(
                                bounds.outMimeType
                        )) {

                            showMessage(
                                    "The attached photo is invalid."
                            );

                            return;
                        }

                        int sampleSize = 1;

                        while (Math.max(
                                bounds.outWidth / sampleSize,
                                bounds.outHeight / sampleSize
                        ) > 1280) {

                            sampleSize *= 2;
                        }

                        BitmapFactory.Options options =
                                new BitmapFactory.Options();

                        options.inSampleSize = sampleSize;

                        Bitmap bitmap =
                                BitmapFactory.decodeByteArray(
                                        photoBytes,
                                        0,
                                        photoBytes.length,
                                        options
                                );

                        if (bitmap == null) {

                            showMessage(
                                    "The attached photo could not be displayed."
                            );

                            return;
                        }

                        showPhotoDialog(report, bitmap);
                    }

                    @Override
                    public void onFailure(String errorMessage) {

                        if (!isViewActive(generation)) {
                            return;
                        }

                        loadingPhoto = false;

                        updateLoadingState();

                        if (!isCurrentUser(userId)) {

                            adapter.setReports(
                                    Collections.emptyList()
                            );

                            tvStatus.setText(
                                    "Your session has changed."
                            );

                            return;
                        }

                        showMessage(errorMessage);
                    }
                }
        );
    }

    // Display the retrieved photo in a dialog.
    private void showPhotoDialog(
            StationReport report,
            Bitmap bitmap
    ) {

        if (!isAdded()
                || getView() == null
                || !isResumed()) {

            bitmap.recycle();
            return;
        }

        if (photoDialog != null) {
            photoDialog.dismiss();
        }

        ImageView imageView = new ImageView(requireContext());

        imageView.setImageBitmap(bitmap);

        imageView.setScaleType(
                ImageView.ScaleType.FIT_CENTER
        );

        imageView.setAdjustViewBounds(true);

        imageView.setContentDescription(
                "Attached photo for " + report.getStationId()
        );

        int padding = (int) (
                16 * getResources()
                        .getDisplayMetrics().density
        );

        imageView.setPadding(
                padding,
                padding,
                padding,
                padding
        );

        int maxHeight = (int) (
                360 * getResources()
                        .getDisplayMetrics().density
        );

        imageView.setMaxHeight(maxHeight);

        photoDialog = new AlertDialog.Builder(requireContext())
                .setTitle(
                        report.getStationId() + " - Report Photo"
                )
                .setView(imageView)
                .setPositiveButton("Close", null)
                .create();

        photoDialog.setOnDismissListener(dialog -> {

            imageView.setImageDrawable(null);

            photoDialog = null;
        });

        photoDialog.show();
    }

    private void updateLoadingState() {

        boolean busy = loadingReports || loadingPhoto;

        if (progressReports != null) {

            progressReports.setVisibility(
                    busy ? View.VISIBLE : View.GONE
            );
        }

        if (btnRefresh != null) {
            btnRefresh.setEnabled(!busy);
        }
    }

    private void showLoadError(String message) {

        loadingReports = false;

        adapter.setReports(Collections.emptyList());

        updateLoadingState();

        tvStatus.setText(message);
    }

    private boolean isViewActive(int generation) {

        return isAdded()
                && getView() != null
                && generation == viewGeneration;
    }

    private boolean isCurrentUser(String expectedUserId) {

        FirebaseUser currentUser = auth.getCurrentUser();

        return currentUser != null
                && expectedUserId.equals(
                currentUser.getUid()
        );
    }

    private void showMessage(String message) {

        if (isAdded()) {

            Toast.makeText(
                    requireContext(),
                    message,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    public void onStop() {

        if (photoDialog != null) {
            photoDialog.dismiss();
        }

        super.onStop();
    }

    @Override
    public void onDestroyView() {

        viewGeneration++;

        if (photoDialog != null) {
            photoDialog.dismiss();
            photoDialog = null;
        }

        if (recyclerView != null) {
            recyclerView.setAdapter(null);
        }

        loadingReports = false;
        loadingPhoto = false;

        tvTitle = null;
        tvStatus = null;
        progressReports = null;
        btnRefresh = null;
        recyclerView = null;
        adapter = null;

        super.onDestroyView();
    }
}