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
    return json({ error: "Invalid payment request." }, 400);
  }

  const itemDescription = String(body.item_description ?? "").trim();
  const customerEmail = String(body.customer_email ?? "").trim().toLowerCase();
  const customerName = String(body.customer_name ?? "").trim().slice(0, 100);
  const transactionLocation = String(body.transaction_location ?? "").trim().slice(0, 160);
  const amountMinor = Number(body.amount_minor);

  if (itemDescription.length < 2 || itemDescription.length > 120) {
    return json({ error: "Item description must be between 2 and 120 characters." }, 422);
  }
  if (!Number.isSafeInteger(amountMinor) || amountMinor < 100) {
    return json({ error: "Enter a valid amount of at least KES 1.00." }, 422);
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(customerEmail) || customerEmail.length > 254) {
    return json({ error: "Enter a valid customer email address." }, 422);
  }

  if (customerName.length < 2 || !transactionLocation) {
    return json({ error: "Customer name and transaction location are required." }, 422);
  }

  const { data: profile, error: profileError } = await context.supabase
    .from("merchant_profiles")
    .select("onboarding_status")
    .eq("user_id", userId)
    .maybeSingle();

  if (profileError) return json({ error: "Unable to verify merchant approval." }, 500);
  if (!profile || profile.onboarding_status !== "approved") {
    return json({ error: "Merchant approval is required before collecting payments." }, 403);
  }

  const paystackSecret = Deno.env.get("PAYSTACK_SECRET_KEY");
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  if (!paystackSecret || !supabaseUrl) {
    return json({ error: "Payment provider is not configured. Contact the administrator." }, 503);
  }

  const reference = `UP-${crypto.randomUUID()}`;
  const { data: transaction, error: insertError } = await context.supabaseAdmin
    .from("payment_transactions")
    .insert({
      merchant_id: userId,
      item_description: itemDescription,
      amount_minor: amountMinor,
      currency: "KES",
      payment_method: "paystack_checkout",
      provider: "paystack",
      customer_name: customerName,
      transaction_location: transactionLocation,
      provider_transaction_ref: reference,
      status: "created",
    })
    .select("id, receipt_reference")
    .single();

  if (insertError || !transaction) {
    return json({ error: "Unable to create the payment record." }, 500);
  }

  const callbackUrl = `${supabaseUrl.replace(/\/$/, "")}/functions/v1/paystack-return`;
  let providerResponse: Response;
  let providerPayload: Record<string, any>;

  try {
    providerResponse = await fetch("https://api.paystack.co/transaction/initialize", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${paystackSecret}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        email: customerEmail,
        amount: amountMinor,
        currency: "KES",
        reference,
        callback_url: callbackUrl,
        metadata: {
          universal_pos_transaction_id: transaction.id,
          merchant_id: userId,
          receipt_reference: transaction.receipt_reference,
          item_description: itemDescription,
        },
      }),
    });
    providerPayload = await providerResponse.json();
  } catch {
    await context.supabaseAdmin.from("payment_transactions").update({
      status: "failed",
      failure_code: "provider_unreachable",
      failure_message: "Payment provider could not be reached.",
      updated_at: new Date().toISOString(),
    }).eq("id", transaction.id);
    return json({ error: "Payment provider could not be reached. No payment was started." }, 502);
  }

  const checkoutValue = providerPayload?.data?.authorization_url;
  const providerReference = providerPayload?.data?.reference;
  let checkoutUrl: URL | null = null;
  try {
    checkoutUrl = new URL(String(checkoutValue ?? ""));
  } catch {
    checkoutUrl = null;
  }

  if (
    !providerResponse.ok ||
    providerPayload?.status !== true ||
    providerReference !== reference ||
    !checkoutUrl ||
    checkoutUrl.protocol !== "https:" ||
    checkoutUrl.hostname !== "checkout.paystack.com"
  ) {
    await context.supabaseAdmin.from("payment_transactions").update({
      status: "failed",
      failure_code: "provider_initialization_failed",
      failure_message: "Payment provider rejected checkout initialization.",
      updated_at: new Date().toISOString(),
    }).eq("id", transaction.id);

    await context.supabaseAdmin.from("transaction_events").insert({
      transaction_id: transaction.id,
      merchant_id: userId,
      event_type: "payment_initialization_failed",
      event_message: "Paystack hosted checkout could not be initialized.",
      metadata: {
        provider_message: String(providerPayload?.message ?? "Initialization failed").slice(0, 180),
        reference,
      },
    });
    return json({ error: "Payment checkout could not be initialized. No payment was started." }, 502);
  }

  const { data: movedToAction, error: updateError } = await context.supabaseAdmin
    .from("payment_transactions")
    .update({
      status: "requires_action",
      updated_at: new Date().toISOString(),
    })
    .eq("id", transaction.id)
    .eq("status", "created")
    .select("id")
    .maybeSingle();

  if (updateError) {
    return json({ error: "Checkout was created but the payment record could not be updated. Contact support." }, 500);
  }

  // A fast provider webhook may confirm or fail the payment before this
  // initialization response finishes. Never downgrade that newer state.
  if (!movedToAction) {
    const { data: current, error: currentError } = await context.supabaseAdmin
      .from("payment_transactions")
      .select("status")
      .eq("id", transaction.id)
      .maybeSingle();

    if (currentError || !current) {
      return json({ error: "Checkout was created but its payment state could not be reconciled. Contact support." }, 500);
    }
  }

  const { error: eventError } = await context.supabaseAdmin.from("transaction_events").insert({
    transaction_id: transaction.id,
    merchant_id: userId,
    event_type: "payment_initialization_succeeded",
    event_message: "Paystack hosted checkout initialized.",
    metadata: {
      reference,
      checkout_type: "hosted",
    },
  });

  if (eventError) {
    return json({ error: "Checkout was created but its audit event could not be recorded. Contact support." }, 500);
  }

  return json({
    authorization_url: checkoutUrl.toString(),
    reference,
    transaction_id: transaction.id,
    receipt_reference: transaction.receipt_reference,
  });
});

Deno.serve(async (request: Request) => {
  if (request.method === "OPTIONS") {
    return new Response("ok", { status: 204, headers: corsHeaders });
  }
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  return authenticatedHandler(request);
});
