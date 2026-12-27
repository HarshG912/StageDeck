import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

interface GetSlideUrlsPayload {
  code?: string;
  slide_indexes?: number[];
}

const CODE_REGEX = /^[0-9]{6}$/;
const SIGNED_URL_TTL_SECONDS = 120;
const PRIVACY_MAX_BATCH = 2;

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  if (req.method !== "POST") {
    return new Response(
      JSON.stringify({ error: "Method not allowed" }),
      { status: 405, headers: { ...corsHeaders, "Content-Type": "application/json" } },
    );
  }

  try {
    const body = (await req.json()) as GetSlideUrlsPayload;
    const code = body.code?.trim() ?? "";

    if (!CODE_REGEX.test(code)) {
      return new Response(
        JSON.stringify({ error: "Enter a valid 6-digit code" }),
        { status: 400, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");

    if (!supabaseUrl || !serviceRoleKey) {
      return new Response(
        JSON.stringify({ error: "Server configuration missing" }),
        { status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const nowIso = new Date().toISOString();
    const { data: session, error: sessionError } = await supabaseAdmin
      .from("sessions")
      .select("id, code, slide_count, privacy_mode, status, expires_at")
      .eq("code", code)
      .eq("status", "active")
      .gt("expires_at", nowIso)
      .maybeSingle();

    if (sessionError) {
      console.error("Session lookup error:", sessionError);
      return new Response(
        JSON.stringify({ error: "Failed to verify session" }),
        { status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    if (!session) {
      return new Response(
        JSON.stringify({ error: "Session not found or expired" }),
        { status: 404, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    let requestedIndexes = Array.isArray(body.slide_indexes) && body.slide_indexes.length > 0
      ? body.slide_indexes
      : session.privacy_mode
      ? [1, 2]
      : Array.from({ length: session.slide_count }, (_, idx) => idx + 1);

    // Sanitize and deduplicate valid 1-based indices
    requestedIndexes = Array.from(
      new Set(
        requestedIndexes.filter(
          (idx) => Number.isInteger(idx) && idx >= 1 && idx <= session.slide_count,
        ),
      ),
    );

    // Enforce 1-slide lookahead ceiling in Privacy Mode so guest never receives future URLs
    if (session.privacy_mode && requestedIndexes.length > PRIVACY_MAX_BATCH) {
      requestedIndexes = requestedIndexes.slice(0, PRIVACY_MAX_BATCH);
    }

    const urls: Record<string, string> = {};

    if (requestedIndexes.length > 0) {
      const paths = requestedIndexes.map((idx) => `${session.id}/slide_${idx}.webp`);
      const { data: signedList, error: signError } = await supabaseAdmin.storage
        .from("decks")
        .createSignedUrls(paths, SIGNED_URL_TTL_SECONDS);

      if (signError) {
        console.error("Signed URL error:", signError);
        return new Response(
          JSON.stringify({ error: "Failed to generate slide access URLs" }),
          { status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" } },
        );
      }

      for (let i = 0; i < requestedIndexes.length; i++) {
        const signed = signedList?.[i];
        if (signed?.signedUrl) {
          urls[String(requestedIndexes[i])] = signed.signedUrl;
        }
      }
    }

    return new Response(
      JSON.stringify({
        session,
        urls,
      }),
      {
        status: 200,
        headers: {
          ...corsHeaders,
          "Content-Type": "application/json",
          "Cache-Control": "no-store",
        },
      },
    );
  } catch (err) {
    console.error("Unexpected error in get-slide-urls:", err);
    return new Response(
      JSON.stringify({ error: "Invalid request payload" }),
      { status: 400, headers: { ...corsHeaders, "Content-Type": "application/json" } },
    );
  }
});
