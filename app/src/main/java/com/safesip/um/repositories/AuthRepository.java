package com.safesip.um.repositories;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.safesip.um.models.UserProfile;

import java.util.HashMap;
import java.util.Map;

public class AuthRepository {

    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    public AuthRepository() {
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
    }

    public interface AuthCallback {
        void onSuccess(UserProfile profile);
        void onFailure(String errorMessage);
    }

    // Register a new user
    public void register(String name, String email,
                         String password, String campusLocation,
                         AuthCallback callback) {

        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {

                    FirebaseUser user = result.getUser();

                    if (user == null) {
                        callback.onFailure("Registration failed.");
                        return;
                    }

                    String registeredEmail = user.getEmail();

                    Map<String, Object> profile = new HashMap<>();

                    profile.put("name", name);
                    profile.put("email", registeredEmail);
                    profile.put("role", "STUDENT_STAFF");
                    profile.put("campusLocation", campusLocation);
                    profile.put("reportsSubmitted", 0);

                    db.collection("users")
                            .document(user.getUid())
                            .set(profile)
                            .addOnSuccessListener(unused -> {

                                UserProfile userProfile =
                                        new UserProfile(
                                                name,
                                                registeredEmail,
                                                "STUDENT_STAFF",
                                                campusLocation,
                                                0
                                        );

                                callback.onSuccess(userProfile);

                            })
                            .addOnFailureListener(error -> {
                                user.delete()
                                        .addOnCompleteListener(task -> {
                                            auth.signOut();

                                            if (task.isSuccessful()) {
                                                callback.onFailure(
                                                        "Could not save profile. Please register again."
                                                );
                                            } else {
                                                callback.onFailure(
                                                        "Account created but profile setup failed. Contact support."
                                                );
                                            }
                                        });
                            });

                })
                .addOnFailureListener(error ->
                        callback.onFailure(error.getMessage()));
    }

    // Login an existing user
    public void login(String email, String password,
                      AuthCallback callback) {

        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result ->
                        getCurrentProfile(callback))
                .addOnFailureListener(error ->
                        callback.onFailure(error.getMessage()));
    }

    // Retrieve the authenticated user's profile
    public void getCurrentProfile(AuthCallback callback) {

        FirebaseUser user = auth.getCurrentUser();

        if (user == null) {
            callback.onFailure("No authenticated user.");
            return;
        }

        db.collection("users")
                .document(user.getUid())
                .get()
                .addOnSuccessListener(document -> {

                    if (!document.exists()) {
                        auth.signOut();
                        callback.onFailure("User profile not found.");
                        return;
                    }

                    String name = document.getString("name");
                    String email = document.getString("email");
                    String role = document.getString("role");
                    String campus = document.getString("campusLocation");

                    Long count = document.getLong("reportsSubmitted");

                    int reportsSubmitted =
                            count == null ? 0 : count.intValue();

                    UserProfile profile = new UserProfile(
                            name,
                            email,
                            role,
                            campus,
                            reportsSubmitted
                    );

                    callback.onSuccess(profile);

                })
                .addOnFailureListener(error -> {
                    auth.signOut();
                    callback.onFailure(error.getMessage());
                });
    }

    // Check whether a user is authenticated
    public boolean isLoggedIn() {
        return auth.getCurrentUser() != null;
    }

    // Retrieve the authenticated user's unique ID
    public String getCurrentUserId() {

        FirebaseUser user = auth.getCurrentUser();

        return user == null ? null : user.getUid();
    }

    // Logout the current user
    public void logout() {
        auth.signOut();
    }
}
