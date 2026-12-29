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

                    String userId = user.getUid();

                    if (!isCurrentUser(userId)) {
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
                            .document(userId)
                            .set(profile)
                            .addOnSuccessListener(unused -> {

                                if (!isCurrentUser(userId)) {
                                    return;
                                }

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

                                if (!isCurrentUser(userId)) {
                                    return;
                                }

                                user.delete()
                                        .addOnCompleteListener(task -> {

                                            FirebaseUser currentUser =
                                                    auth.getCurrentUser();

                                            if (currentUser != null
                                                    && !isCurrentUser(userId)) {
                                                return;
                                            }

                                            if (isCurrentUser(userId)) {
                                                auth.signOut();
                                            }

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
                .addOnSuccessListener(result -> {

                    FirebaseUser user = result.getUser();

                    if (user == null) {
                        callback.onFailure("Login failed.");
                        return;
                    }

                    if (!isCurrentUser(user.getUid())) {
                        return;
                    }

                    getCurrentProfile(callback);
                })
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

        String userId = user.getUid();

        db.collection("users")
                .document(userId)
                .get()
                .addOnSuccessListener(document -> {

                    if (!isCurrentUser(userId)) {
                        return;
                    }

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

                    if (!isCurrentUser(userId)) {
                        return;
                    }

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

    // Verify that an asynchronous operation still belongs
    // to the currently authenticated user.
    private boolean isCurrentUser(String expectedUserId) {
        FirebaseUser currentUser = auth.getCurrentUser();

        return currentUser != null
                && expectedUserId != null
                && expectedUserId.equals(currentUser.getUid());
    }

    // Logout the current user
    public void logout() {
        auth.signOut();
    }
}
