import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

interface EndSessionPayload {
  session_id?: string;
  code?: string;
}

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const CODE_REGEX = /^[0-9]{6}$/;

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  if (req.method !== "POST") {
    return new Response(
      JSON.stringify({ ok: false, error: "Method not allowed" }),
      { status: 405, headers: { ...corsHeaders, "Content-Type": "application/json" } },
    );
  }

  try {
    const body = (await req.json()) as EndSessionPayload;
    const sessionId = body.session_id?.trim() ?? "";
    const code = body.code?.trim() ?? "";

    if (!UUID_REGEX.test(sessionId) || !CODE_REGEX.test(code)) {
      return new Response(
        JSON.stringify({ ok: false, error: "Invalid session_id or 6-digit code" }),
        { status: 400, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");

    if (!supabaseUrl || !serviceRoleKey) {
      return new Response(
        JSON.stringify({ ok: false, error: "Server configuration missing" }),
        { status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    // Verify matching session before closing and wiping storage
    const { data: updatedSession, error: updateError } = await supabaseAdmin
      .from("sessions")
      .update({ status: "closed" })
      .eq("id", sessionId)
      .eq("code", code)
      .select("id")
      .maybeSingle();

    if (updateError) {
      console.error("Failed to close session:", updateError);
      return new Response(
        JSON.stringify({ ok: false, error: "Database update failed" }),
        { status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    if (!updatedSession) {
      return new Response(
        JSON.stringify({ ok: false, error: "Session not found or code mismatch" }),
        { status: 404, headers: { ...corsHeaders, "Content-Type": "application/json" } },
      );
    }

    // List and delete all slide files inside decks/{session_id}/
    let deletedFiles = 0;
    const pageSize = 100;

    while (true) {
      const { data: files, error: listError } = await supabaseAdmin.storage
        .from("decks")
        .list(sessionId, { limit: pageSize, offset: 0 });

      if (listError) {
        console.error("Storage list error:", listError);
        return new Response(
          JSON.stringify({ ok: false, error: "Failed to list session slides" }),
          { status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" } },
        );
      }

      if (!files || files.length === 0) {
        break;
      }

      const paths = files
        .filter((file) => Boolean(file.name))
        .map((file) => `${sessionId}/${file.name}`);

      if (paths.length === 0) {
        break;
      }

      const { error: removeError } = await supabaseAdmin.storage
        .from("decks")
        .remove(paths);

      if (removeError) {
        console.error("Storage remove error:", removeError);
        return new Response(
          JSON.stringify({ ok: false, error: "Failed to delete session slides" }),
          { status: 500, headers: { ...corsHeaders, "Content-Type": "application/json" } },
        );
      }

      deletedFiles += paths.length;

      if (files.length < pageSize) {
        break;
      }
    }

    return new Response(
      JSON.stringify({ ok: true, deleted_files: deletedFiles }),
      { status: 200, headers: { ...corsHeaders, "Content-Type": "application/json" } },
    );
  } catch (err) {
    console.error("Unexpected error in end-session:", err);
    return new Response(
      JSON.stringify({ ok: false, error: "Invalid request payload" }),
      { status: 400, headers: { ...corsHeaders, "Content-Type": "application/json" } },
    );
  }
});
