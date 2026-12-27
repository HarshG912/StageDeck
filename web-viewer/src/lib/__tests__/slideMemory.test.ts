import { describe, expect, it, vi } from "vitest";
import {
  evictOutsideWindow,
  getPrivacyWindow,
  revokeAllSlides,
} from "../slideMemory";

describe("slideMemory (Privacy Mode 1-slide lookahead)", () => {
  it("keeps at most 2 slides [N, N+1] in window", () => {
    expect(getPrivacyWindow(1, 10)).toEqual([1, 2]);
    expect(getPrivacyWindow(5, 10)).toEqual([5, 6]);
    expect(getPrivacyWindow(10, 10)).toEqual([10]);
    expect(getPrivacyWindow(1, 1)).toEqual([1]);
    expect(getPrivacyWindow(1, 0)).toEqual([]);
  });

  it("revokes N-1 immediately when advancing from N to N+1", () => {
    const revokeSpy = vi.fn();
    const initial = new Map<number, string>([
      [1, "blob:slide-1"],
      [2, "blob:slide-2"],
    ]);

    const nextWindow = getPrivacyWindow(2, 10); // [2, 3]
    const afterEvict = evictOutsideWindow(initial, nextWindow, revokeSpy);

    expect(revokeSpy).toHaveBeenCalledTimes(1);
    expect(revokeSpy).toHaveBeenCalledWith("blob:slide-1");
    expect(Array.from(afterEvict.keys())).toEqual([2]);
    expect(afterEvict.size).toBeLessThanOrEqual(2);
  });

  it("revokes all non-window slides on GOTO jump", () => {
    const revokeSpy = vi.fn();
    const current = new Map<number, string>([
      [2, "blob:slide-2"],
      [3, "blob:slide-3"],
    ]);

    const nextWindow = getPrivacyWindow(8, 10); // [8, 9]
    const afterEvict = evictOutsideWindow(current, nextWindow, revokeSpy);

    expect(revokeSpy).toHaveBeenCalledTimes(2);
    expect(afterEvict.size).toBe(0);
  });

  it("revokes every slide on session termination", () => {
    const revokeSpy = vi.fn();
    const current = new Map<number, string>([
      [1, "blob:slide-1"],
      [2, "blob:slide-2"],
      [3, "blob:slide-3"],
    ]);

    const cleared = revokeAllSlides(current, revokeSpy);
    expect(revokeSpy).toHaveBeenCalledTimes(3);
    expect(cleared.size).toBe(0);
  });
});
