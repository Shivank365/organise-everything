package com.shivankar.organiseeverything.data;

/**
 * Whether a stored row is money leaving, or money moving inside the household.
 *
 * <p>Transfers and bill payments are stored, not dropped. A row that vanished
 * would be re-stored by the next scan and there would be no way to see why the
 * app had decided to ignore it; a row marked and explained can be audited, and
 * corrected if the match was wrong.
 */
public enum TxnKind {

    /** Money actually spent or received. The only kind a total counts. */
    EXPENSE,

    /** Both legs of a move between accounts of mine. Neither leg counts. */
    TRANSFER,

    /**
     * A debit from an account of mine that settles one of my cards. The card's
     * own spends were already counted; counting the settlement too would
     * double every rupee that passes over that card.
     */
    BILL_PAYMENT
}
