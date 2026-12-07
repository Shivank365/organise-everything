package com.shivankar.organiseeverything.data.parse;

/**
 * Which way the money went.
 *
 * <p>Taken from the bank's own verb, never from the card type: HDFC's alert
 * for a credit card says "BLOCK DC", so the DC and CC tokens are noise.
 */
public enum Direction {
    DEBIT,
    CREDIT
}
