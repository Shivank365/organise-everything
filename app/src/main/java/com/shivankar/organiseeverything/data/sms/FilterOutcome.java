package com.shivankar.organiseeverything.data.sms;

/**
 * Three outcomes, not two, because an OTP has to be rejected without ever
 * being stored.
 */
public enum FilterOutcome {

    /** Nothing kept, not even for review. OTPs and promotions. */
    DISCARD,

    /** Body kept for triage: something worth a human glance, not a total. */
    REVIEW,

    /** Passed on to be parsed into an expense. */
    ACCEPT
}
