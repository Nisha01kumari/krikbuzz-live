package com.krikbuzz.backend.ask;

import java.util.Locale;

/** The only things "Ask the match" can answer. The AI may pick one of these and nothing else. */
public enum Intent {
    TOP_SCORER, TOP_WICKET_TAKER, CURRENT_SCORE, RUN_RATE, WICKETS,
    BOUNDARIES_COUNT, SIXES_COUNT, LAST_N_BALLS, OVER_SUMMARY, UNSUPPORTED;

    /** Anything that is not on the list becomes UNSUPPORTED (fail closed). */
    static Intent fromName(String name) {
        if (name == null) {
            return UNSUPPORTED;
        }
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return UNSUPPORTED;
        }
    }
}