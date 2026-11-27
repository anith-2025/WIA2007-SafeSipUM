package com.safesip.um.models;

public class UserProfile {

    private String name;
    private String email;
    private String role;
    private String campusLocation;
    private int reportsSubmitted;

    public UserProfile() {
    }

    public UserProfile(String name, String email, String role, String campusLocation, int reportsSubmitted) {
        this.name = name;
        this.email = email;
        this.role = role;
        this.campusLocation = campusLocation;
        this.reportsSubmitted = reportsSubmitted;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getCampusLocation() {
        return campusLocation;
    }

    public void setCampusLocation(String campusLocation) {
        this.campusLocation = campusLocation;
    }

    public int getReportsSubmitted() {
        return reportsSubmitted;
    }

    public void setReportsSubmitted(int reportsSubmitted) {
        this.reportsSubmitted = reportsSubmitted;
    }

    public boolean isAdmin() {
        return "FACILITIES_ADMIN".equalsIgnoreCase(role) || "ADMIN".equalsIgnoreCase(role);
    }
}