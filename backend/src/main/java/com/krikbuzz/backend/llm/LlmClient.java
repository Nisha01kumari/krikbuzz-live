package com.krikbuzz.backend.llm;

import java.time.Duration;
import java.util.Optional;

/** Talks to a language model. Returns empty if the model could not answer in time. */
public interface LlmClient {

    /**
     * @param system   instructions for the model (its role and the output format)
     * @param user     the actual input
     * @param jsonOnly true when the reply must be a JSON object
     * @return the model's text, or empty on any problem (no key, timeout, HTTP error, bad reply)
     */
    Optional<String> complete(String system, String user, boolean jsonOnly);

    /**
     * Same call, but the caller picks the temperature and the timeout.
     * Fakes in tests only implement the 3-argument method; this one falls back to it.
     */
    default Optional<String> complete(String system, String user, boolean jsonOnly,
                                      double temperature, Duration timeout) {
        return complete(system, user, jsonOnly);
    }
}