import { normalizeTaskSpacingMap } from './task-spacing';

describe('normalizeTaskSpacingMap', () => {
  const first = '958ffb47-7a9d-4b6b-8b1e-c4216c1bc41d';
  const second = '7ba2624d-7065-4a48-bbf3-9ab484091be3';

  it('preserves individual UUID-keyed spacing across a JSON round trip', () => {
    const saved = JSON.parse(JSON.stringify({ [first]: 160, [second]: 0 }));
    const restored = normalizeTaskSpacingMap(saved);
    expect(restored[first]).toBe(160);
    expect(restored[second]).toBe(0);
  });

  it('normalizes numeric strings, clamps to the editor range and ignores invalid values', () => {
    const restored = normalizeTaskSpacingMap({
      [first]: '600',
      [second]: '12.8',
      invalid: 'not a number',
      empty: '',
      missing: null,
    });
    expect(restored[first]).toBe(240);
    expect(restored[second]).toBe(13);
    expect(restored['invalid']).toBeUndefined();
    expect(restored['empty']).toBeUndefined();
    expect(restored['missing']).toBeUndefined();
    expect(Object.keys(normalizeTaskSpacingMap(undefined))).toEqual([]);
  });
});
