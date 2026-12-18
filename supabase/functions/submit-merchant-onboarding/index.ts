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
  if (!authorization?.startsWith("Bearer ")) {
    return json({ error: "Authentication required." }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const secretKeysValue = Deno.env.get("SUPABASE_SECRET_KEYS");
  if (!supabaseUrl || !secretKeysValue) {
    return json({ error: "Server configuration is unavailable." }, 500);
  }

  let secretKey: string;
  try {
    const secretKeys = JSON.parse(secretKeysValue) as Record<string, string>;
    secretKey = secretKeys.default;
  } catch {
    return json({ error: "Server configuration is unavailable." }, 500);
  }

  if (!secretKey) {
    return json({ error: "Server configuration is unavailable." }, 500);
  }

  const admin = createClient(supabaseUrl, secretKey, {
    auth: { autoRefreshToken: false, persistSession: false },
  });

  const accessToken = authorization.slice("Bearer ".length);
  const { data: userData, error: userError } = await admin.auth.getUser(accessToken);
  if (userError || !userData.user) {
    return json({ error: "Your session is invalid or expired." }, 401);
  }

  const userId = userData.user.id;
  const { data: profile, error: profileError } = await admin
    .from("merchant_profiles")
    .select("business_name, contact_name, phone_number, onboarding_status")
    .eq("user_id", userId)
    .maybeSingle();

  if (profileError) {
    return json({ error: "Unable to load your merchant profile." }, 500);
  }
  if (!profile) {
    return json({ error: "Merchant profile not found." }, 404);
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
    return json({ error: "Unable to submit your merchant profile." }, 500);
  }

  if (!updated) {
    const { data: current } = await admin
      .from("merchant_profiles")
      .select("onboarding_status")
      .eq("user_id", userId)
      .maybeSingle();

    if (current?.onboarding_status === "pending_review") {
      return json({ status: "pending_review" });
    }
    return json({ error: "The merchant profile changed. Refresh and try again." }, 409);
  }

  return json({ status: "pending_review" });
});
