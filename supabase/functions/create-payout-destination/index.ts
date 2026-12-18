import { withSupabase } from "npm:@supabase/server@^1";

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

const authenticatedHandler = withSupabase({ auth: "user" }, async (request, context) => {
  const userId = context.userClaims?.id;
  if (!userId) return json({ error: "Authentication required." }, 401);

  let body: Record<string, unknown>;
  try {
    body = await request.json();
  } catch {
    return json({ error: "Invalid payout destination request." }, 400);
  }

  const accountName = String(body.account_name ?? "").trim();
  const rawPhone = String(body.phone_number ?? "").trim();
  const compactPhone = rawPhone.replace(/[\s()-]/g, "");
  const phone = compactPhone.startsWith("+254")
    ? `0${compactPhone.slice(4)}`
    : compactPhone;

  if (accountName.length < 2 || accountName.length > 80) {
    return json({ error: "Enter the registered M-Pesa account holder's name." }, 422);
  }
  if (!/^0[17]\d{8}$/.test(phone)) {
    return json({ error: "Enter a valid Kenyan M-Pesa number, such as 0712345678." }, 422);
  }

  const { data: profile, error: profileError } = await context.supabase
    .from("merchant_profiles")
    .select("onboarding_status")
    .eq("user_id", userId)
    .maybeSingle();

  if (profileError) return json({ error: "Unable to verify merchant approval." }, 500);
  if (!profile || profile.onboarding_status !== "approved") {
    return json({ error: "Merchant approval is required before adding a payout destination." }, 403);
  }

  const paystackSecret = Deno.env.get("PAYSTACK_SECRET_KEY");
  if (!paystackSecret) {
    return json({ error: "Payout provider is not configured. Contact the administrator." }, 503);
  }

  let providerResponse: Response;
  let providerPayload: Record<string, any>;
  try {
    providerResponse = await fetch("https://api.paystack.co/transferrecipient", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${paystackSecret}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        type: "mobile_money",
        name: accountName,
        account_number: phone,
        bank_code: "MPESA",
        currency: "KES",
      }),
    });
    providerPayload = await providerResponse.json();
  } catch {
    return json({ error: "Payout provider could not be reached. No destination was saved." }, 502);
  }

  const recipientCode = providerPayload?.data?.recipient_code;
  if (
    !providerResponse.ok ||
    providerPayload?.status !== true ||
    typeof recipientCode !== "string" ||
    !/^RCP_[A-Za-z0-9]+$/.test(recipientCode) ||
    String(providerPayload?.data?.currency ?? "").toUpperCase() !== "KES"
  ) {
    return json({
      error: "Paystack could not register this M-Pesa destination. Confirm the number and merchant transfer eligibility.",
    }, 502);
  }

  const { data: defaultDestination, error: defaultError } = await context.supabase
    .from("payout_destinations")
    .select("id")
    .eq("merchant_id", userId)
    .eq("is_default", true)
    .maybeSingle();

  if (defaultError) return json({ error: "Unable to check your existing payout destination." }, 500);

  const accountMask = `+254${phone.slice(1, 3)}••••${phone.slice(-4)}`;
  const { data: saved, error: saveError } = await context.supabaseAdmin
    .from("payout_destinations")
    .insert({
      merchant_id: userId,
      provider: "mpesa",
      display_name: accountName,
      account_mask: accountMask,
      provider_recipient_ref: recipientCode,
      currency: "KES",
      is_default: !defaultDestination,
      status: providerPayload?.data?.active === true ? "verified" : "pending",
      updated_at: new Date().toISOString(),
    })
    .select("id, provider, display_name, account_mask, currency, is_default, status, created_at")
    .single();

  if (saveError || !saved) {
    const { data: existing } = await context.supabaseAdmin
      .from("payout_destinations")
      .select("id, provider, display_name, account_mask, currency, is_default, status, created_at")
      .eq("merchant_id", userId)
      .eq("provider_recipient_ref", recipientCode)
      .maybeSingle();

    if (existing) return json({ destination: existing, already_exists: true });
    return json({ error: "Paystack registered the recipient, but Universal POS could not save it. Contact support before retrying." }, 500);
  }

  return json({ destination: saved, already_exists: false });
});

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") {
    return new Response("ok", { status: 204, headers: corsHeaders });
  }
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  return authenticatedHandler(request);
});
