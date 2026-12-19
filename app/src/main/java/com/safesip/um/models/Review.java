package com.safesip.um.models;

public class Review {
    public String stationId;
    public String location;
    public String reviewText;
    public float rating;        // 1 to 5 stars
    public int userPriority;    // Optional: 1 (Highest) to 4 (Lowest), 0 if not provided

    public Review(String stationId, String location, String reviewText, float rating, int userPriority) {
        this.stationId = stationId;
        this.location = location;
        this.reviewText = reviewText;
        this.rating = rating;
        this.userPriority = userPriority;
    }
}