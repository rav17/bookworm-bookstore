const wholeNumberPattern = /^\d+$/;

export const quantityErrorMessage = "Enter a whole number of 1 or more.";

/** Returns the accepted positive whole-number basket quantity, or null when the text is not one. */
export function parseQuantity(text: string): number | null {
  const trimmed = text.trim();
  if (!wholeNumberPattern.test(trimmed)) {
    return null;
  }
  const quantity = Number(trimmed);
  return Number.isSafeInteger(quantity) && quantity >= 1 ? quantity : null;
}
