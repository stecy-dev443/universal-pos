import { createClient } from "npm:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") {
    return new Response("ok", { status: 204, headers: corsHeaders });
  }
  if (request.method !== "POST") {
    return json({ error: "Method not allowed." }, 405);
  }

  const authorization = request.headers.get("Authorization");
  const accessToken = authorization?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!accessToken) {
    return json({ error: "Authentication required. Please sign in again." }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !anonKey || !serviceRoleKey) {
    console.error("Merchant onboarding submission is missing Supabase server configuration.");
    return json({ error: "Submission service is temporarily unavailable. Please try again." }, 503);
  }

  const authClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: `Bearer ${accessToken}` } },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });

  const { data: authData, error: authError } = await authClient.auth.getUser(accessToken);
  const userId = authData.user?.id;
  if (authError || !userId) {
    return json({ error: "Your session could not be verified. Please sign in again." }, 401);
  }

  const admin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });

  const { data: profile, error: profileError } = await admin
    .from("merchant_profiles")
    .select("business_name, contact_name, phone_number, onboarding_status")
    .eq("user_id", userId)
    .maybeSingle();

  if (profileError) {
    console.error("Merchant profile lookup failed:", profileError.message);
    return json({ error: "Unable to load your saved merchant profile. Please retry." }, 500);
  }
  if (!profile) {
    return json({ error: "Your saved merchant profile could not be found." }, 404);
  }

  if (profile.onboarding_status === "pending_review") {
    return json({ status: "pending_review" });
  }
  if (profile.onboarding_status !== "incomplete") {
    return json({ error: "This profile cannot be submitted in its current status." }, 409);
  }

  const businessName = String(profile.business_name ?? "").trim();
  const contactName = String(profile.contact_name ?? "").trim();
  const phoneNumber = String(profile.phone_number ?? "").trim();

  if (
    businessName.length < 2 ||
    businessName.length > 80 ||
    contactName.length < 2 ||
    contactName.length > 80 ||
    !/^\+254[17]\d{8}$/.test(phoneNumber)
  ) {
    return json({ error: "Complete your business name, contact name and Kenyan mobile number." }, 422);
  }

  const { data: updated, error: updateError } = await admin
    .from("merchant_profiles")
    .update({
      onboarding_status: "pending_review",
      updated_at: new Date().toISOString(),
    })
    .eq("user_id", userId)
    .eq("onboarding_status", "incomplete")
    .select("onboarding_status")
    .maybeSingle();

  if (updateError) {
    console.error("Merchant profile review submission failed:", updateError.message);
    return json({ error: "Unable to submit your merchant profile. Your saved details are safe; please retry." }, 500);
  }

  if (!updated) {
    const { data: current, error: currentError } = await admin
      .from("merchant_profiles")
      .select("onboarding_status")
      .eq("user_id", userId)
      .maybeSingle();

    if (!currentError && current?.onboarding_status === "pending_review") {
      return json({ status: "pending_review" });
    }
    return json({ error: "The merchant profile changed. Refresh and try again." }, 409);
  }

  return json({ status: "pending_review" });
});
