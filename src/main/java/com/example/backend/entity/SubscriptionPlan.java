package com.example.backend.entity;

public enum SubscriptionPlan {
    FREE(10, 0, "Basic doctor profile", "Up to 10 appointments per month"),
    PRO(50, 499, "Higher appointment limit (50/month)", "Better profile visibility & basic statistics"),
    PREMIUM(Integer.MAX_VALUE, 999, "Unlimited appointments", "Advanced statistics & featured profile");

    private final int monthlyLimit;
    private final int priceInr;
    private final String headline;
    private final String description;

    SubscriptionPlan(int monthlyLimit, int priceInr, String headline, String description) {
        this.monthlyLimit = monthlyLimit;
        this.priceInr = priceInr;
        this.headline = headline;
        this.description = description;
    }

    public int getMonthlyLimit() {
        return monthlyLimit;
    }

    public int getPriceInr() {
        return priceInr;
    }

    public String getHeadline() {
        return headline;
    }

    public String getDescription() {
        return description;
    }
}
