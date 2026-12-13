# Locked authentication (0.4.2)

The existing `PinEntryModel` state machine gains a `biometric` flag on the `Unlock` step.

## Biometric first

When biometrics are enabled and available:

- The gate opens on a biometric view: a security shape with the Fingerprint glyph, a generic "Unlock with biometrics" title (Android may choose face or fingerprint), and "Use PIN".
- `claimAutomaticPrompt` allows one automatic `BiometricPrompt` per entry.
- Rotation, recomposition and state updates never prompt again.
- After a fallback, retrying is manual, through the keypad's fingerprint key.

## Late callbacks

Each prompt attempt has a token.

- `fallBackToPin()` and `clear()` advance the counter, which invalidates every older token.
- A success is accepted only for the current token, so a result that arrives after "Use PIN" cannot unlock.
- Recoverable failures leave Android's prompt open.
- An error, a cancellation or a lockout ends the attempt and shows the keypad.

The Keystore and `CryptoObject` checks are unchanged, and the model holds no Activity or prompt reference.

## PIN

`FolioPinIndicators`:

- Six reserved slots keep the width stable.
- Empty slots are tonal dots. Filled slots become primary capsules with a spring pop.
- An error tints the indicators and shakes them after a complete attempt only.
- The row is a single semantics node with the count label.

Reduced and Disabled motion land every state at once.

The Backspace key uses the official Fluent Backspace Filled glyph, auto-mirrored. It is vendored in `FluentSupplementIcons` from the library's pinned upstream revision, because the pinned subset lacks it. It is disabled while the PIN is empty.
