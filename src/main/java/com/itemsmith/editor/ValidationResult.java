package com.itemsmith.editor;

/**
 * Outcome of validating an incoming edit.
 *
 * <p>There is no partial success on purpose. A half-applied edit would leave the item in a
 * state that is neither the old one nor the one the staff member saw in the preview, and
 * nobody could say which. Either the whole stack is written, or nothing is.</p>
 *
 * @param ok         true when the edit may be written
 * @param messageKey translation key describing the refusal, null when {@code ok}
 * @param detail     component id or value that caused the refusal, may be null
 */
public record ValidationResult(boolean ok, String messageKey, String detail) {

    private static final ValidationResult ACCEPTED = new ValidationResult(true, null, null);

    public static ValidationResult accepted() {
        return ACCEPTED;
    }

    public static ValidationResult rejected(String messageKey) {
        return new ValidationResult(false, messageKey, null);
    }

    public static ValidationResult rejected(String messageKey, String detail) {
        return new ValidationResult(false, messageKey, detail);
    }
}
