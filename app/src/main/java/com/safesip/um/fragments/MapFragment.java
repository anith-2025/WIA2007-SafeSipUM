package com.safesip.um.fragments;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.Chip;
import com.safesip.um.R;

public class MapFragment extends Fragment {

    private ObjectAnimator compassFloatAnimator;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_map, container, false);

        LinearLayout headerLayout = view.findViewById(R.id.mapSearchLayout);
        FrameLayout mapCanvasContainer = view.findViewById(R.id.mapCanvasContainer);
        LinearLayout previewCard = view.findViewById(R.id.previewStationCard);
        LinearLayout centerBubble = view.findViewById(R.id.mapCenterBubble);
        ImageView ivCompass = view.findViewById(R.id.ivMapCompass);
        EditText etSearch = view.findViewById(R.id.etMapSearch);
        Chip chipWorking = view.findViewById(R.id.chipWorking);
        Chip chipLowPressure = view.findViewById(R.id.chipLowPressure);
        Chip chipOutOfOrder = view.findViewById(R.id.chipOutOfOrder);
        Button btnQuickReport = view.findViewById(R.id.btnQuickReportMap);

        // TODO (Member 3): Initialize campus map & filter stations by etSearch and status chips
        if (mapCanvasContainer != null && etSearch != null
                && chipWorking != null && chipLowPressure != null && chipOutOfOrder != null) {
            // Map & filter hooks ready for Member 3
        }

        if (btnQuickReport != null) {
            addSpringPress(btnQuickReport);
            btnQuickReport.setOnClickListener(v -> {
                // TODO (Member 3 / Member 4): Open report flow pre-selected with chosen station
            });
        }

        bounceIn(headerLayout, 0L);
        bounceIn(centerBubble, 90L);
        bounceIn(previewCard, 150L);

        if (ivCompass != null) {
            compassFloatAnimator = ObjectAnimator.ofPropertyValuesHolder(
                    ivCompass,
                    PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -4f, 4f)
            );
            compassFloatAnimator.setDuration(1500L);
            compassFloatAnimator.setRepeatCount(ObjectAnimator.INFINITE);
            compassFloatAnimator.setRepeatMode(ObjectAnimator.REVERSE);
            compassFloatAnimator.start();
        }

        return view;
    }

    private void bounceIn(View target, long delay) {
        if (target == null) return;
        target.setAlpha(0f);
        target.setScaleX(0.93f);
        target.setScaleY(0.93f);
        target.setTranslationY(22f);
        target.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setInterpolator(new OvershootInterpolator(1.3f))
                .setStartDelay(delay)
                .setDuration(360L)
                .start();
    }

    private void addSpringPress(View v) {
        v.setOnTouchListener((view, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90L).start();
            } else if (event.getAction() == android.view.MotionEvent.ACTION_UP
                    || event.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(new OvershootInterpolator(2.0f))
                        .setDuration(200L).start();
            }
            return false;
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (compassFloatAnimator != null) compassFloatAnimator.cancel();
    }
}