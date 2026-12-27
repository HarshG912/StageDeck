export const MAX_FAILED_ATTEMPTS = 5;
export const COOLDOWN_MS = 30_000;

export interface RateLimitState {
  failedAttempts: number;
  cooldownUntil: number | null;
}

export function createInitialRateLimitState(): RateLimitState {
  return {
    failedAttempts: 0,
    cooldownUntil: null,
  };
}

export function isRateLimited(state: RateLimitState, nowMs = Date.now()): boolean {
  return state.cooldownUntil !== null && nowMs < state.cooldownUntil;
}

export function getRemainingCooldownSeconds(
  state: RateLimitState,
  nowMs = Date.now(),
): number {
  if (state.cooldownUntil === null || nowMs >= state.cooldownUntil) {
    return 0;
  }
  return Math.ceil((state.cooldownUntil - nowMs) / 1000);
}

export function recordFailedAttempt(
  state: RateLimitState,
  nowMs = Date.now(),
): RateLimitState {
  // If an existing cooldown expired, restart count from 1
  const baseCount =
    state.cooldownUntil !== null && nowMs >= state.cooldownUntil
      ? 0
      : state.failedAttempts;

  const nextAttempts = baseCount + 1;

  if (nextAttempts >= MAX_FAILED_ATTEMPTS) {
    return {
      failedAttempts: nextAttempts,
      cooldownUntil: nowMs + COOLDOWN_MS,
    };
  }

  return {
    failedAttempts: nextAttempts,
    cooldownUntil: null,
  };
}

export function resetRateLimit(): RateLimitState {
  return createInitialRateLimitState();
}
