import { createClient, type SupabaseClient } from "@supabase/supabase-js";
import type { SessionRecord } from "../types";

const supabaseUrl = import.meta.env.VITE_SUPABASE_URL as string | undefined;
const supabaseAnonKey = import.meta.env.VITE_SUPABASE_ANON_KEY as string | undefined;

export const isSupabaseConfigured = Boolean(
  supabaseUrl &&
    supabaseAnonKey &&
    !supabaseUrl.includes("your-project-ref") &&
    !supabaseAnonKey.includes("your-supabase-anon-key"),
);

let client: SupabaseClient | null = null;

export function getSupabaseClient(): SupabaseClient {
  if (!supabaseUrl || !supabaseAnonKey) {
    throw new Error(
      "Missing VITE_SUPABASE_URL or VITE_SUPABASE_ANON_KEY environment variables.",
    );
  }
  if (!client) {
    client = createClient(supabaseUrl, supabaseAnonKey, {
      auth: {
        persistSession: false,
        autoRefreshToken: false,
      },
      realtime: {
        params: {
          eventsPerSecond: 20,
        },
      },
    });
  }
  return client;
}

/**
 * Verifies the 6-digit code against active, unexpired sessions in Postgres.
 */
export async function verifySessionCode(code: string): Promise<SessionRecord | null> {
  const supabase = getSupabaseClient();
  const nowIso = new Date().toISOString();

  const { data, error } = await supabase
    .from("sessions")
    .select("id, code, slide_count, privacy_mode, status, expires_at")
    .eq("code", code)
    .eq("status", "active")
    .gt("expires_at", nowIso)
    .maybeSingle();

  if (error) {
    throw new Error(error.message || "Unable to verify session code.");
  }

  return data as SessionRecord | null;
}

export interface SignedUrlsResponse {
  session: SessionRecord;
  urls: Record<string, string>;
}

/**
 * Requests short-lived signed URLs for specific 1-based slide indices via Edge Function.
 */
export async function fetchSignedSlideUrls(
  code: string,
  slideIndexes: number[],
): Promise<SignedUrlsResponse> {
  const supabase = getSupabaseClient();
  const { data, error } = await supabase.functions.invoke<SignedUrlsResponse>(
    "get-slide-urls",
    {
      body: {
        code,
        slide_indexes: slideIndexes,
      },
    },
  );

  if (error || !data) {
    throw new Error(error?.message || "Failed to fetch slide access URLs.");
  }

  return data;
}
