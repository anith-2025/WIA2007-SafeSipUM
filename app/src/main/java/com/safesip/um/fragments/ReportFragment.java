package com.safesip.um.fragments;

import android.content.res.ColorStateList;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.ImageView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import com.safesip.um.utils.ReportPhotoHelper;
import java.io.File;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.safesip.um.R;
import com.safesip.um.models.WaterStation;
import com.safesip.um.repositories.ReportRepository;
import com.safesip.um.repositories.StationRepository;

import java.util.ArrayList;
import java.util.List;

public class ReportFragment extends Fragment {

    private String selectedCategory = "Low Pressure";
    private String pendingStationId;
    private int stationListenerGeneration = 0;
    private LinearLayout layoutPhotoPreview;
    private ImageView ivReportPhoto;
    private TextView tvPhotoStatus;
    private MaterialButton btnRemovePhoto;
    private byte[] selectedPhoto;
    private String selectedPhotoOwnerUid;
    private String pendingPhotoOwnerUid;
    private File cameraFile;
    private boolean processingPhoto;

    private final ActivityResultLauncher<String> galleryLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.GetContent(), uri -> {

                        String ownerUid = pendingPhotoOwnerUid;
                        pendingPhotoOwnerUid = null;

                        if (uri != null) {
                            processPhoto(uri, null, ownerUid);
                        }
                    });

    private final ActivityResultLauncher<Uri> cameraLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.TakePicture(), success -> {

                        File file = cameraFile;
                        String ownerUid = pendingPhotoOwnerUid;

                        cameraFile = null;
                        pendingPhotoOwnerUid = null;

                        if (file == null) return;

                        if (success && isAdded()
                                && isPhotoOwnerCurrent(ownerUid)) {

                            try {
                                processPhoto(
                                        ReportPhotoHelper.getCameraUri(
                                                requireContext(), file),
                                        file,
                                        ownerUid
                                );
                            } catch (Exception error) {
                                file.delete();
                                showMessage("Unable to open captured photo.");
                            }

                        } else {
                            file.delete();
                        }
                    });

    @Override
    public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) {
            pendingPhotoOwnerUid =
                    state.getString("pendingPhotoOwnerUid");
            String name = state.getString("cameraFileName");
            if (name != null && name.matches("station_[a-zA-Z0-9_-]+\\.jpg")) {
                cameraFile = new File(new File(requireContext().getCacheDir(), "report_photos"), name);
            }
        }
    }

    private Spinner spinnerStation;
    private RatingBar ratingBar;
    private EditText etFeedbackNote;
    private Button btnSubmitReport;
    private MaterialButton btnMediaCapture;

    private MaterialButton btnBrokenCooler;
    private MaterialButton btnLowPressure;
    private MaterialButton btnDirtyFilter;
    private MaterialButton btnLeakingTap;

    private final List<WaterStation> stations = new ArrayList<>();

    private StationRepository stationRepository;
    private ReportRepository reportRepository;
    private ListenerRegistration stationListener;

    private boolean isSubmitting = false;
    private boolean stationsAvailable = false;

    private int viewGeneration = 0;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(
                R.layout.fragment_report,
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

        stationRepository = new StationRepository();
        reportRepository = new ReportRepository();

        LinearLayout pillHeader =
                view.findViewById(R.id.pillReportHeader);

        TextView tvTitle =
                view.findViewById(R.id.tvReportTitle);

        LinearLayout formCard =
                view.findViewById(R.id.cardReportForm);

        spinnerStation =
                view.findViewById(R.id.spinnerWaterStation);

        btnBrokenCooler =
                view.findViewById(R.id.btnBrokenCooler);

        btnLowPressure =
                view.findViewById(R.id.btnLowPressure);

        btnDirtyFilter =
                view.findViewById(R.id.btnDirtyFilter);

        btnLeakingTap =
                view.findViewById(R.id.btnLeakingTap);

        ratingBar =
                view.findViewById(R.id.ratingBar);

        etFeedbackNote =
                view.findViewById(R.id.etFeedbackNote);

        btnMediaCapture =
                view.findViewById(R.id.btnMediaCapture);

        btnSubmitReport =
                view.findViewById(R.id.btnSubmitReport);

        if (savedInstanceState != null) {
            selectedCategory = savedInstanceState.getString(
                    "selectedCategory",
                    "Low Pressure"
            );

            pendingStationId = savedInstanceState.getString(
                    "selectedStationId"
            );
        }

        showStationPlaceholder("Loading water stations...");

        setupCategoryButton(btnBrokenCooler, "Broken Cooler");
        setupCategoryButton(btnLowPressure, "Low Pressure");
        setupCategoryButton(btnDirtyFilter, "Dirty Filter");
        setupCategoryButton(btnLeakingTap, "Leaking Tap");

        updateCategorySelection();

        getParentFragmentManager()
                .setFragmentResultListener(
                        "selected_water_station",
                        getViewLifecycleOwner(),
                        (requestKey, result) -> {

                            pendingStationId =
                                    result.getString("stationId");

                            applyPendingStationSelection();
                        }
                );

        layoutPhotoPreview = view.findViewById(R.id.layoutPhotoPreview);
        ivReportPhoto = view.findViewById(R.id.ivReportPhoto);
        tvPhotoStatus = view.findViewById(R.id.tvPhotoStatus);
        btnRemovePhoto = view.findViewById(R.id.btnRemovePhoto);
        addSpringBounce(btnMediaCapture);
        btnMediaCapture.setOnClickListener(v -> choosePhoto());
        btnRemovePhoto.setOnClickListener(v -> {
            clearSelectedPhoto();
            renderPhoto();
        });
        renderPhoto();

        addSpringBounce(btnSubmitReport);

        btnSubmitReport.setOnClickListener(v ->
                submitReport()
        );

        updateFormControls();

        bounceIn(pillHeader, 0L);
        bounceIn(tvTitle, 60L);
        bounceIn(formCard, 120L);
    }

    @Override
    public void onStart() {
        super.onStart();
        renderPhoto();
        startStationListener();
    }

    @Override
    public void onStop() {
        stopStationListener();
        super.onStop();
    }

    private void startStationListener() {

        stopStationListener();

        final int generation = viewGeneration;
        final int listenerRequest = stationListenerGeneration;

        stationListener = stationRepository.listenToStations(
                new StationRepository.StationsCallback() {

                    @Override
                    public void onSuccess(
                            @NonNull List<WaterStation> loadedStations,
                            boolean isFromCache
                    ) {

                        if (!isViewActive(generation)
                                || listenerRequest != stationListenerGeneration) {
                            return;
                        }

                        populateStations(loadedStations);
                    }

                    @Override
                    public void onFailure(
                            @NonNull String errorMessage
                    ) {

                        if (!isViewActive(generation)
                                || listenerRequest != stationListenerGeneration) {
                            return;
                        }

                        String currentId = getSelectedStationId();

                        if (currentId != null
                                && pendingStationId == null) {
                            pendingStationId = currentId;
                        }

                        stations.clear();
                        stationsAvailable = false;

                        showStationPlaceholder(
                                "Unable to load stations"
                        );

                        updateFormControls();

                        showMessage(errorMessage);
                    }
                }
        );
    }

    private void stopStationListener() {

        stationListenerGeneration++;

        if (stationListener != null) {
            stationListener.remove();
            stationListener = null;
        }
    }

    private void populateStations(
            List<WaterStation> loadedStations
    ) {

        String previousStationId = getSelectedStationId();

        stations.clear();
        stations.addAll(loadedStations);

        if (stations.isEmpty()) {

            if (pendingStationId == null) {
                pendingStationId = previousStationId;
            }

            stationsAvailable = false;

            showStationPlaceholder(
                    "No water stations available"
            );

            updateFormControls();
            return;
        }

        List<String> stationNames = new ArrayList<>();

        stationNames.add("Select a water station");

        for (WaterStation station : stations) {

            stationNames.add(
                    station.getId() + " - " + station.getName()
            );
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_item,
                stationNames
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerStation.setAdapter(adapter);

        stationsAvailable = true;

        if (pendingStationId != null) {
            applyPendingStationSelection();
        } else if (previousStationId != null) {
            selectStationById(previousStationId);
        }

        updateFormControls();
    }

    private void showStationPlaceholder(String message) {

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_item,
                new String[]{message}
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerStation.setAdapter(adapter);
        spinnerStation.setEnabled(false);
    }

    private void applyPendingStationSelection() {

        if (pendingStationId == null
                || !stationsAvailable
                || spinnerStation == null) {
            return;
        }

        String requestedStationId = pendingStationId;

        pendingStationId = null;

        if (!selectStationById(requestedStationId)) {

            spinnerStation.setSelection(0);

            showMessage(
                    "The requested station is unavailable. "
                            + "Please select another station."
            );
        }
    }

    private boolean selectStationById(String stationId) {

        for (int i = 0; i < stations.size(); i++) {

            if (stations.get(i).getId().equals(stationId)) {

                spinnerStation.setSelection(i + 1);
                return true;
            }
        }

        return false;
    }

    @Nullable
    private String getSelectedStationId() {

        if (spinnerStation == null ||
                !stationsAvailable) {
            return null;
        }

        int position =
                spinnerStation.getSelectedItemPosition() - 1;

        if (position < 0 || position >= stations.size()) {
            return null;
        }

        return stations.get(position).getId();
    }

    // Check whether the attachment belongs to the current account.
    private boolean isPhotoOwnerCurrent(String ownerUid) {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        return user != null
                && ownerUid != null
                && ownerUid.equals(user.getUid());
    }

    // Clear both the attachment and its ownership information.
    private void clearSelectedPhoto() {
        selectedPhoto = null;
        selectedPhotoOwnerUid = null;
    }

    private void choosePhoto() {

        if (processingPhoto || isSubmitting
                || pendingPhotoOwnerUid != null) {
            return;
        }

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            showMessage("Please sign in before attaching a photo.");
            return;
        }

        final String ownerUid = user.getUid();

        new AlertDialog.Builder(requireContext())
                .setTitle("Attach station photo")
                .setItems(
                        new String[]{"Take photo", "Choose from gallery"},
                        (dialog, which) -> {

                            if (!isPhotoOwnerCurrent(ownerUid)) {
                                clearSelectedPhoto();
                                renderPhoto();
                                showMessage("Your account has changed.");
                                return;
                            }

                            pendingPhotoOwnerUid = ownerUid;

                            try {
                                if (which == 0) {

                                    cameraFile =
                                            ReportPhotoHelper.createCameraFile(
                                                    requireContext());

                                    cameraLauncher.launch(
                                            ReportPhotoHelper.getCameraUri(
                                                    requireContext(),
                                                    cameraFile));

                                } else {
                                    galleryLauncher.launch("image/*");
                                }

                            } catch (Exception error) {

                                if (cameraFile != null) {
                                    cameraFile.delete();
                                }

                                cameraFile = null;
                                pendingPhotoOwnerUid = null;

                                showMessage(
                                        "Unable to open camera or gallery.");
                            }
                        })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void processPhoto(
            Uri uri,
            File temporaryFile,
            String ownerUid) {

        if (!isAdded()
                || processingPhoto
                || !isPhotoOwnerCurrent(ownerUid)) {

            if (temporaryFile != null) {
                temporaryFile.delete();
            }

            return;
        }

        Context context =
                requireContext().getApplicationContext();

        processingPhoto = true;
        updateFormControls();

        new Thread(() -> {

            byte[] result = null;

            try {

                result = ReportPhotoHelper.compressPhoto(
                        context, uri);

            } catch (Exception error) {

                android.util.Log.w(
                        "SafeSipPhoto",
                        "Photo processing failed",
                        error);

            } finally {

                if (temporaryFile != null) {
                    temporaryFile.delete();
                }
            }

            final byte[] photo = result;

            new android.os.Handler(
                    android.os.Looper.getMainLooper()
            ).post(() -> {

                processingPhoto = false;

                if (!isAdded()) {
                    return;
                }

                if (!isPhotoOwnerCurrent(ownerUid)) {

                    clearSelectedPhoto();

                    renderPhoto();
                    updateFormControls();

                    return;
                }

                if (photo != null) {
                    selectedPhoto = photo;
                    selectedPhotoOwnerUid = ownerUid;
                }

                renderPhoto();
                updateFormControls();

                if (photo == null) {
                    showMessage(
                            "Unable to process photo. "
                                    + "Please try another image.");
                }
            });

        }, "SafeSipPhotoProcessor").start();
    }



    private void renderPhoto() {

        if (selectedPhoto != null
                && !isPhotoOwnerCurrent(selectedPhotoOwnerUid)) {

            clearSelectedPhoto();
        }

        if (layoutPhotoPreview == null) return;
        layoutPhotoPreview.setVisibility(selectedPhoto == null ? View.GONE : View.VISIBLE);
        if (selectedPhoto == null) {
            ivReportPhoto.setImageDrawable(null);
        } else {
            ivReportPhoto.setImageBitmap(BitmapFactory.decodeByteArray(selectedPhoto, 0, selectedPhoto.length));
            tvPhotoStatus.setText("Photo selected (" + ((selectedPhoto.length + 1023) / 1024) + " KiB)");
        }
    }


    private void submitReport() {

        if (isSubmitting || processingPhoto
                || pendingPhotoOwnerUid != null) {
            return;
        }

        if (selectedPhoto != null
                && !isPhotoOwnerCurrent(selectedPhotoOwnerUid)) {

            clearSelectedPhoto();
            renderPhoto();
            updateFormControls();

            showMessage(
                    "Your account has changed. "
                            + "Please attach the photo again.");

            return;
        }

        String stationId = getSelectedStationId();

        double rating = ratingBar.getRating();

        String feedback =
                etFeedbackNote.getText().toString().trim();

        String photoUrl = "";

        String validationError =
                ReportRepository.validateReportInput(
                        stationId,
                        selectedCategory,
                        rating,
                        feedback,
                        photoUrl
                );

        if (validationError != null) {
            showMessage(validationError);
            return;
        }

        final byte[] photoToSubmit = selectedPhoto;

        isSubmitting = true;
        updateFormControls();

        final int generation = viewGeneration;

        reportRepository.submitReport(
                stationId,
                selectedCategory,
                rating,
                feedback,
                photoUrl,
                photoToSubmit,
                new ReportRepository.SubmitCallback() {

                    @Override
                    public void onSuccess(String reportId) {

                        isSubmitting = false;

                        if (selectedPhoto == photoToSubmit) {
                            clearSelectedPhoto();
                        }

                        if (!isViewActive(generation)) {
                            renderPhoto();
                            updateFormControls();
                            return;
                        }

                        etFeedbackNote.setText("");
                        ratingBar.setRating(4.0f);

                        selectedCategory = "Low Pressure";
                        updateCategorySelection();

                        pendingStationId = null;
                        spinnerStation.setSelection(0);

                        renderPhoto();
                        updateFormControls();

                        showMessage(
                                photoToSubmit != null
                                        ? "Report and photo submitted successfully!"
                                        : "Report submitted successfully!"
                        );
                    }

                    @Override
                    public void onFailure(String errorMessage) {

                        isSubmitting = false;
                        updateFormControls();

                        if (!isViewActive(generation)) {
                            return;
                        }

                        showMessage(errorMessage);
                    }
                }
        );
    }


    private void updateFormControls() {

        if (btnSubmitReport == null) {
            return;
        }

        spinnerStation.setEnabled(
                stationsAvailable && !isSubmitting
        );

        btnSubmitReport.setEnabled(
                stationsAvailable && !isSubmitting
        );

        btnSubmitReport.setText(
                isSubmitting
                        ? "Submitting..."
                        : "Submit Report"
        );

        btnBrokenCooler.setEnabled(!isSubmitting);
        btnLowPressure.setEnabled(!isSubmitting);
        btnDirtyFilter.setEnabled(!isSubmitting);
        btnLeakingTap.setEnabled(!isSubmitting);

        ratingBar.setEnabled(!isSubmitting);
        etFeedbackNote.setEnabled(!isSubmitting);
        btnMediaCapture.setEnabled(!isSubmitting && !processingPhoto);
        btnMediaCapture.setText(processingPhoto ? "Processing photo..." : "Attach Station Photo");
        btnRemovePhoto.setEnabled(!isSubmitting && !processingPhoto);
        btnSubmitReport.setEnabled(stationsAvailable && !isSubmitting && !processingPhoto);
    }

    private void updateCategorySelection() {

        updateCategoryStyle(
                btnBrokenCooler,
                "Broken Cooler",
                "#67C4B2"
        );

        updateCategoryStyle(
                btnLowPressure,
                "Low Pressure",
                "#7AB8F5"
        );

        updateCategoryStyle(
                btnDirtyFilter,
                "Dirty Filter",
                "#E8C568"
        );

        updateCategoryStyle(
                btnLeakingTap,
                "Leaking Tap",
                "#F0A586"
        );
    }

    private void updateCategoryStyle(
            MaterialButton button,
            String category,
            String defaultStrokeColor
    ) {

        boolean selected =
                category.equals(selectedCategory);

        float density =
                getResources().getDisplayMetrics().density;

        button.setSelected(selected);

        button.setStrokeWidth(
                Math.round((selected ? 3f : 1.5f) * density)
        );

        button.setStrokeColor(
                ColorStateList.valueOf(
                        Color.parseColor(
                                selected
                                        ? "#1E6BB8"
                                        : defaultStrokeColor
                        )
                )
        );

        button.setContentDescription(
                category + (selected ? ", selected" : "")
        );
    }

    private void setupCategoryButton(
            MaterialButton button,
            String categoryName
    ) {

        if (button == null) return;

        button.setOnClickListener(v -> {

            selectedCategory = categoryName;

            updateCategorySelection();

            v.animate()
                    .scaleX(0.92f)
                    .scaleY(0.92f)
                    .setDuration(85L)
                    .withEndAction(() -> v.animate()
                            .scaleX(1.04f)
                            .scaleY(1.04f)
                            .setInterpolator(
                                    new OvershootInterpolator(2.2f)
                            )
                            .setDuration(180L)
                            .withEndAction(() -> v.animate()
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .setDuration(120L)
                                    .start())
                            .start())
                    .start();
        });
    }

    private void addSpringBounce(View view) {

        view.setOnTouchListener((v, event) -> {

            if (event.getAction() ==
                    android.view.MotionEvent.ACTION_DOWN) {

                v.animate()
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(90L)
                        .start();

            } else if (
                    event.getAction() ==
                            android.view.MotionEvent.ACTION_UP
                            || event.getAction() ==
                            android.view.MotionEvent.ACTION_CANCEL
            ) {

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
                        new OvershootInterpolator(1.3f)
                )
                .setStartDelay(delay)
                .setDuration(360L)
                .start();
    }

    private boolean isViewActive(int generation) {

        return isAdded()
                && getView() != null
                && generation == viewGeneration;
    }

    private void showMessage(String message) {

        if (isAdded() && getView() != null) {

            Toast.makeText(
                    requireContext(),
                    message,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {

        outState.putString(
                "pendingPhotoOwnerUid",
                pendingPhotoOwnerUid
        );

        super.onSaveInstanceState(outState);
        if (cameraFile != null) outState.putString("cameraFileName", cameraFile.getName());

        outState.putString(
                "selectedCategory",
                selectedCategory
        );

        String stationId = getSelectedStationId();

        outState.putString(
                "selectedStationId",
                pendingStationId != null
                        ? pendingStationId
                        : stationId
        );
    }

    @Override
    public void onDestroyView() {

        stopStationListener();

        String stationId = getSelectedStationId();

        if (pendingStationId == null) {
            pendingStationId = stationId;
        }

        viewGeneration++;

        stations.clear();
        stationsAvailable = false;

        spinnerStation = null;
        ratingBar = null;
        etFeedbackNote = null;
        btnSubmitReport = null;
        btnMediaCapture = null;
        layoutPhotoPreview = null;
        ivReportPhoto = null;
        tvPhotoStatus = null;
        btnRemovePhoto = null;

        btnBrokenCooler = null;
        btnLowPressure = null;
        btnDirtyFilter = null;
        btnLeakingTap = null;

        super.onDestroyView();
    }
}
