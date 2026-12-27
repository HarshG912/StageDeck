import { describe, expect, it } from "vitest";
import {
  COOLDOWN_MS,
  createInitialRateLimitState,
  getRemainingCooldownSeconds,
  isRateLimited,
  MAX_FAILED_ATTEMPTS,
  recordFailedAttempt,
  resetRateLimit,
} from "../rateLimit";

describe("rateLimit", () => {
  it("triggers cooldown after 5 failed attempts", () => {
    let state = createInitialRateLimitState();
    const t0 = 1_000_000;

    for (let i = 0; i < MAX_FAILED_ATTEMPTS - 1; i++) {
      state = recordFailedAttempt(state, t0);
      expect(isRateLimited(state, t0)).toBe(false);
    }

    state = recordFailedAttempt(state, t0);
    expect(isRateLimited(state, t0)).toBe(true);
    expect(getRemainingCooldownSeconds(state, t0)).toBe(30);
    expect(isRateLimited(state, t0 + COOLDOWN_MS + 1)).toBe(false);
  });

  it("resets on success", () => {
    let state = createInitialRateLimitState();
    state = recordFailedAttempt(state, 1000);
    state = resetRateLimit();
    expect(state.failedAttempts).toBe(0);
    expect(state.cooldownUntil).toBeNull();
  });
});
