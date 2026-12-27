import { useEffect, useRef, useState } from "react";
import { AlertCircle, Lock, ShieldAlert } from "lucide-react";
import type { SessionRecord } from "../types";
import { isSupabaseConfigured, verifySessionCode } from "../lib/supabase";
import {
  createInitialRateLimitState,
  getRemainingCooldownSeconds,
  isRateLimited,
  MAX_FAILED_ATTEMPTS,
  recordFailedAttempt,
  resetRateLimit,
  type RateLimitState,
} from "../lib/rateLimit";

interface LandingScreenProps {
  onSessionJoined: (session: SessionRecord) => void;
}

const CODE_LENGTH = 6;
const RATE_LIMIT_KEY = "stagedeck_rl";

function loadRateLimitState(): RateLimitState {
  try {
    const raw = sessionStorage.getItem(RATE_LIMIT_KEY);
    if (!raw) return createInitialRateLimitState();
    const parsed = JSON.parse(raw) as RateLimitState;
    if (
      typeof parsed.failedAttempts === "number" &&
      (parsed.cooldownUntil === null || typeof parsed.cooldownUntil === "number")
    ) {
      return parsed;
    }
  } catch {
    // ignore storage errors
  }
  return createInitialRateLimitState();
}

export function LandingScreen({ onSessionJoined }: LandingScreenProps) {
  const [digits, setDigits] = useState<string[]>(() => Array(CODE_LENGTH).fill(""));
  const [isLoading, setIsLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [rateLimit, setRateLimit] = useState<RateLimitState>(() => loadRateLimitState());
  const [cooldownSeconds, setCooldownSeconds] = useState<number>(() =>
    getRemainingCooldownSeconds(loadRateLimitState()),
  );

  const inputRefs = useRef<Array<HTMLInputElement | null>>([]);

  useEffect(() => {
    inputRefs.current[0]?.focus();
  }, []);

  useEffect(() => {
    try {
      sessionStorage.setItem(RATE_LIMIT_KEY, JSON.stringify(rateLimit));
    } catch {
      // ignore storage errors
    }

    const updateRemaining = () => {
      const remaining = getRemainingCooldownSeconds(rateLimit);
      setCooldownSeconds(remaining);
    };

    updateRemaining();
    if (!isRateLimited(rateLimit)) return;

    const timer = window.setInterval(updateRemaining, 500);
    return () => window.clearInterval(timer);
  }, [rateLimit]);

  const code = digits.join("");
  const isCodeComplete = code.length === CODE_LENGTH;
  const blockedByCooldown = cooldownSeconds > 0;

  const handleDigitChange = (index: number, rawValue: string) => {
    const cleaned = rawValue.replace(/\D/g, "");
    if (!cleaned) {
      const next = [...digits];
      next[index] = "";
      setDigits(next);
      setErrorMessage(null);
      return;
    }

    // Handle multi-digit paste or autofill into a single cell
    if (cleaned.length > 1) {
      const next = [...digits];
      for (let i = 0; i < CODE_LENGTH - index && i < cleaned.length; i++) {
        next[index + i] = cleaned[i];
      }
      setDigits(next);
      setErrorMessage(null);
      const focusIdx = Math.min(index + cleaned.length, CODE_LENGTH - 1);
      inputRefs.current[focusIdx]?.focus();
      return;
    }

    const next = [...digits];
    next[index] = cleaned;
    setDigits(next);
    setErrorMessage(null);

    if (index < CODE_LENGTH - 1) {
      inputRefs.current[index + 1]?.focus();
    }
  };

  const handleKeyDown = (index: number, e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Backspace") {
      if (digits[index]) {
        const next = [...digits];
        next[index] = "";
        setDigits(next);
      } else if (index > 0) {
        const next = [...digits];
        next[index - 1] = "";
        setDigits(next);
        inputRefs.current[index - 1]?.focus();
      }
    } else if (e.key === "ArrowLeft" && index > 0) {
      e.preventDefault();
      inputRefs.current[index - 1]?.focus();
    } else if (e.key === "ArrowRight" && index < CODE_LENGTH - 1) {
      e.preventDefault();
      inputRefs.current[index + 1]?.focus();
    }
  };

  const handlePaste = (e: React.ClipboardEvent<HTMLInputElement>) => {
    const pasted = e.clipboardData.getData("text").replace(/\D/g, "").slice(0, CODE_LENGTH);
    if (!pasted) return;
    e.preventDefault();
    const next = Array(CODE_LENGTH).fill("");
    for (let i = 0; i < pasted.length; i++) {
      next[i] = pasted[i];
    }
    setDigits(next);
    setErrorMessage(null);
    const focusIdx = Math.min(pasted.length, CODE_LENGTH - 1);
    inputRefs.current[focusIdx]?.focus();
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isLoading || blockedByCooldown || !isCodeComplete) return;

    if (!isSupabaseConfigured) {
      setErrorMessage(
        "Supabase environment variables are not configured. Check .env settings.",
      );
      return;
    }

    setIsLoading(true);
    setErrorMessage(null);

    try {
      const session = await verifySessionCode(code);
      if (!session) {
        const nextRl = recordFailedAttempt(rateLimit);
        setRateLimit(nextRl);
        const remaining = getRemainingCooldownSeconds(nextRl);
        if (remaining > 0) {
          setErrorMessage(
            `Too many failed attempts. Please wait ${remaining}s before trying again.`,
          );
        } else {
          const attemptsLeft = MAX_FAILED_ATTEMPTS - nextRl.failedAttempts;
          setErrorMessage(
            `No active session found for code ${code}. (${attemptsLeft} attempt${
              attemptsLeft === 1 ? "" : "s"
            } left before cooldown)`,
          );
        }
        return;
      }

      const cleared = resetRateLimit();
      setRateLimit(cleared);
      try {
        sessionStorage.removeItem(RATE_LIMIT_KEY);
      } catch {
        // ignore
      }
      onSessionJoined(session);
    } catch (err) {
      setErrorMessage((err as Error).message || "Unable to connect to StageDeck.");
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <main className="min-h-screen w-full bg-zinc-950 text-zinc-100 flex flex-col items-center justify-center px-6">
      <div className="w-full max-w-md">
        <div className="flex flex-col items-center text-center mb-10">
          <img
            src="/favicon.svg"
            alt="Presentation Deck logo"
            className="h-14 w-14 rounded-2xl mb-5 shadow-lg shadow-black/60"
          />
          <h1 className="text-2xl font-semibold tracking-tight text-white">Presentation Deck</h1>
          <p className="text-sm text-zinc-400 mt-2">
            Enter the 6-digit session code shown on your phone remote.
          </p>
        </div>

        <form onSubmit={handleSubmit} className="space-y-6">
          <div
            className="flex items-center justify-center gap-2.5 sm:gap-3"
            role="group"
            aria-label="6-digit presentation code"
          >
            {digits.map((digit, index) => (
              <input
                key={index}
                ref={(el) => {
                  inputRefs.current[index] = el;
                }}
                type="text"
                inputMode="numeric"
                pattern="[0-9]*"
                maxLength={6}
                autoComplete="one-time-code"
                aria-label={`Code digit ${index + 1}`}
                value={digit}
                disabled={isLoading || blockedByCooldown}
                onChange={(e) => handleDigitChange(index, e.target.value)}
                onKeyDown={(e) => handleKeyDown(index, e)}
                onPaste={handlePaste}
                className="w-12 h-16 sm:w-14 sm:h-18 text-center font-mono text-2xl sm:text-3xl font-semibold rounded-xl bg-zinc-900/90 border border-zinc-800 text-white placeholder-zinc-700 focus:outline-none focus:border-emerald-500 focus:ring-2 focus:ring-emerald-500/20 transition disabled:opacity-40"
                placeholder="_"
              />
            ))}
          </div>

          {blockedByCooldown && (
            <div className="flex items-center gap-2.5 rounded-xl border border-amber-500/30 bg-amber-500/10 px-4 py-3 text-sm text-amber-300">
              <ShieldAlert className="h-4 w-4 shrink-0" />
              <span>Cooldown active. Retry in {cooldownSeconds}s.</span>
            </div>
          )}

          {!blockedByCooldown && errorMessage && (
            <div className="flex items-start gap-2.5 rounded-xl border border-red-500/30 bg-red-500/10 px-4 py-3 text-sm text-red-300">
              <AlertCircle className="h-4 w-4 shrink-0 mt-0.5" />
              <span>{errorMessage}</span>
            </div>
          )}

          <button
            type="submit"
            disabled={!isCodeComplete || isLoading || blockedByCooldown}
            className="w-full py-3.5 px-5 rounded-xl font-medium text-sm sm:text-base bg-emerald-500 hover:bg-emerald-400 text-zinc-950 transition focus:outline-none focus:ring-2 focus:ring-emerald-400/50 disabled:bg-zinc-800 disabled:text-zinc-500 disabled:cursor-not-allowed"
          >
            {isLoading ? "Connecting..." : "Launch Presentation"}
          </button>
        </form>

        <div className="mt-8 flex items-center justify-center gap-2 text-xs text-zinc-500">
          <Lock className="h-3.5 w-3.5" />
          <span>Slides stay in memory only and clear on session end.</span>
        </div>
      </div>
    </main>
  );
}
