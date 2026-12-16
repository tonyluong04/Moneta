/**
 * Form rules that mirror the backend's bean validation, so the user hears about a
 * bad value before the request rather than from a 400 after it.
 */

/** Mirrors @NotNull + @DecimalMin("0.00") + @Digits(integer = 13, fraction = 2). */
export function validateRequiredAmount(value: string): true | string {
  const trimmed = value.trim();
  if (trimmed === '') return 'Enter an amount';
  if (!/^\d{1,13}(\.\d{1,2})?$/.test(trimmed)) return 'Use a positive number, max 2 decimals';
  return true;
}

/** Mirrors interestRate's @DecimalMin("0.00") + @Digits(integer = 3, fraction = 2). Blank is fine. */
export function validateInterestRate(value: string): true | string {
  const trimmed = value.trim();
  if (trimmed === '') return true;
  if (!/^\d{1,3}(\.\d{1,2})?$/.test(trimmed)) return 'Use 0 to 999.99, max 2 decimals';
  return true;
}

/** Mirrors @NotBlank + @Size(max = 100) on name. */
export function validateName(value: string): true | string {
  const trimmed = value.trim();
  if (trimmed === '') return 'Enter a name';
  if (trimmed.length > 100) return 'Keep it to 100 characters';
  return true;
}

/**
 * Mirrors @Size(max = 20) on tickerSymbol, plus the service's own "required for a
 * live-priced category".
 *
 * Deliberately no pattern. Yahoo's format spans AAPL, CBA.AX, BRK-B, 7203.T and
 * BTC-USD, so any regex tight enough to catch a typo would reject something real —
 * and a ticker that does not exist is reported properly by the price refresh.
 */
export function validateTicker(value: string): true | string {
  const trimmed = value.trim();
  if (trimmed === '') return 'Enter a ticker symbol';
  if (trimmed.length > 20) return 'Keep it to 20 characters';
  return true;
}

/** Mirrors @DecimalMin("0", exclusive) + @Digits(integer = 14, fraction = 10). */
export function validateQuantity(value: string): true | string {
  const trimmed = value.trim();
  if (trimmed === '') return 'Enter a quantity';
  if (!/^\d{1,14}(\.\d{1,10})?$/.test(trimmed)) return 'Use a positive number, max 10 decimals';
  if (Number(trimmed) === 0) return 'Quantity must be more than zero';
  return true;
}
