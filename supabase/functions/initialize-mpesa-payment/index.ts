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

function normalizePhone(value: unknown): string | null {
  const digits = String(value ?? "").replace(/[\\s+()-]/g, "");
  const normalized = digits.startsWith("0") ? "254" + digits.slice(1)
    : digits.startsWith("7") || digits.startsWith("1") ? "254" + digits
    : digits;
  return /^254[17]\\d{8}$/.test(normalized) ? normalized : null;
}

function darajaBaseUrl(): string {
  return Deno.env.get("DARAJA_ENVIRONMENT")?.toLowerCase() === "production"
    ? "https://api.safaricom.co.ke"
    : "https://sandbox.safaricom.co.ke";
}

async function getAccessToken(baseUrl: string, key: string, secret: string): Promise<string> {
  const credentials = btoa(key + ":" + secret);
  const response = await fetch(baseUrl + "/oauth/v1/generate?grant_type=client_credentials", {
    headers: { Authorization: "Basic " + credentials },
  });
  const payload = await response.json();
  if (!response.ok || !payload.access_token) throw new Error("Daraja authentication failed.");
  return String(payload.access_token);
}

const handler = withSupabase({ auth: "user" }, async (request, context) => {
  const userId = context.userClaims?.id;
  if (!userId) return json({ error: "Authentication required." }, 401);

  let body: Record<string, unknown>;
  try { body = await request.json(); } catch { return json({ error: "Invalid payment request." }, 400); }

  const itemDescription = String(body.item_description ?? "").trim();
  const amountMinor = Number(body.amount_minor);
  const phone = normalizePhone(body.customer_phone);
  const customerName = String(body.customer_name ?? "").trim().slice(0, 100);
  const location = String(body.transaction_location ?? "").trim().slice(0, 160);

  if (itemDescription.length < 2 || itemDescription.length > 120) {
    return json({ error: "Item description must be between 2 and 120 characters." }, 422);
  }
  if (!Number.isSafeInteger(amountMinor) || amountMinor < 100 || amountMinor % 100 !== 0) {
    return json({ error: "M-Pesa STK Push accepts whole KES amounts of at least KES 1." }, 422);
  }
  if (!phone) return json({ error: "Enter a valid Kenyan M-Pesa number, e.g. 07XXXXXXXX." }, 422);
  if (customerName.length < 2) return json({ error: "Enter the customer's name." }, 422);
  if (!location) return json({ error: "Enter the transaction location." }, 422);

  const { data: profile, error: profileError } = await context.supabase
    .from("merchant_profiles").select("onboarding_status")
    .eq("user_id", userId).maybeSingle();
  if (profileError) return json({ error: "Unable to verify merchant approval." }, 500);
  if (!profile || profile.onboarding_status !== "approved") {
    return json({ error: "Merchant approval is required before collecting payments." }, 403);
  }

  const key = Deno.env.get("DARAJA_CONSUMER_KEY");
  const secret = Deno.env.get("DARAJA_CONSUMER_SECRET");
  const shortcode = Deno.env.get("DARAJA_SHORTCODE");
  const passkey = Deno.env.get("DARAJA_PASSKEY");
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  if (!key || !secret || !shortcode || !passkey || !supabaseUrl) {
    return json({ error: "Daraja is not fully configured. Contact the administrator." }, 503);
  }

  const { data: transaction, error: insertError } = await context.supabaseAdmin
    .from("payment_transactions")
    .insert({
      merchant_id: userId,
      item_description: itemDescription,
      amount_minor: amountMinor,
      currency: "KES",
      payment_method: "mpesa",
      provider: "daraja",
      status: "created",
      customer_name: customerName,
      customer_phone: phone,
      transaction_location: location,
    })
    .select("id, receipt_reference")
    .single();
  if (insertError || !transaction) return json({ error: "Unable to create the payment record." }, 500);

  const baseUrl = darajaBaseUrl();
  try {
    const token = await getAccessToken(baseUrl, key, secret);
    const now = new Date(Date.now() + 3 * 60 * 60 * 1000);
    const timestamp = now.toISOString().replace(/[-:TZ.]/g, "").slice(0, 14);
    const password = btoa(shortcode + passkey + timestamp);
    const amountKes = amountMinor / 100;
    const callbackUrl = supabaseUrl.replace(/\\/$/, "") + "/functions/v1/mpesa-stk-callback";
    const transactionType = Deno.env.get("DARAJA_TRANSACTION_TYPE") || "CustomerPayBillOnline";

    const response = await fetch(baseUrl + "/mpesa/stkpush/v1/processrequest", {
      method: "POST",
      headers: { Authorization: "Bearer " + token, "Content-Type": "application/json" },
      body: JSON.stringify({
        BusinessShortCode: shortcode,
        Password: password,
        Timestamp: timestamp,
        TransactionType: transactionType,
        Amount: amountKes,
        PartyA: phone,
        PartyB: shortcode,
        PhoneNumber: phone,
        CallBackURL: callbackUrl,
        AccountReference: transaction.receipt_reference.slice(0, 12),
        TransactionDesc: "POS payment",
      }),
    });
    const payload = await response.json();
    const checkoutId = String(payload.CheckoutRequestID ?? "");
    if (!response.ok || String(payload.ResponseCode) !== "0" || !checkoutId) {
      await context.supabaseAdmin.from("payment_transactions").update({
        status: "failed", failure_code: "daraja_initialization_failed",
        failure_message: "Safaricom did not accept the STK request.",
        updated_at: new Date().toISOString(),
      }).eq("id", transaction.id);
      return json({ error: String(payload.errorMessage ?? payload.ResponseDescription ?? "Safaricom could not start the payment prompt.").slice(0, 220) }, 502);
    }

    await context.supabaseAdmin.from("payment_transactions").update({
      status: "requires_action",
      provider_transaction_ref: checkoutId,
      provider_channel: "mpesa",
      updated_at: new Date().toISOString(),
    }).eq("id", transaction.id).eq("status", "created");

    await context.supabaseAdmin.from("transaction_events").insert({
      transaction_id: transaction.id,
      merchant_id: userId,
      event_type: "payment_initialization_succeeded",
      event_message: "Safaricom accepted the M-Pesa STK prompt request.",
      metadata: { checkout_request_id: checkoutId, customer_phone: phone, transaction_location: location },
      event_source: "daraja",
    });

    return json({
      reference: "MPESA-" + checkoutId,
      transaction_id: transaction.id,
      receipt_reference: transaction.receipt_reference,
      customer_message: String(payload.CustomerMessage ?? "Check the customer's phone for the M-Pesa prompt."),
    });
  } catch {
    await context.supabaseAdmin.from("payment_transactions").update({
      status: "failed", failure_code: "daraja_unreachable",
      failure_message: "Safaricom could not be reached.",
      updated_at: new Date().toISOString(),
    }).eq("id", transaction.id);
    return json({ error: "Safaricom could not be reached. No payment was confirmed." }, 502);
  }
});

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") return new Response("ok", { status: 204, headers: corsHeaders });
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  return handler(request);
});
