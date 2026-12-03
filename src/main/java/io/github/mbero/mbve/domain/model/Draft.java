package io.github.mbero.mbve.domain.model;

/**
 * The storyboard of one local note, written without the broker and the database: {@code outcome} is
 * {@code script_ready} with a storyboard, or {@code refused} or {@code failed} with the reason.
 */
public record Draft(String note, String outcome, Storyboard storyboard, String reason) {
}
