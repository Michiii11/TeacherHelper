/** Example IDs are UUID strings; unlike grading levels, they must not be coerced to numbers. */
export function normalizeTaskSpacingMap(
  input: Record<string, unknown> | null | undefined
): Record<string, number> {
  const normalized: Record<string, number> = Object.create(null);

  for (const [exampleId, value] of Object.entries(input ?? {})) {
    if (!exampleId || value == null || (typeof value !== 'number' && typeof value !== 'string')) continue;
    if (typeof value === 'string' && !value.trim()) continue;
    const spacing = Number(value);
    if (Number.isFinite(spacing)) {
      normalized[exampleId] = Math.max(0, Math.min(240, Math.round(spacing)));
    }
  }

  return normalized;
}
